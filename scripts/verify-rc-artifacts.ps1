# AgentGym final/RC 产物静态校验（P5-01B2A）
# 用法：pwsh -File scripts/verify-rc-artifacts.ps1 [-DebugApk <path>] [-ReleaseApk <path>]
#       [-ExpectedVersionName <version>] [-ExpectedVersionCode <code>]
# 默认从 app/build.gradle.kts 读取预期版本，校验 dist/ 下对应版本产物；对每个 APK 验证：
#   - applicationId = com.jason.agentgym
#   - versionName / versionCode（以构建配置为准，可经参数覆盖以校验历史产物）
#   - android.permission.INTERNET absent
#   - allowBackup = false
#   - MainActivity launcher / exported
#   - 默认通过 verify-current-content.py 独立重建当前初学者课程，校验 APK 与 metadata 身份
#   - 历史产物可显式传入 ExpectedVersionName/Code 与 ExpectedAssetSha256
# 任何一项不符合：exit 1
# 跨平台：Windows PowerShell 5.1 与 pwsh 均可运行；SDK 定位：ANDROID_HOME / ANDROID_SDK_ROOT / local.properties

[CmdletBinding()]
param(
    [string] $DebugApk = '',
    [string] $ReleaseApk = '',
    [string] $ExpectedVersionName = '',
    [int]    $ExpectedVersionCode = 0,
    [string] $ExpectedApplicationId = 'com.jason.agentgym',
    [string] $ExpectedAssetSha256 = '',
    [string] $Metadata = '',
    [string] $AssetEntry = 'assets/content/hello-agents/beginner-full-v1.0.json'
)

$ErrorActionPreference = 'Stop'
$script:failures = @()

function Fail([string] $msg) {
    $script:failures += $msg
    Write-Host ("FAIL: " + $msg) -ForegroundColor Red
}

function Resolve-SdkDir {
    foreach ($envName in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
        $v = [Environment]::GetEnvironmentVariable($envName)
        if ($v -and (Test-Path -LiteralPath $v)) { return $v }
    }
    # 从 local.properties 读取 sdk.dir（properties 转义：\\ -> \ , \: -> :)
    $root = Split-Path -Parent $PSScriptRoot
    $lp = [System.IO.Path]::Combine($root, 'local.properties')
    if (Test-Path -LiteralPath $lp) {
        foreach ($line in (Get-Content -LiteralPath $lp)) {
            if ($line -match '^sdk\.dir=(.+)$') {
                $v = $Matches[1]
                $v = $v -replace '\\\\', '\' -replace '\\:', ':'
                if (Test-Path -LiteralPath $v) { return $v }
            }
        }
    }
    return $null
}

function Find-Tool([string] $sdk, [string] $name) {
    $bt = [System.IO.Path]::Combine($sdk, 'build-tools')
    if (Test-Path -LiteralPath $bt) {
        $dirs = Get-ChildItem -LiteralPath $bt -Directory | Sort-Object Name -Descending
        foreach ($d in $dirs) {
            $p = [System.IO.Path]::Combine($d.FullName, $name)
            if (Test-Path -LiteralPath $p) { return $p }
        }
    }
    return $null
}

function Get-ZipEntrySha256([string] $apk, [string] $entryName) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem -ErrorAction SilentlyContinue
    $zip = [System.IO.Compression.ZipFile]::OpenRead($apk)
    try {
        $entry = $zip.GetEntry($entryName)
        if ($null -eq $entry) { return $null }
        $stream = $entry.Open()
        try {
            $sha = [System.Security.Cryptography.SHA256]::Create()
            try { return ([BitConverter]::ToString($sha.ComputeHash($stream)) -replace '-', '').ToLowerInvariant() }
            finally { $sha.Dispose() }
        } finally { $stream.Dispose() }
    } finally { $zip.Dispose() }
}

