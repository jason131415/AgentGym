# AgentGym Beta 打包脚本（P3-02）
# 用法：在仓库根目录执行  powershell -ExecutionPolicy Bypass -File scripts\package-beta.ps1
# 前置：./gradlew assembleDebug assembleRelease 已成功（或本脚本先调用 gradlew）
# 职责：复制 APK -> 读取版本名 -> 重命名 -> 计算 SHA-256 -> 写入 dist/
# 约束：脚本不包含绝对用户路径 / 密码 / keystore / token

$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$dist = Join-Path $root 'dist'
$debugApk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
$releaseApk = Join-Path $root 'app\build\outputs\apk\release\app-release-unsigned.apk'

if (-not (Test-Path $debugApk) -or -not (Test-Path $releaseApk)) {
    Write-Host 'APK 缺失，先执行 ./gradlew assembleDebug assembleRelease'
    exit 1
}

# 读取版本名（与 app/build.gradle.kts 保持一致，从源码解析，避免硬编码漂移）
$buildFile = Join-Path $root 'app\build.gradle.kts'
$match = Select-String -Path $buildFile -Pattern 'versionName\s*=\s*"([^"]+)"'
if (-not $match) {
    Write-Host '无法从 app/build.gradle.kts 读取 versionName'
    exit 1
}
$version = $match.Matches[0].Groups[1].Value

New-Item -ItemType Directory -Force -Path $dist | Out-Null

$pairs = @(
    @{ Src = $debugApk;  Name = "AgentGym-$version-debug.apk" },
    @{ Src = $releaseApk; Name = "AgentGym-$version-release-unsigned.apk" }
)

foreach ($p in $pairs) {
    $dest = Join-Path $dist $p.Name
    Copy-Item -Force $p.Src $dest
    $hash = (Get-FileHash -Algorithm SHA256 -Path $dest).Hash.ToLowerInvariant()
    Set-Content -Path "$dest.sha256" -Value "$hash  $($p.Name)" -Encoding utf8
    $size = (Get-Item $dest).Length
    Write-Host ("{0}  size={1:N0} bytes  sha256={2}" -f $p.Name, $size, $hash)
}

Write-Host "Beta 打包完成：$dist"
