# AgentGym final/RC 打包脚本（P5-01B2A；P5-01A 起用于 RC，现用于 final 版本）
# 用法：在仓库根目录执行  pwsh -File scripts/package-rc.ps1   （Windows PowerShell / pwsh 均可）
# 前置：./gradlew assembleDebug assembleRelease 已成功
# 职责：复制 APK -> 读取版本名/版本号/git HEAD -> 重命名 -> 计算 SHA-256 -> 写 metadata.json -> 写入 dist/
# 约束：脚本不包含绝对用户路径 / 密码 / keystore / token；路径一律用跨平台 Path API；
#       metadata 中只记录相对文件名，不写用户绝对路径。
# 跨平台：Windows PowerShell 5.1 与 PowerShell Core (pwsh) 均可运行，CI (ubuntu) 用 pwsh 执行。

[CmdletBinding()]
param(
    [string] $ContentCanonicalSha256 = ''
)

$ErrorActionPreference = 'Stop'

function Resolve-Root {
    # $PSScriptRoot -> scripts/ ; 父目录即仓库根
    $root = Split-Path -Parent $PSScriptRoot
    return [System.IO.Path]::GetFullPath($root)
}

$root = Resolve-Root
$dist = [System.IO.Path]::Combine($root, 'dist')
$debugApk = [System.IO.Path]::Combine($root, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk')
$releaseApk = [System.IO.Path]::Combine($root, 'app', 'build', 'outputs', 'apk', 'release', 'app-release-unsigned.apk')
$asset = [System.IO.Path]::Combine($root, 'app', 'src', 'main', 'assets', 'content', 'hello-agents', 'beginner-full-v1.0.json')

if (-not (Test-Path -LiteralPath $debugApk) -or -not (Test-Path -LiteralPath $releaseApk)) {
    Write-Host 'APK 缺失，先执行 ./gradlew assembleDebug assembleRelease'
    exit 1
}
if (-not (Test-Path -LiteralPath $asset)) {
    Write-Host "bundled asset 缺失: $asset"
    exit 1
}

# Independently rebuild the accepted candidate before trusting the asset or APKs.
# An explicit canonical expectation is an assertion, never a metadata override.
$contract = [System.IO.Path]::Combine($PSScriptRoot, 'verify-current-content.py')
$identityJson = & python $contract --apk $debugApk --apk $releaseApk
if ($LASTEXITCODE -ne 0) { throw 'Current content producer/APK contract failed' }
$identity = $identityJson | ConvertFrom-Json
if ($PSBoundParameters.ContainsKey('ContentCanonicalSha256') -and
    $ContentCanonicalSha256 -ne $identity.canonical) {
    throw 'ContentCanonicalSha256 differs from verified producer identity'
}
$ContentCanonicalSha256 = $identity.canonical

# 读取版本名 / 版本号（与 app/build.gradle.kts 保持一致，从源码解析，避免硬编码漂移）
$buildFile = [System.IO.Path]::Combine($root, 'app', 'build.gradle.kts')
$content = Get-Content -LiteralPath $buildFile -Raw
$mVersionName = [regex]::Match($content, 'versionName\s*=\s*"([^"]+)"')
$mVersionCode = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
if (-not $mVersionName.Success -or -not $mVersionCode.Success) {
    Write-Host '无法从 app/build.gradle.kts 读取 versionName / versionCode'
    exit 1
}
$version = $mVersionName.Groups[1].Value
$versionCode = [int]$mVersionCode.Groups[1].Value
$applicationId = 'com.jason.agentgym'

# git HEAD（metadata 使用）
$gitCommit = (& git -C $root rev-parse HEAD 2>$null).Trim()
if (-not $gitCommit) { $gitCommit = 'unknown' }

New-Item -ItemType Directory -Force -Path $dist | Out-Null

function Get-Sha256([string] $path) {
    return (Get-FileHash -Algorithm SHA256 -LiteralPath $path).Hash.ToLowerInvariant()
}

$debugName = "AgentGym-$version-debug.apk"
$releaseName = "AgentGym-$version-release-unsigned.apk"
$pairs = @(
    @{ Src = $debugApk;  Name = $debugName },
    @{ Src = $releaseApk; Name = $releaseName }
)

$bundledAssetSha256 = Get-Sha256 $asset

foreach ($p in $pairs) {
    $dest = [System.IO.Path]::Combine($dist, $p.Name)
    Copy-Item -LiteralPath $p.Src -Destination $dest -Force
    $hash = Get-Sha256 $dest
    $size = (Get-Item -LiteralPath $dest).Length
    # sha256 文件内容为 "<hash>  <filename>"（与 sha256sum 兼容）
    [System.IO.File]::WriteAllText(
        "$dest.sha256",
        "$hash  $($p.Name)`n",
        (New-Object System.Text.UTF8Encoding $false)
    )
    Write-Host ("{0}  size={1:N0} bytes  sha256={2}" -f $p.Name, $size, $hash)
}

# metadata.json：只写相对文件名（dist 内），不写用户绝对路径
$debugApkFile = [System.IO.Path]::Combine($dist, $debugName)
$releaseApkFile = [System.IO.Path]::Combine($dist, $releaseName)
$metadata = [ordered]@{
    versionName       = $version
    versionCode       = $versionCode
    applicationId     = $applicationId
    gitCommit         = $gitCommit
    debugApk = [ordered]@{
        file      = $debugName
        sizeBytes = (Get-Item -LiteralPath $debugApkFile).Length
        sha256    = Get-Sha256 $debugApkFile
    }
    releaseUnsignedApk = [ordered]@{
        file      = $releaseName
        sizeBytes = (Get-Item -LiteralPath $releaseApkFile).Length
        sha256    = Get-Sha256 $releaseApkFile
    }
    bundledAssetSha256   = $bundledAssetSha256
    contentVersion      = $identity.contentVersion
    bundledAssets       = $identity.assets
    contentCanonicalSha256 = $ContentCanonicalSha256
}
$metadataPath = [System.IO.Path]::Combine($dist, "AgentGym-$version-metadata.json")
$metadata | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $metadataPath -Encoding utf8
$metadataHash = Get-Sha256 $metadataPath
[IO.File]::WriteAllText(($metadataPath + '.sha256'), "$metadataHash  $([IO.Path]::GetFileName($metadataPath))`n", (New-Object System.Text.UTF8Encoding $false))

& python $contract --metadata $metadataPath
if ($LASTEXITCODE -ne 0) { throw 'Generated metadata failed independent content verification' }

Write-Host "RC 打包完成：$dist"
Write-Host "metadata: $metadataPath"
