# 构建 Android 调试包（Windows / PowerShell）
# 用法: powershell -ExecutionPolicy Bypass -File tools/build_android.ps1 [-Task assembleDebug]
param(
    [string]$Task = "assembleDebug"
)
$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
if (-not (Test-Path $env:JAVA_HOME)) {
    $jbr = Get-ChildItem "C:\Program Files\Android\Android Studio" -Directory -Filter "jbr" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jbr) { $env:JAVA_HOME = $jbr.FullName }
}
Push-Location "D:\project\calendar\android"
try {
    & .\gradlew.bat ":app:$Task" --offline
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
