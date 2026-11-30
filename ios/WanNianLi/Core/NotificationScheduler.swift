import Foundation
import UserNotifications
import UIKit

/// 日程本地提醒（对应 Android 版 `notify/ReminderScheduler.kt`）。
///
/// - `remind = true` 的日程在「日期 + 时间」触发；时间为空（全天）则当天 09:00 提醒。
/// - 使用 `UNCalendarNotificationTrigger`，无需额外权限描述；系统会在到点时弹出通知。
/// - App 启动 / 数据变化后调用 `rescheduleAll()` 幂等重建；删除日程时取消对应请求。
/// - 仍支持 10 秒后的「测试提醒」，用于验证权限与通知链路。
@MainActor
final class ReminderScheduler: NSObject, ObservableObject {
    static let shared = ReminderScheduler()

    /// 通知中心里所有 `wnl.schedule.<uid>` 请求的前缀。
    static let identifierPrefix = "wnl.schedule."
    static let testIdentifier = "wnl.schedule.demo-reminder"

    @Published private(set) var authorized: Bool?
    private var didInstallDelegate = false

    private override init() { super.init() }

    // MARK: - 触发时间（纯函数，便于单测）

    /// 计算触发时刻；时间早于当前（+5 秒容差）或日期非法返回 nil。
    /// 与 Android `ReminderScheduler.triggerAt` 完全同口径。
    nonisolated static func triggerDate(for item: ScheduleItem, now: Date = Date(), calendar: Calendar = .current) -> Date? {
        let parts = item.date.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3 else { return nil }
        var components = DateComponents()
        components.year = parts[0]
        components.month = parts[1]
        components.day = parts[2]
        components.hour = 9
        components.minute = 0
        components.second = 0
        let timeParts = item.time.split(separator: ":").compactMap { Int($0) }
        if timeParts.count == 2 {
            components.hour = timeParts[0]
            components.minute = timeParts[1]
        }
        guard let date = calendar.date(from: components) else { return nil }
        return date > now.addingTimeInterval(5) ? date : nil
    }

    /// 下一次触发时间的展示文案（提醒中心用）。
    nonisolated static func triggerLabel(for item: ScheduleItem, now: Date = Date()) -> String? {
        guard let date = triggerDate(for: item, now: now) else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "zh_CN")
        formatter.dateFormat = "MM-dd HH:mm"
        return formatter.string(from: date)
    }

    // MARK: - 权限

    /// 启动时安装前台展示代理，保证 App 在前台也能看到提醒横幅。
    func installDelegateIfNeeded() {
        guard !didInstallDelegate else { return }
        didInstallDelegate = true
        UNUserNotificationCenter.current().delegate = self
    }

    func refreshAuthorizationStatus() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        authorized = settings.authorizationStatus == .authorized
            || settings.authorizationStatus == .provisional
            || settings.authorizationStatus == .ephemeral
    }

    @discardableResult
    func requestAuthorization() async -> Bool {
        installDelegateIfNeeded()
        let center = UNUserNotificationCenter.current()
        let granted = (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        authorized = granted
        return granted
    }

    // MARK: - 排程

    private static func identifier(for uid: String) -> String {
        identifierPrefix + uid
    }

    func cancel(_ item: ScheduleItem) {
        UNUserNotificationCenter.current()
            .removePendingNotificationRequests(withIdentifiers: [Self.identifier(for: item.uid)])
    }

    func cancel(uid: String) {
        UNUserNotificationCenter.current()
            .removePendingNotificationRequests(withIdentifiers: [Self.identifier(for: uid)])
    }

    /// 为单条日程排程；`remind == false`、已过期或提醒总开关关闭时取消已有请求。
    func schedule(_ item: ScheduleItem) {
        let identifier = Self.identifier(for: item.uid)
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [identifier])

        guard item.remind, SettingsStore.shared.remindEnabled else { return }
        guard let fireDate = Self.triggerDate(for: item) else { return }

        var components = Calendar.current.dateComponents(
            [.year, .month, .day, .hour, .minute], from: fireDate
        )
        components.second = 5
        let trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)

        let content = UNMutableNotificationContent()
        content.title = item.title.isEmpty ? "日程提醒" : item.title
        var text = item.date
        if !item.time.isEmpty { text += " " + item.time }
        if !item.note.isEmpty { text += "　" + item.note }
        content.body = text
        content.sound = .default
        content.userInfo = ["uid": item.uid]

        center.add(UNNotificationRequest(identifier: identifier, content: content, trigger: trigger))
    }

    /// 启动或数据变化后重建全部提醒（幂等）。
    func rescheduleAll() {
        installDelegateIfNeeded()
        Task {
            await refreshAuthorizationStatus()
            let requests = await UNUserNotificationCenter.current().pendingNotificationRequests()
            let keep = Set(requests.map(\.identifier))
            let items = ScheduleStore.shared.items
            let wanted = Set(items.filter { $0.remind }.map { Self.identifier(for: $0.uid) })
            let stale = keep.subtracting(wanted)
            if !stale.isEmpty {
                UNUserNotificationCenter.current()
                    .removePendingNotificationRequests(withIdentifiers: Array(stale))
            }
            for item in items { schedule(item) }
        }
    }

    /// 设置开关变化时按需重建 / 取消全部提醒。
    func applyRemindSetting(enabled: Bool) {
        if enabled {
            Task { await requestAuthorization() }
            rescheduleAll()
        } else {
            UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers:
                ScheduleStore.shared.items.map { Self.identifier(for: $0.uid) }
            )
        }
    }

    /// 10 秒后的测试提醒（对应 Android 设置页「发送测试提醒」）。
    func sendTestReminder() async {
        await requestAuthorization()
        let content = UNMutableNotificationContent()
        content.title = "测试提醒"
        content.body = "若看到这条通知，说明提醒链路正常"
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 10, repeats: false)
        try? await UNUserNotificationCenter.current().add(
            UNNotificationRequest(identifier: Self.testIdentifier, content: content, trigger: trigger)
        )
    }
}

extension ReminderScheduler: UNUserNotificationCenterDelegate {
    /// App 在前台也展示横幅/声音，避免「点了测试提醒但看不到」。
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        completionHandler([.banner, .sound, .list])
    }
}
