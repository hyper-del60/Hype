package com.mist.launcher

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/** Aaj kitni der koi app foreground mein raha (Usage access permission chahiye). */
object Usage {

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return checkMode(ops, context) == AppOpsManager.MODE_ALLOWED
    }

    @Suppress("DEPRECATION")
    private fun checkMode(ops: AppOpsManager, context: Context): Int =
        if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        } else {
            ops.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
            )
        }

    fun minutesToday(context: Context, packageName: String): Int {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val stats = runCatching {
            usm.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())
        }.getOrNull()
        val millis = stats?.get(packageName)?.totalTimeInForeground ?: 0L
        return (millis / 60_000L).toInt()
    }
}
