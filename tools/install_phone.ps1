#requires -Version 5.1
<#
.SYNOPSIS
    自动检测并安装 APK 到手机，绕过 vivo "人工确认安装" 弹窗。

.DESCRIPTION
    优先级：
      1) adb push + `pm install -r -d`（shell 安装，通常不弹 SuperGuard 确认框）
      2) `adb install -r -d`（如仍弹框，脚本会自动查找并点击 安装/继续安装/允许/确定）
    安装后校验 versionName/versionCode，可选启动 App 并切到天气 Tab 截图。

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File tools\install_phone.ps1 -OpenWeather
    powershell -ExecutionPolicy Bypass -File tools\install_phone.ps1 -Apk android\app\build\outputs\apk\release\app-release.apk -Serial 10AF4F22870026L
#>
param(
    [string]$Apk = "android\app\build\outputs\apk\debug\app-debug.apk",
    [string]$Serial = "",
    [string]$Package = "app.wannianli",
    [string]$Activity = "app.wannianli/.MainActivity",
    [int]$TimeoutSec = 120,
    [switch]$OpenWeather,
    [switch]$AllowUninstall
)

$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $PSScriptRoot
$logPath = Join-Path $PSScriptRoot "install_phone.log"

function Write-Log([string]$msg) {
    $line = "[{0}] {1}" -f (Get-Date -Format "yyyy-MM-dd HH:mm:ss"), $msg
    Write-Host $line
    Add-Content -LiteralPath $logPath -Value $line -Encoding UTF8
}

function Find-Adb {
    $candidates = @()
    if ($env:LOCALAPPDATA) {
        $candidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe")
    }
    if ($env:ANDROID_HOME) {
        $candidates += (Join-Path $env:ANDROID_HOME "platform-tools\adb.exe")
    }
    if ($env:ANDROID_SDK_ROOT) {
        $candidates += (Join-Path $env:ANDROID_SDK_ROOT "platform-tools\adb.exe")
    }
    $found = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
    if ($found) { return $found }
    $cmd = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw "找不到 adb.exe。请安装 Android Platform-Tools 或设置 ANDROID_HOME。"
}

function Get-DeviceLines([string]$adb) {
    $out = & $adb devices -l 2>&1
    return @($out | Select-Object -Skip 1 | Where-Object { $_ -match "^\S+\s+(device|unauthorized|offline)" })
}

function Resolve-Serial([string]$adb) {
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while ((Get-Date) -lt $deadline) {
        $lines = Get-DeviceLines $adb
        if ($Serial) {
            $match = $lines | Where-Object { $_ -match ("^" + [regex]::Escape($Serial) + "\s") }
            if ($match -and $match -match "\sdevice\b") { return $Serial }
            $state = if ($match) { ($match -split "\s+")[1] } else { "not-found" }
            Write-Log "等待设备 $Serial（当前 $state）..."
        } else {
            $phone = $lines | Where-Object { $_ -match "^\S+\s+device\b" -and $_ -notmatch "^emulator-" } | Select-Object -First 1
            if ($phone) { return ($phone -split "\s+")[0] }
            $any = $lines | Where-Object { $_ -match "^\S+\s+device\b" } | Select-Object -First 1
            if ($any) { return ($any -split "\s+")[0] }
            Write-Log "等待手机连接（adb devices）..."
        }
        Start-Sleep -Seconds 1
    }
    throw "在 $TimeoutSec 秒内未找到可用的手机设备。请检查 USB 调试/授权弹窗。"
}

function Get-InstalledVersion([string]$adb, [string]$serial) {
    $dump = & $adb -s $serial shell dumpsys package $Package 2>&1
    $name = ($dump | Select-String -Pattern "versionName=(\S+)" | Select-Object -First 1)
    $code = ($dump | Select-String -Pattern "versionCode=(\d+)" | Select-Object -First 1)
    $vn = if ($name -and $name.Matches.Count) { $name.Matches[0].Groups[1].Value } else { "?" }
    $vc = if ($code -and $code.Matches.Count) { $code.Matches[0].Groups[1].Value } else { "?" }
    return "versionName=$vn versionCode=$vc"
}

