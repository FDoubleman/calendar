#!/usr/bin/env bash
#
# 将 WanNianLi 编译并安装到已连接的 iPhone（需开发者模式 + Apple 开发签名）。
#
# 用法：
#   TEAM_ID=XXXXXXXXXX ./scripts/install_device.sh
#   TEAM_ID=XXXXXXXXXX DEVICE_ID=00008150-... ./scripts/install_device.sh
#
# 可选环境变量：
#   TEAM_ID       Apple Developer Team ID（必填；Xcode → Settings → Accounts 可查看）
#   DEVICE_ID     CoreDevice identifier / UDID（默认使用第一台 available 的 iPhone）
#   BUNDLE_ID     覆盖 Bundle ID（免费个人 Team 冲突时可用，例如 app.wannianli.ios.fmm）
#   DEVELOPER_DIR Xcode 路径（例如 /Applications/Xcode-27.app/Contents/Developer）
#   CONFIGURATION Debug / Release（默认 Debug）
#
# 前置条件：
#   1. iPhone 设置 → 隐私与安全性 → 开发者模式 → 打开并重启，再确认开启；
#   2. Xcode → Settings → Accounts 登录 Apple ID（免费 Personal Team 即可）；
#   3. Xcode 版本支持手机的 iOS 版本（当前手机 iOS 27.2.1 需要 Xcode 27.x）。
#
set -euo pipefail

cd "$(dirname "$0")/.."

if [[ -z "${TEAM_ID:-}" ]]; then
  echo "缺少 TEAM_ID。请先执行：xcodebuild -showBuildSettings 2>/dev/null | grep DEVELOPMENT_TEAM"
  echo "或到 Xcode → Settings → Accounts 查看 Team ID。"
  exit 1
fi

if [[ -n "${DEVELOPER_DIR:-}" ]]; then
  export DEVELOPER_DIR
fi

CONFIGURATION="${CONFIGURATION:-Debug}"
BUNDLE_ID="${BUNDLE_ID:-app.wannianli.ios}"
DEVICE_ID="${DEVICE_ID:-}"

echo "==> Xcode: $(xcodebuild -version | tr '\n' ' ')"
echo "==> SDK: $(xcodebuild -showsdks | awk '/iphoneos/{print $2; exit}')"
echo "==> Team: $TEAM_ID  Bundle: $BUNDLE_ID  Configuration: $CONFIGURATION"

if [[ -z "$DEVICE_ID" ]]; then
  # devicectl 表格列：Name / Hostname / Identifier / State / Model。
  # 必须排除 unavailable（旧写法 /available/ 会命中它），并取第 3 列 Identifier。
  DEVICE_ID="$(xcrun devicectl list devices 2>/dev/null \
    | awk '/iPhone/ && /available/ && !/unavailable/ {print $3; exit}')"
fi
if [[ -z "$DEVICE_ID" ]]; then
  echo "没有找到已连接的 iPhone。请用 USB 连接、解锁并信任此电脑。"
  exit 1
fi

echo "==> Device: $DEVICE_ID"
xcrun devicectl device info details --device "$DEVICE_ID" 2>&1 \
  | grep -E "developerModeStatus|osVersionNumber|marketingName|pairingState" || true

echo "==> Building for device…"
xcodebuild \
  -project WanNianLi.xcodeproj \
  -scheme WanNianLi \
  -configuration "$CONFIGURATION" \
  -destination 'generic/platform=iOS' \
  -derivedDataPath build-device \
  -allowProvisioningUpdates \
  DEVELOPMENT_TEAM="$TEAM_ID" \
  CODE_SIGN_STYLE=Automatic \
  CODE_SIGNING_ALLOWED=YES \
  CODE_SIGNING_REQUIRED=YES \
  CODE_SIGN_IDENTITY="Apple Development" \
  PRODUCT_BUNDLE_IDENTIFIER="$BUNDLE_ID" \
  build

APP="build-device/Build/Products/${CONFIGURATION}-iphoneos/WanNianLi.app"
if [[ ! -d "$APP" ]]; then
  echo "构建产物不存在：$APP"
  exit 1
fi

echo "==> Installing $APP"
xcrun devicectl device install app --device "$DEVICE_ID" "$APP"

echo "==> Launching"
xcrun devicectl device process launch --device "$DEVICE_ID" --terminate-existing "$BUNDLE_ID" || true

echo
echo "完成。若首次启动提示「未受信任的开发者」，请在手机上："
echo "  设置 → 通用 → VPN 与设备管理 → 开发者 App → 信任"
echo "免费 Personal Team 的签名有效期为 7 天，到期后重新运行本脚本即可。"