function Assert-Apk([string] $apk, [string] $aapt2, [string] $aapt) {
    Write-Host ("=== verify " + (Split-Path -Leaf $apk) + " ===")
    $beforeCount = $script:failures.Count
    $badging = & $aapt2 dump badging $apk 2>$null
    if ($LASTEXITCODE -ne 0 -or -not $badging) {
        # aapt2 不可用时回退 aapt
        $badging = & $aapt dump badging $apk 2>$null
    }
    if (-not $badging) { Fail "cannot dump badging: $apk"; return }

    $pkgMatch = [regex]::Match($badging, "package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'")
    if (-not $pkgMatch.Success) { Fail "badging has no package line: $apk"; return }
    if ($pkgMatch.Groups[1].Value -ne $ExpectedApplicationId) { Fail "applicationId = $($pkgMatch.Groups[1].Value), expected $ExpectedApplicationId" }
    if ([int]$pkgMatch.Groups[2].Value -ne $ExpectedVersionCode) { Fail "versionCode = $($pkgMatch.Groups[2].Value), expected $ExpectedVersionCode" }
    if ($pkgMatch.Groups[3].Value -ne $ExpectedVersionName) { Fail "versionName = $($pkgMatch.Groups[3].Value), expected $ExpectedVersionName" }

    $launchMatch = [regex]::Match($badging, "launchable-activity: name='([^']+)'")
    if ($launchMatch.Success -and $launchMatch.Groups[1].Value -ne "$ExpectedApplicationId.MainActivity") {
        Fail "launchable activity = $($launchMatch.Groups[1].Value), expected $ExpectedApplicationId.MainActivity"
    }
    if (-not $launchMatch.Success) { Fail "no launchable activity in badging: $apk" }

    # 权限：INTERNET absent
    $perms = & $aapt2 dump permissions $apk 2>$null
    if (-not $perms) { $perms = & $aapt dump permissions $apk 2>$null }
    if ($perms -match "android.permission.INTERNET") { Fail "INTERNET permission present in $apk" }

    # Manifest：allowBackup=false + MainActivity exported（MAIN/LAUNCHER）
    # aapt2 语法：aapt2 dump xmltree --file AndroidManifest.xml <apk>
    $xml = & $aapt2 dump xmltree --file AndroidManifest.xml $apk 2>$null
    if (-not $xml) { $xml = & $aapt dump xmltree $apk AndroidManifest.xml 2>$null }
    if (-not $xml) { Fail "cannot dump xmltree: $apk"; return }
    $allowLine = ($xml -split "`n" | Where-Object { $_ -match 'allowBackup' })
    if (-not $allowLine) { Fail "android:allowBackup attribute missing (defaults to true) in $apk" }
    else {
        $line = $allowLine[0]
        # aapt2: A: ...android:allowBackup(0x...)=false / =true；aapt: (type 0x12)0x0 / 0xffffffff
        if ($line -match '=true' -or $line -match '0xffffffff') { Fail "allowBackup = true in $apk" }
    }
    if (-not ($xml -match 'com\.jason\.agentgym\.MainActivity')) { Fail "MainActivity not found in manifest: $apk" }
    if (-not ($xml -match 'android\.intent\.action\.MAIN') -or -not ($xml -match 'android\.intent\.category\.LAUNCHER')) {
        Fail "MainActivity lacks MAIN/LAUNCHER intent filter in $apk"
    }

    # 内嵌 asset SHA-256
    $sha = Get-ZipEntrySha256 $apk $AssetEntry
    if (-not $sha) { Fail "asset $AssetEntry missing in $apk" }
    elseif ($sha -ne $ExpectedAssetSha256) { Fail "asset SHA-256 = $sha, expected $ExpectedAssetSha256" }
    else { Write-Host "asset SHA-256 OK: $sha" }

    if ($script:failures.Count -eq $beforeCount) {
        Write-Host ("OK: " + (Split-Path -Leaf $apk))
    }
}