function Tap-InstallDialog([string]$adb, [string]$serial) {
    # 1) 找当前焦点窗口
    $focus = (& $adb -s $serial shell dumpsys window 2>&1 | Select-String -Pattern "mCurrentFocus" | Select-Object -First 1)
    if (-not $focus) { return $false }
    if ($focus -notmatch "SuperGuard|PackageInstaller|PackageIntercept|install") { return $false }

    $xmlLocal = Join-Path $env:TEMP "wnl_install_ui.xml"
    Remove-Item $xmlLocal -ErrorAction SilentlyContinue
    & $adb -s $serial shell uiautomator dump /sdcard/wnl_install_ui.xml 2>&1 | Out-Null
    & $adb -s $serial pull /sdcard/wnl_install_ui.xml $xmlLocal 2>&1 | Out-Null
    if (-not (Test-Path $xmlLocal)) { return $false }

    try { [xml]$xml = Get-Content -LiteralPath $xmlLocal -Encoding UTF8 } catch { return $false }
    $keywords = @("继续安装", "安装", "允许", "确定", "同意", "始终允许", "继续")
    $nodes = $xml.SelectNodes("//node")

    function Find-Button([bool]$exact) {
        foreach ($kw in $keywords) {
            foreach ($n in $nodes) {
                $text = ([string]$n.text).Trim()
                if (-not $text) { continue }
                if ($text.Contains("正在") -or $text.Contains("准备")) { continue }
                $hit = if ($exact) { $text -eq $kw } else { $text.Contains($kw) }
                if ($hit) { return $n }
            }
        }
        return $null
    }

    $target = Find-Button $true
    if (-not $target) { $target = Find-Button $false }
    if ($target) {
        $text = ([string]$target.text).Trim()
        $b = [string]$target.bounds
        if ($b -match "\[(\d+),(\d+)\]\[(\d+),(\d+)\]") {
            $x = ([int]$Matches[1] + [int]$Matches[3]) / 2
            $y = ([int]$Matches[2] + [int]$Matches[4]) / 2
            Write-Log "点击安装按钮 '$text' @ $x,$y"
            & $adb -s $serial shell input tap ([int]$x) ([int]$y) | Out-Null
            Start-Sleep -Seconds 1
            return $true
        }
    }
    # 2) 兜底：vivo 安装页“继续安装”按钮在底部中间（1260x2800 -> 630,2621）
    $size = (& $adb -s $serial shell wm size 2>&1 | Select-String -Pattern "(\d+)x(\d+)" | Select-Object -First 1)
    if ($size -and $size.Matches.Count) {
        $w = [int]$size.Matches[0].Groups[1].Value
        $h = [int]$size.Matches[0].Groups[2].Value
        $x = [int]($w * 0.50)
        $y = [int]($h * 0.936)
        Write-Log "未匹配到按钮文字，点击兜底坐标 $x,$y"
        & $adb -s $serial shell input tap $x $y | Out-Null
        Start-Sleep -Seconds 1
        return $true
    }
    return $false
}

function Wake-Device([string]$adb, [string]$serial) {
    & $adb -s $serial shell input keyevent KEYCODE_WAKEUP 2>&1 | Out-Null
    & $adb -s $serial shell wm dismiss-keyguard 2>&1 | Out-Null
    & $adb -s $serial shell input keyevent 82 2>&1 | Out-Null
    Start-Sleep -Seconds 1
    $focus = (& $adb -s $serial shell dumpsys window 2>&1 | Select-String -Pattern "mCurrentFocus" | Select-Object -First 1)
    if ($focus -match "NotificationShade|Keyguard") {
        Write-Log "检测到锁屏/通知栏，尝试关闭"
        & $adb -s $serial shell input swipe 630 2300 630 600 200 2>&1 | Out-Null
        Start-Sleep -Seconds 1
    }
}

function Install-WithPm([string]$adb, [string]$serial, [string]$apkPath) {
    Wake-Device $adb $serial
    Write-Log "方式1：push + pm install（自动处理 vivo 确认弹窗）"
    $remote = "/data/local/tmp/wnl_install_$(Get-Random).apk"
    & $adb -s $serial push $apkPath $remote 2>&1 | Out-Null

    $outFile = Join-Path $env:TEMP "wnl_pm_out.txt"
    $errFile = Join-Path $env:TEMP "wnl_pm_err.txt"
    Remove-Item $outFile, $errFile -ErrorAction SilentlyContinue
    $proc = Start-Process -FilePath $adb -ArgumentList @("-s", $serial, "shell", "pm", "install", "-r", "-d", $remote) `
        -RedirectStandardOutput $outFile -RedirectStandardError $errFile -PassThru -WindowStyle Hidden

    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    while (-not $proc.HasExited -and (Get-Date) -lt $deadline) {
        Tap-InstallDialog $adb $serial | Out-Null
        Start-Sleep -Milliseconds 800
    }
    if (-not $proc.HasExited) {
        Write-Log "pm install 超时，结束进程"
        try { $proc.Kill() } catch {}
    }
    Start-Sleep -Milliseconds 500
    $out = @()
    if (Test-Path $outFile) { $out += Get-Content $outFile }
    if (Test-Path $errFile) { $out += Get-Content $errFile }
    $text = ($out -join "`n").Trim()
    Write-Log "pm install 输出：$text"
    & $adb -s $serial shell rm -f $remote 2>&1 | Out-Null
    return ($text -match "Success")
}

