import XCTest
@testable import WanNianLi

/// 打真实后端（阿里云 ECS）的联调用例：验证 iOS 客户端与线上接口一致。
/// 若网络不可用会跳过，避免影响离线测试。
final class LiveApiTests: XCTestCase {

    private let phone = "13900351626"
    private let password = "secret123"

    func testLoginAndScheduleSync() async throws {
        do {
            let data = try await ApiClient.request(
                "POST", "/api/v1/auth/login",
                body: ["phone": phone, "password": password]
            )
            guard let token = data["token"] as? String else {
                return XCTFail("登录未返回 token")
            }
            let me = try await ApiClient.request("GET", "/api/v1/auth/me", token: token)
            XCTAssertEqual(me["phone"] as? String, phone)

            let uid = "ios-\(Int(Date().timeIntervalSince1970))"
            _ = try await ApiClient.request("PUT", "/api/v1/schedules/\(uid)", body: [
                "uid": uid, "title": "iOS 联调", "date": "2026-12-09",
                "time": "15:00", "note": "LiveApiTests", "remind": true,
                "updatedAt": Int(Date().timeIntervalSince1970 * 1000),
            ], token: token)

            let list = try await ApiClient.request("GET", "/api/v1/schedules", token: token)
            let items = (list["items"] as? [[String: Any]]) ?? []
            XCTAssertTrue(items.contains { $0["uid"] as? String == uid }, "服务端未找到刚写入的日程")
        } catch {
            throw XCTSkip("线上接口不可用：\(error.localizedDescription)")
        }
    }

    func testHealth() async throws {
        do {
            let data = try await ApiClient.request("GET", "/api/v1/health")
            XCTAssertEqual(data["status"] as? String, "ok")
        } catch {
            throw XCTSkip("线上接口不可用：\(error.localizedDescription)")
        }
    }
}