# --- main ---
$root = Split-Path -Parent $PSScriptRoot
# Use the same source configuration as package-rc.ps1, never infer the expected
# version from the APK or its metadata. Explicit historical expectations win.
if (-not $PSBoundParameters.ContainsKey('ExpectedVersionName') -or
    -not $PSBoundParameters.ContainsKey('ExpectedVersionCode')) {
    $buildFile = [System.IO.Path]::Combine($root, 'app', 'build.gradle.kts')
    $buildContent = Get-Content -LiteralPath $buildFile -Raw
    if (-not $PSBoundParameters.ContainsKey('ExpectedVersionName')) {
        $matchName = [regex]::Match($buildContent, 'versionName\s*=\s*"([^"]+)"')
        if (-not $matchName.Success) { throw 'Cannot read versionName from app/build.gradle.kts' }
        $ExpectedVersionName = $matchName.Groups[1].Value
    }
    if (-not $PSBoundParameters.ContainsKey('ExpectedVersionCode')) {
        $matchCode = [regex]::Match($buildContent, 'versionCode\s*=\s*(\d+)')
        if (-not $matchCode.Success) { throw 'Cannot read versionCode from app/build.gradle.kts' }
        $ExpectedVersionCode = [int]$matchCode.Groups[1].Value
    }
}
if ([string]::IsNullOrWhiteSpace($ExpectedVersionName) -or $ExpectedVersionCode -le 0) {
    throw 'Expected versionName must be non-empty and versionCode must be positive'
}
Write-Host "Expected version: $ExpectedVersionName / code$ExpectedVersionCode"

$sdk = Resolve-SdkDir
if (-not $sdk) { Write-Host '无法定位 Android SDK（ANDROID_HOME / ANDROID_SDK_ROOT / local.properties）'; exit 1 }
Write-Host "SDK: $sdk"

$aapt2 = Find-Tool $sdk 'aapt2.exe'
$aapt  = Find-Tool $sdk 'aapt.exe'
if (-not $aapt2) { $aapt2 = Find-Tool $sdk 'aapt2' }
if (-not $aapt)  { $aapt  = Find-Tool $sdk 'aapt' }
if (-not $aapt2 -and -not $aapt) { Write-Host '无法定位 aapt2 / aapt（build-tools 缺失）'; exit 1 }

if (-not $DebugApk) {
    $dist = [System.IO.Path]::Combine($root, 'dist')
    $m = Get-ChildItem -LiteralPath $dist -Filter "AgentGym-$ExpectedVersionName-debug.apk" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($m) { $DebugApk = $m.FullName }
}
if (-not $ReleaseApk) {
    $dist = [System.IO.Path]::Combine($root, 'dist')
    $m = Get-ChildItem -LiteralPath $dist -Filter "AgentGym-$ExpectedVersionName-release-unsigned.apk" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($m) { $ReleaseApk = $m.FullName }
}

if (-not $DebugApk) { Fail '未指定 -DebugApk 且 dist 中无匹配 debug APK' }
if (-not $ReleaseApk) { Fail '未指定 -ReleaseApk 且 dist 中无匹配 release APK' }

if ($PSBoundParameters.ContainsKey('ExpectedAssetSha256')) {
    if ($ExpectedAssetSha256 -notmatch '^[0-9a-fA-F]{64}$') {
        throw 'Explicit historical ExpectedAssetSha256 must be a SHA-256 digest'
    }
    if ($Metadata) { throw 'Metadata verification requires the current producer identity' }
    Write-Host 'Identity mode: explicit historical expectations'
} else {
    if (-not $Metadata) {
        $Metadata = [System.IO.Path]::Combine($root, 'dist', "AgentGym-$ExpectedVersionName-metadata.json")
    }
    $contract = [System.IO.Path]::Combine($PSScriptRoot, 'verify-current-content.py')
    $identityJson = & python $contract --metadata $Metadata --apk $DebugApk --apk $ReleaseApk
    if ($LASTEXITCODE -ne 0) { throw 'Current content producer/metadata contract failed' }
    $identity = $identityJson | ConvertFrom-Json
    $ExpectedAssetSha256 = $identity.rawSha256
    Write-Host "Identity mode: verified producer $($identity.contentVersion)"
}

if ($DebugApk -and (Test-Path -LiteralPath $DebugApk)) { Assert-Apk $DebugApk $aapt2 $aapt } elseif ($DebugApk) { Fail "debug APK 不存在: $DebugApk" }
if ($ReleaseApk -and (Test-Path -LiteralPath $ReleaseApk)) { Assert-Apk $ReleaseApk $aapt2 $aapt } elseif ($ReleaseApk) { Fail "release APK 不存在: $ReleaseApk" }

if ($script:failures.Count -gt 0) {
    Write-Host ("===== " + $script:failures.Count + " FAILURE(S) =====") -ForegroundColor Red
    foreach ($f in $script:failures) { Write-Host (" - " + $f) -ForegroundColor Red }
    exit 1
}
Write-Host '===== verify-rc-artifacts: ALL PASS ====='
exit 0
