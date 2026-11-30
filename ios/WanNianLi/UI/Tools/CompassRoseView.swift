import SwiftUI
import CoreLocation

/// 罗盘页（对应 Android `CompassScreen`）：CoreLocation 朝向 + 当日五神方位。
struct CompassRoseView: View {
    let date: SolarDate
    @Environment(\.dismiss) private var dismiss
    @StateObject private var heading = HeadingProvider()

    private var detail: AlmanacDetail { AlmanacRepository.shared.detailOf(date) }

    var body: some View {
        VStack(spacing: 0) {
            AndroidNavBar(title: "罗盘") { dismiss() }
            content
        }
        .background(AppColor.pageBg)
        .navigationBarBackButtonHidden(true)
        .toolbar(.hidden, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .onAppear { heading.start() }
        .onDisappear { heading.stop() }
    }

    private var content: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: 18) {
                Text(String(format: "%d年%d月%d日 · %@", date.year, date.month, date.day, detail.day.lunarDisplay))
                    .font(.system(size: 12)).foregroundStyle(AppColor.textSecondary)

                ZStack {
                    // 表盘层（刻度 + 指针）随磁力计旋转；中心文字不旋转，否则会跟着倒转。
                    ZStack {
                        Circle().stroke(AppColor.warmCardBorder, lineWidth: 3)
                        Circle().stroke(AppColor.warmCardBorder, lineWidth: 1).padding(28)
                        ForEach(0..<72, id: \.self) { i in
                            Rectangle()
                                .fill(i % 6 == 0 ? AppColor.accent.opacity(0.55) : AppColor.warmCardBorder)
                                .frame(width: i % 6 == 0 ? 2 : 1, height: i % 6 == 0 ? 12 : 7)
                                .offset(y: -128)
                                .rotationEffect(.degrees(Double(i) * 5))
                        }
                        Rectangle()
                            .fill(AppColor.accent)
                            .frame(width: 4, height: 96)
                            .offset(y: -26)
                        Circle().fill(AppColor.accent).frame(width: 10, height: 10)
                    }
                    .rotationEffect(.degrees(-heading.degrees))

                    VStack(spacing: 2) {
                        Text("\(Int(heading.degrees))°")
                            .font(.system(size: 30, weight: .medium))
                        Text(heading.directionName)
                            .font(.system(size: 15)).foregroundStyle(AppColor.accent)
                        Text(heading.available ? "转动手机看方向" : "该设备无方向传感器")
                            .font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
                    }
                    .offset(y: 60)
                }
                .frame(width: 290, height: 290)

                HStack {
                    dirItem("财神", detail.directions.caiShen)
                    dirItem("喜神", detail.directions.xiShen)
                    dirItem("福神", detail.directions.fuShen)
                    dirItem("阳贵", detail.directions.yangGui)
                }
                .padding(14)
                .cardStyle()

                Text("把手机平放，红色指针为「北」的参考方向。")
                    .font(.system(size: 10)).foregroundStyle(AppColor.textTertiary)
            }
            .padding(12)
            .padding(.bottom, 80)
        }
    }

    private func dirItem(_ name: String, _ value: String) -> some View {
        VStack(spacing: 4) {
            Text(name).font(.system(size: 11)).foregroundStyle(AppColor.textSecondary)
            Text(value).font(.system(size: 14)).foregroundStyle(AppColor.accentSoft)
        }
        .frame(maxWidth: .infinity)
    }
}

/// 设备朝向（磁力计）。
final class HeadingProvider: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var degrees: Double = 0
    @Published var available = true

    private let manager = CLLocationManager()

    var directionName: String {
        let names = ["正北", "东北", "正东", "东南", "正南", "西南", "正西", "西北"]
        let index = Int(((degrees + 22.5).truncatingRemainder(dividingBy: 360)) / 45)
        return names[min(max(index, 0), 7)]
    }

    func start() {
        guard CLLocationManager.headingAvailable() else { available = false; return }
        manager.delegate = self
        manager.startUpdatingHeading()
    }

    func stop() { manager.stopUpdatingHeading() }

    func locationManager(_ manager: CLLocationManager, didUpdateHeading newHeading: CLHeading) {
        degrees = newHeading.magneticHeading
    }
}
