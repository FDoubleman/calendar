import Foundation
import CoreLocation

/// 定位 → 和风 GeoAPI 反查城市。
final class LocationProvider: NSObject, CLLocationManagerDelegate {
    static let shared = LocationProvider()

    struct LocationError: LocalizedError {
        let message: String
        var errorDescription: String? { message }
    }

    private let manager = CLLocationManager()
    private var continuation: CheckedContinuation<CLLocationCoordinate2D, Error>?

    override private init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
    }

    func currentCity() async throws -> WeatherCity {
        let coordinate = try await currentCoordinate()
        guard let city = try await WeatherClient.shared.cityByLocation(
            latitude: coordinate.latitude, longitude: coordinate.longitude
        ) else {
            throw LocationError(message: "没有找到当前位置对应的城市")
        }
        return city
    }

    private func currentCoordinate() async throws -> CLLocationCoordinate2D {
        try await withCheckedThrowingContinuation { cont in
            continuation = cont
            switch manager.authorizationStatus {
            case .notDetermined:
                manager.requestWhenInUseAuthorization()
            case .denied, .restricted:
                finish(.failure(LocationError(message: "未授权定位，请在设置中开启")))
            default:
                manager.requestLocation()
            }
        }
    }

    private func finish(_ result: Result<CLLocationCoordinate2D, Error>) {
        guard let cont = continuation else { return }
        continuation = nil
        switch result {
        case .success(let coordinate): cont.resume(returning: coordinate)
        case .failure(let error): cont.resume(throwing: error)
        }
    }

    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
            manager.requestLocation()
        } else if manager.authorizationStatus == .denied {
            finish(.failure(LocationError(message: "未授权定位，请在设置中开启")))
        }
    }

    func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let coordinate = locations.first?.coordinate else {
            finish(.failure(LocationError(message: "定位失败，请手动搜索城市")))
            return
        }
        finish(.success(coordinate))
    }

    func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        finish(.failure(LocationError(message: "定位失败：\(error.localizedDescription)")))
    }
}
