import Foundation

/// 登录用户。
struct Account: Codable, Equatable {
    let id: Int
    let phone: String
    let nickname: String
}

struct ApiFailure: LocalizedError {
    let code: String
    let message: String
    var errorDescription: String? { message }
}

/// 自建服务端客户端（与 Android `ApiClient` 同接口）。
enum ApiClient {
    /// 阿里云 ECS 上的服务，经 nginx 反代到 /wnl/。
    static let baseURL = "https://8-141-101-195.sslip.io/wnl"

    static func request(_ method: String, _ path: String, body: [String: Any]? = nil, token: String? = nil) async throws -> [String: Any] {
        var request = URLRequest(url: URL(string: baseURL + path)!)
        request.httpMethod = method
        request.timeoutInterval = 20
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let body {
            request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let (data, _) = try await URLSession.shared.data(for: request)
        guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw ApiFailure(code: "bad_response", message: "服务器返回异常")
        }
        guard json["ok"] as? Bool == true else {
            throw ApiFailure(
                code: json["code"] as? String ?? "error",
                message: json["message"] as? String ?? "请求失败"
            )
        }
        return json["data"] as? [String: Any] ?? [:]
    }
}

/// 账号与 token（UserDefaults 持久化）。
@MainActor
final class AccountStore: ObservableObject {
    static let shared = AccountStore()

    @Published private(set) var account: Account?
    @Published private(set) var token: String?

    private let defaults = UserDefaults.standard
    private let keyToken = "wnl.token"
    private let keyAccount = "wnl.account"

    private init() {
        token = defaults.string(forKey: keyToken)
        if let data = defaults.data(forKey: keyAccount),
           let saved = try? JSONDecoder().decode(Account.self, from: data) {
            account = saved
        }
    }

    var isLoggedIn: Bool { (token ?? "").isEmpty == false }

    func register(phone: String, password: String, nickname: String?) async throws {
        var body: [String: Any] = ["phone": phone, "password": password]
        if let nickname, !nickname.isEmpty { body["nickname"] = nickname }
        let data = try await ApiClient.request("POST", "/api/v1/auth/register", body: body)
        try persist(data)
    }

    func login(phone: String, password: String) async throws {
        let data = try await ApiClient.request(
            "POST", "/api/v1/auth/login",
            body: ["phone": phone, "password": password]
        )
        try persist(data)
    }

    func refresh() async {
        guard let token else { return }
        do {
            let data = try await ApiClient.request("GET", "/api/v1/auth/me", token: token)
            let account = Account(
                id: data["id"] as? Int ?? 0,
                phone: data["phone"] as? String ?? "",
                nickname: data["nickname"] as? String ?? ""
            )
            save(account, token: token)
        } catch let failure as ApiFailure where failure.code == "token_expired" || failure.code == "unauthorized" {
            logout()
        } catch {
            // 网络问题：保留本地登录态
        }
    }

    func logout() {
        defaults.removeObject(forKey: keyToken)
        defaults.removeObject(forKey: keyAccount)
        token = nil
        account = nil
    }

    private func persist(_ data: [String: Any]) throws {
        guard let token = data["token"] as? String,
              let user = data["user"] as? [String: Any] else {
            throw ApiFailure(code: "bad_response", message: "登录返回缺少 token")
        }
        let account = Account(
            id: user["id"] as? Int ?? 0,
            phone: user["phone"] as? String ?? "",
            nickname: user["nickname"] as? String ?? ""
        )
        save(account, token: token)
    }

    private func save(_ account: Account, token: String) {
        defaults.set(token, forKey: keyToken)
        if let data = try? JSONEncoder().encode(account) {
            defaults.set(data, forKey: keyAccount)
        }
        self.token = token
        self.account = account
    }
}
