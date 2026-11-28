package app.wannianli.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.wannianli.R
import app.wannianli.data.Schedule
import app.wannianli.data.ScheduleRepository
import java.util.Calendar

/**
 * 日程本地提醒：AlarmManager 精确/非精确闹钟 + 通知渠道。
 *
 * - `remind = true` 的日程在「日期 + 时间」触发；时间为空（全天）则当天 09:00 提醒。
 * - Android 12+ 若未授予「精确闹钟」权限，自动退化为 `setAndAllowWhileIdle`（可能有几分钟偏差）。
 * - 通知渠道在 App 启动时创建；Android 13+ 需要 POST_NOTIFICATIONS 运行时权限。
 */
object ReminderScheduler {

    const val CHANNEL_ID = "wnl_schedule"
    private const val REQUEST_CODE_BASE = 10_000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "日程提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "日程开始前的本地提醒"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    /** 计算触发时刻；时间早于当前则返回 null（不再提醒过期日程）。 */
    fun triggerAt(schedule: Schedule, now: Long = System.currentTimeMillis()): Long? {
        val parts = schedule.date.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return null
        val cal = Calendar.getInstance().apply {
            set(parts[0], parts[1] - 1, parts[2], 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val timeParts = schedule.time.split(":").mapNotNull { it.toIntOrNull() }
        if (timeParts.size == 2) {
            cal.set(Calendar.HOUR_OF_DAY, timeParts[0])
            cal.set(Calendar.MINUTE, timeParts[1])
        }
        val at = cal.timeInMillis
        return if (at > now + 5_000) at else null
    }

    fun schedule(context: Context, schedule: Schedule) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pendingIntent(context, schedule)
        if (!schedule.remind) {
            manager.cancel(pending)
            return
        }
        val at = triggerAt(schedule) ?: run { manager.cancel(pending); return }
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        runCatching {
            if (canExact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }.onFailure {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    fun cancel(context: Context, schedule: Schedule) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent(context, schedule))
    }

    /** 启动或数据变化后重建全部提醒（幂等）。 */
    fun rescheduleAll(context: Context) {
        ensureChannel(context)
        ScheduleRepository.schedules.value.forEach { schedule(context, it) }
    }

    private fun pendingIntent(context: Context, schedule: Schedule): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = "app.wannianli.REMIND"
            putExtra("uid", schedule.uid)
            putExtra("title", schedule.title)
            putExtra("date", schedule.date)
            putExtra("time", schedule.time)
            putExtra("note", schedule.note)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BASE + (schedule.uid.hashCode() and 0xFFFF),
            intent,
            flags,
        )
    }

    /** 展示通知（供 receiver 与「测试提醒」调用）。 */
    fun notify(context: Context, title: String, text: String, uid: String) {
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val open = Intent(context, app.wannianli.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val content = PendingIntent.getActivity(
            context,
            uid.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0),
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(content)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(uid.hashCode(), notification) }
    }
}

/** 闹钟触发 → 发通知。 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title").orEmpty().ifBlank { "日程提醒" }
        val date = intent.getStringExtra("date").orEmpty()
        val time = intent.getStringExtra("time").orEmpty()
        val note = intent.getStringExtra("note").orEmpty()
        val uid = intent.getStringExtra("uid").orEmpty().ifBlank { title }
        val whenText = listOf(date, time).filter { it.isNotBlank() }.joinToString(" ")
        val text = buildString {
            append(whenText)
            if (note.isNotBlank()) append("　$note")
        }
        ReminderScheduler.notify(context, title, text, uid)
    }
}

/** 开机后重建提醒（AlarmManager 在重启后会丢失）。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        ScheduleRepository.init(context)
        ScheduleRepository.reload()
        ReminderScheduler.rescheduleAll(context)
    }
}