function Install-WithAdb([string]$adb, [string]$serial, [string]$apkPath) {
    Write-Log "方式2：adb install -r -d"
    for ($i = 1; $i -le 6; $i++) {
        $out = (& $adb -s $serial install -r -d $apkPath 2>&1) -join "`n"
        Write-Log "adb install 尝试 $i 输出：$out"
        if ($out -match "Success") { return $true }
        if ($out -match "INSTALL_FAILED_UPDATE_INCOMPATIBLE") {
            if ($AllowUninstall) {
                Write-Log "签名不一致，按 -AllowUninstall 卸载旧包（会清数据）"
                & $adb -s $serial uninstall $Package 2>&1 | Out-Null
                continue
            }
            Write-Log "签名不一致：需要 -AllowUninstall 才会卸载旧包（会清数据）"
            return $false
        }
        if ($out -match "INSTALL_FAILED_ABORTED|User rejected|permission") {
            Tap-InstallDialog $adb $serial | Out-Null
            Start-Sleep -Seconds 2
            $pm = Install-WithPm $adb $serial $apkPath
            if ($pm) { return $true }
        }
        Start-Sleep -Seconds 2
    }
    return $false
}

function Open-Weather([string]$adb, [string]$serial) {
    Write-Log "启动 $Package 并切到天气 Tab"
    & $adb -s $serial shell am force-stop $Package 2>&1 | Out-Null
    & $adb -s $serial shell am start -W -n $Activity 2>&1 | Out-Null
    Start-Sleep -Seconds 6

    $sizeLine = (& $adb -s $serial shell wm size 2>&1 | Select-String -Pattern "(\d+)x(\d+)" | Select-Object -First 1)
    if (-not $sizeLine) { return }
    $w = [int]$sizeLine.Matches[0].Groups[1].Value
    $h = [int]$sizeLine.Matches[0].Groups[2].Value
    # 底部四 Tab：天气在 62.5% 宽；Tab 中心在 93.8% 高（1260x2800 -> 787,2628）
    $x = [int]($w * 0.70)
    $y = [int]($h * 0.938)
    & $adb -s $serial shell input tap $x $y 2>&1 | Out-Null
    Start-Sleep -Seconds 6

    $shotDir = Join-Path $root "work"
    if (-not (Test-Path $shotDir)) { New-Item -ItemType Directory -Path $shotDir | Out-Null }
    $shot = Join-Path $shotDir "phone_weather_after_install.png"
    & $adb -s $serial shell screencap -p /sdcard/wnl_after_install.png 2>&1 | Out-Null
    & $adb -s $serial pull /sdcard/wnl_after_install.png $shot 2>&1 | Out-Null
    Write-Log "已截图：$shot"
}

# ------------------------------------------------------------------ main
$adb = Find-Adb
Write-Log "adb: $adb"

$apkPath = if ([IO.Path]::IsPathRooted($Apk)) { $Apk } else { Join-Path $root $Apk }
if (-not (Test-Path $apkPath)) { throw "APK 不存在：$apkPath" }
Write-Log "APK: $apkPath ($((Get-Item $apkPath).Length) bytes)"

$serial = Resolve-Serial $adb
Write-Log "设备: $serial"
Write-Log ("安装前：" + (Get-InstalledVersion $adb $serial))

$ok = Install-WithPm $adb $serial $apkPath
if (-not $ok) { $ok = Install-WithAdb $adb $serial $apkPath }
if (-not $ok) {
    Write-Log "安装失败。可尝试加 -AllowUninstall（会清数据）或检查手机是否锁屏。"
    exit 1
}

Start-Sleep -Seconds 2
$after = Get-InstalledVersion $adb $serial
Write-Log ("安装后：" + $after)
if ($after -match "versionName=\?") {
    Write-Log "警告：无法读取版本号，请手动确认。"
}

if ($OpenWeather) { Open-Weather $adb $serial }

Write-Log "完成。"
exit 0
