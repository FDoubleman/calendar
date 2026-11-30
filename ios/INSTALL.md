# 安装到 iPhone（真机）

> 已验证：**iPhone 17（iPhone18,3）/ iOS 27.2.1**，macOS + **Xcode 26.5**，USB 连接。
> 免费 Personal Team 签名有效期为 **7 天**，到期后重新执行安装命令即可。

## 一、一次性准备

1. **数据线连接 iPhone 与 Mac**，手机上点「信任此电脑」。
2. iPhone：**设置 → 隐私与安全性 → 开发者模式 → 打开 → 重启 → 确认开启**。
3. Xcode：**Settings…（⌘,）→ Accounts → ＋ → Apple ID**，登录并完成双重认证；
   登录后会出现「Personal Team」。
4. Xcode 能识别设备：`xcrun xcdevice list` 中能看到你的 iPhone（`available = true`）。

> 如果 Xcode 版本低于手机系统版本，可能需要升级 Xcode；本机 Xcode 26.5 已验证可识别 iOS 27.2.1
> （首次连接会自动生成 `~/Library/Developer/Xcode/iOS DeviceSupport/...`）。

## 二、一键安装

在仓库的 `ios/` 目录下执行：

```bash
TEAM_ID=你的TeamID ./scripts/install_device.sh
```

- 不传 `DEVICE_ID` 时自动选择第一台已连接的 iPhone。
- `TEAM_ID` 可在 Xcode → Settings → Accounts 的 Personal Team 中查看，或：
  ```bash
  security find-certificate -c "Apple Development" -p \
    | openssl x509 -noout -subject
  # subject=... OU=你的TeamID ...
  ```
- 脚本会：
  1. 用 `xcodebuild` 自动签名构建 `build-device/`；
  2. 通过 `devicectl` 安装到 iPhone；
  3. 尝试直接启动。

常用覆盖项：

```bash
# 指定设备（CoreDevice identifier）
DEVICE_ID=00008150-XXXXXXXXXXXX TEAM_ID=XXXXXXXXXX ./scripts/install_device.sh

# Bundle ID 冲突 / 想与仓库默认值隔离
BUNDLE_ID=app.wannianli.ios.fmm TEAM_ID=XXXXXXXXXX ./scripts/install_device.sh

# 已安装新版 Xcode 27（或想用其他 Xcode）
DEVELOPER_DIR=/Applications/Xcode-27.app/Contents/Developer \
  TEAM_ID=XXXXXXXXXX ./scripts/install_device.sh

# Release 包
CONFIGURATION=Release TEAM_ID=XXXXXXXXXX ./scripts/install_device.sh
```

## 三、首次启动：信任开发者

免费签名首次安装后，iOS 会阻止启动，提示「未受信任的开发者」。请在手机上：

**设置 → 通用 → VPN 与设备管理 → 开发者 App → `你的 Apple ID` → 信任 → 信任**

然后回到桌面打开「万年历」，或重新执行脚本（脚本会自动启动）。

## 四、用 Xcode 直接 Run（可选）

1. `DEVELOPMENT_TEAM=你的TeamID ruby project.rb`（把签名写进工程；不传则保持仅模拟器）；
2. 打开 `WanNianLi.xcodeproj`，Target → Signing & Capabilities →
   勾选 **Automatically manage signing**，Team 选 Personal Team；
3. 顶部设备选你的 iPhone，点 Run。

> 不设置签名时，工程默认 `CODE_SIGNING_ALLOWED=NO`，只用于模拟器；
> `install_device.sh` 会在命令行覆盖签名参数，不会改动仓库里的工程文件。

## 五、常见问题

| 现象 | 处理 |
|---|---|
| `Developer Mode is disabled` | 按第一节第 2 步开启并重启手机 |
| `requires a development team` | 确认 `TEAM_ID` 正确，且 Xcode 已登录 Apple ID |
| `No signing certificate found` | Xcode → Settings → Accounts → Manage Certificates → ＋ → Apple Development |
| `Unable to launch ... profile has not been explicitly trusted` | 按第三节在手机上信任开发者 App |
| `Failed to verify code signature` | 用脚本重新构建，确认日志里出现 `Signing Identity: "Apple Development: ..."` |
| 7 天后无法打开 | 免费证书过期，重新执行安装命令 |
| Bundle ID 已被占用 | 加 `BUNDLE_ID=app.wannianli.ios.<你的标识>` |
