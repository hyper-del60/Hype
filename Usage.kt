package com.mist.launcher

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.Calendar

/** Pichhle 7 din (aaj tak) ka kul minute har din ka, aur sabse zyada use hue apps. */
data class WeekReport(val days: List<Int>, val top: List<Pair<String, Int>>)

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
    /** `valid` = sirf wahi packages gino jo launcher mein dikhte hain (system services nahi). */
    fun weekReport(context: Context, valid: Set<String>): WeekReport {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val today = Calendar.getInstance()
        today.set(Calendar.HOUR_OF_DAY, 0)
        today.set(Calendar.MINUTE, 0)
        today.set(Calendar.SECOND, 0)
        today.set(Calendar.MILLISECOND, 0)

        val days = IntArray(7)
        val totals = HashMap<String, Long>()
        for (back in 6 downTo 0) {
            val start = today.clone() as Calendar
            start.add(Calendar.DAY_OF_YEAR, -back)
            val endCal = start.clone() as Calendar
            endCal.add(Calendar.DAY_OF_YEAR, 1)
            val end = if (back == 0) System.currentTimeMillis() else endCal.timeInMillis
            val map = runCatching {
                usm.queryAndAggregateUsageStats(start.timeInMillis, end)
            }.getOrNull().orEmpty()
            var sum = 0L
            for ((pkg, stat) in map) {
                if (pkg == context.packageName || pkg !in valid) continue
                val t = stat.totalTimeInForeground
                if (t <= 0L) continue
                sum += t
                totals[pkg] = (totals[pkg] ?: 0L) + t
            }
            days[6 - back] = (sum / 60_000L).toInt()
        }
        val top = totals.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to (it.value / 60_000L).toInt() }
        return WeekReport(days.toList(), top)
    }
}
