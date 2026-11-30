import Foundation

/// 一条日程（与 Android / 服务端字段一致）。
struct ScheduleItem: Codable, Identifiable, Equatable {
    let uid: String
    var title: String
    var date: String        // yyyy-MM-dd
    var time: String        // HH:mm，空表示全天
    var note: String
    var remind: Bool
    var updatedAt: Int
    var deleted: Bool = false

    var id: String { uid }
}

/// 日程仓库：本地 JSON 持久化 + 登录后云同步（与 Android 同策略）。
@MainActor
final class ScheduleStore: ObservableObject {
    static let shared = ScheduleStore()

    @Published private(set) var items: [ScheduleItem] = []
    @Published private(set) var syncing = false
    @Published var syncError: String?

    private let fileURL: URL = {
        let dir = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir.appendingPathComponent("schedules.json")
    }()

    private init() {
        load()
    }

    // ---------------------------------------------------------------- 本地

    func load() {
        guard let data = try? Data(contentsOf: fileURL),
              let decoded = try? JSONDecoder().decode([ScheduleItem].self, from: data) else { return }
        items = decoded.filter { !$0.deleted }.sorted { ($0.date, $0.time) < ($1.date, $1.time) }
    }

    private func persistAll() {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .prettyPrinted
        if let data = try? encoder.encode(rawItems) {
            try? data.write(to: fileURL, options: .atomic)
        }
        items = rawItems.filter { !$0.deleted }.sorted { ($0.date, $0.time) < ($1.date, $1.time) }
    }

    private var rawItems: [ScheduleItem] {
        get { _raw }
        set { _raw = newValue }
    }
    private var _raw: [ScheduleItem] = [] {
        didSet { /* placeholder */ }
    }

    func items(on date: String) -> [ScheduleItem] {
        items.filter { $0.date == date }
    }

    func upcoming() -> [ScheduleItem] {
        let today = SolarDate.today
        let text = String(format: "%04d-%02d-%02d", today.year, today.month, today.day)
        return items.filter { $0.date >= text }
    }

    func save(_ item: ScheduleItem) async {
        var list = loadRaw()
        if let index = list.firstIndex(where: { $0.uid == item.uid }) {
            list[index] = item
        } else {
            list.append(item)
        }
        writeRaw(list)
        ReminderScheduler.shared.schedule(item)
        if AccountStore.shared.isLoggedIn { await push(item) }
    }

    func delete(_ uid: String) async {
        var list = loadRaw()
        if let index = list.firstIndex(where: { $0.uid == uid }) {
            list[index].deleted = true
            list[index].updatedAt = Int(Date().timeIntervalSince1970 * 1000)
            writeRaw(list)
            ReminderScheduler.shared.cancel(uid: uid)
        }
        guard let token = AccountStore.shared.token else { return }
        _ = try? await ApiClient.request("DELETE", "/api/v1/schedules/\(uid)", token: token)
    }

    // ---------------------------------------------------------------- 同步

    func sync() async {
        guard let token = AccountStore.shared.token else { return }
        syncing = true
        syncError = nil
        defer { syncing = false }
        do {
            let payload = loadRaw().map { item -> [String: Any] in
                var dict: [String: Any] = [
                    "uid": item.uid, "title": item.title, "date": item.date,
                    "time": item.time, "note": item.note, "remind": item.remind,
                    "updatedAt": item.updatedAt,
                ]
                if item.deleted { dict["deleted"] = true }
                return dict
            }
            let data = try await ApiClient.request(
                "POST", "/api/v1/schedules/sync",
                body: ["items": payload], token: token
            )
            let remote = (data["items"] as? [[String: Any]]) ?? []
            var merged: [String: ScheduleItem] = [:]
            for item in loadRaw() { merged[item.uid] = item }
            for dict in remote {
                guard let uid = dict["uid"] as? String else { continue }
                let remoteItem = ScheduleItem(
                    uid: uid,
                    title: dict["title"] as? String ?? "",
                    date: dict["date"] as? String ?? "",
                    time: dict["time"] as? String ?? "",
                    note: dict["note"] as? String ?? "",
                    remind: dict["remind"] as? Bool ?? false,
                    updatedAt: dict["updatedAt"] as? Int ?? 0
                )
                let local = merged[uid]
                if local == nil || local!.deleted || remoteItem.updatedAt >= local!.updatedAt {
                    merged[uid] = remoteItem
                }
            }
            writeRaw(Array(merged.values))
            ReminderScheduler.shared.rescheduleAll()
        } catch {
            syncError = (error as? LocalizedError)?.errorDescription ?? "同步失败"
        }
    }

    private func push(_ item: ScheduleItem) async {
        guard let token = AccountStore.shared.token else { return }
        let body: [String: Any] = [
            "uid": item.uid, "title": item.title, "date": item.date,
            "time": item.time, "note": item.note, "remind": item.remind,
            "updatedAt": item.updatedAt,
        ]
        _ = try? await ApiClient.request("PUT", "/api/v1/schedules/\(item.uid)", body: body, token: token)
    }

    // ---------------------------------------------------------------- 存取

    private func loadRaw() -> [ScheduleItem] {
        guard let data = try? Data(contentsOf: fileURL),
              let decoded = try? JSONDecoder().decode([ScheduleItem].self, from: data) else { return [] }
        return decoded
    }

    private func writeRaw(_ list: [ScheduleItem]) {
        let encoder = JSONEncoder()
        encoder.outputFormatting = .prettyPrinted
        if let data = try? encoder.encode(list) {
            try? data.write(to: fileURL, options: .atomic)
        }
        items = list.filter { !$0.deleted }.sorted { ($0.date, $0.time) < ($1.date, $1.time) }
    }
}
