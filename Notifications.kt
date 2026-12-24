package com.mist.launcher

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat

data class NotifItem(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val time: Long,
    val replyAction: Notification.Action?,
    val contentIntent: PendingIntent?
)

/** Service aur UI ek hi process mein hain, isliye ye shared state kaafi hai. */
object NotificationStore {
    var byPackage by mutableStateOf<Map<String, List<NotifItem>>>(emptyMap())
}

class MistNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        Zen.init(applicationContext)
        Zen.holdAll(this)
        refresh()
    }

    override fun onListenerDisconnected() {
        instance = null
        NotificationStore.byPackage = emptyMap()
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) {
            Zen.init(applicationContext)
            Zen.holdIfNeeded(this, sbn)
        }
        refresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refresh()
    }

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationStore.byPackage = active
            .mapNotNull { toItem(it) }
            .groupBy { it.packageName }
            .mapValues { entry -> entry.value.sortedByDescending { it.time } }
    }

    private fun toItem(sbn: StatusBarNotification): NotifItem? {
        if (sbn.packageName == packageName) return null
        if (sbn.isOngoing) return null
        val n = sbn.notification ?: return null
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null

        val reply = n.actions?.firstOrNull { action ->
            action.actionIntent != null &&
                action.remoteInputs?.any { !it.resultKey.isNullOrEmpty() } == true
        }
        return NotifItem(sbn.key, sbn.packageName, title, text, sbn.postTime, reply, n.contentIntent)
    }

    companion object {
        @Volatile
        var instance: MistNotificationService? = null
    }
}

object NotifActions {

    fun hasAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    /** true = reply bhej diya gaya. */
    fun reply(context: Context, item: NotifItem, text: String): Boolean {
        val action = item.replyAction ?: return false
        val inputs = action.remoteInputs ?: return false
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        return runCatching {
            action.actionIntent.send(context, 0, intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Notification ka "Open": pehle notification ka apna intent bhejte hain.
     * Android 14/15 mein background se activity kholne ke liye sender ko khud allow karna padta hai,
     * warna app khulta hi nahi tha. Agar intent na ho ya fail ho to app seedha launch karte hain.
     * true = kuch khul gaya.
     */
    fun open(context: Context, item: NotifItem): Boolean {
        val pending = item.contentIntent
        if (pending != null) {
            val sent = runCatching {
                val options = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 34) {
                    options.setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                }
                pending.send(context, 0, null, null, null, null, options.toBundle())
                true
            }.getOrDefault(false)
            if (sent) return true
        }
        return launchPackage(context, item.packageName)
    }

    private fun launchPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun dismiss(item: NotifItem) {
        MistNotificationService.instance?.cancelNotification(item.key)
    }
}
