# Static production identity verification. This never signs, installs, or declares RC READY.
# PowerShell 7+. Dot sourcing exposes pure contract functions for focused tests.
[CmdletBinding()]
param(
    [string] $Apk = '',
    [string] $ExpectedVersionName = '',
    [int] $ExpectedVersionCode = 0,
    [string] $ExpectedSignerSha256 = '',
    [string] $ExpectedApplicationId = 'com.jason.agentgym',
    [ValidateSet('Current', 'HistoricalV111')][string] $IdentityMode = 'Current',
    [string] $ExpectedAssetSha256 = '',
    [string] $ExpectedSourceCommit = '',
    [string] $BuildReceipt = '',
    [string] $UnsignedApk = '',
    [string] $Metadata = '',
    [string] $Sidecar = '',
    [string] $Receipt = ''
)

function Assert-AG([bool] $Condition, [string] $Message) {
    if (-not $Condition) { throw $Message }
}
function Get-AGSha([string] $Path) {
    return (Get-FileHash -Algorithm SHA256 -LiteralPath $Path -ErrorAction Stop).Hash.ToLowerInvariant()
}
function Invoke-AGNative([string] $Tool, [string[]] $Arguments, [int] $TimeoutSeconds = 60) {
    $displayTool = $Tool
    # Invoke the SDK's Java entrypoint directly on Windows. cmd/batch quoting
    # would reinterpret paths and cannot safely forward arbitrary arguments.
    if ($IsWindows -and [IO.Path]::GetFileName($Tool) -ieq 'apksigner.bat') {
        $jar = Join-Path (Split-Path -Parent $Tool) 'lib/apksigner.jar'
        Assert-AG (Test-Path -LiteralPath $jar -PathType Leaf) 'apksigner.jar missing'
        $Tool = 'java'
        $Arguments = @('-jar', $jar) + $Arguments
    }
    $info = [System.Diagnostics.ProcessStartInfo]::new()
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $info.FileName = $Tool
    Assert-AG (-not $IsWindows -or $Tool -notmatch '\.(bat|cmd)$') 'Unsupported batch tool; use a native entrypoint'
    foreach ($value in $Arguments) { $info.ArgumentList.Add($value) }
    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $info
    try {
        Assert-AG ($process.Start()) "Tool did not start: $Tool"
        $stdout = $process.StandardOutput.ReadToEndAsync()
        $stderr = $process.StandardError.ReadToEndAsync()
        if (-not $process.WaitForExit($TimeoutSeconds * 1000)) {
            $process.Kill($true)
            throw "Tool timeout: $Tool"
        }
        $output = $stdout.GetAwaiter().GetResult()
        $errorText = $stderr.GetAwaiter().GetResult()
        Assert-AG ($process.ExitCode -eq 0) "Tool failed (exit $($process.ExitCode)): $displayTool [$Tool]; $errorText"
        return $output
    } finally { $process.Dispose() }
}
function Find-AGSdk {
    foreach ($name in @('ANDROID_HOME', 'ANDROID_SDK_ROOT')) {
        $value = [Environment]::GetEnvironmentVariable($name)
        if ($value -and (Test-Path -LiteralPath $value -PathType Container)) { return $value }
    }
    $localProperties = Join-Path (Split-Path -Parent $PSScriptRoot) 'local.properties'
    if (Test-Path -LiteralPath $localProperties) {
        foreach ($line in Get-Content -LiteralPath $localProperties) {
            if ($line -match '^sdk\.dir=(.+)$') {
                $value = $Matches[1] -replace '\\\\', '\' -replace '\\:', ':'
                if (Test-Path -LiteralPath $value -PathType Container) { return $value }
            }
        }
    }
    throw 'Android SDK not found'
}
function Find-AGTool([string] $Sdk, [string] $Name) {
    foreach ($directory in Get-ChildItem -LiteralPath (Join-Path $Sdk 'build-tools') -Directory -ErrorAction Stop | Sort-Object Name -Descending) {
        foreach ($suffix in @('', '.exe', '.bat')) {
            $candidate = Join-Path $directory.FullName ($Name + $suffix)
            if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
        }
    }
    throw "Android build-tool missing: $Name"
}
function Get-AGJson([string] $Path) {
    Assert-AG (Test-Path -LiteralPath $Path -PathType Leaf) "JSON file missing: $Path"
    $value = Get-Content -LiteralPath $Path -Raw -Encoding utf8 | ConvertFrom-Json -ErrorAction Stop
    Assert-AG ($null -ne $value -and $value -is [pscustomobject]) 'JSON object required'
    return $value
}
function Assert-AGFields($Actual, $Expected, [string] $Prefix) {
    Assert-AG ($Actual -is [pscustomobject]) "$Prefix object required"
    foreach ($field in $Expected.GetEnumerator()) {
        $property = $Actual.PSObject.Properties[$field.Key]
        Assert-AG ($null -ne $property) "$Prefix missing field: $($field.Key)"
        $value = $property.Value
        if ($field.Value -is [string]) {
            Assert-AG ($value -is [string] -and $value -ceq $field.Value) "$Prefix mismatch/type: $($field.Key)"
        } elseif ($field.Value -is [bool]) {
            Assert-AG ($value -is [bool] -and $value -eq $field.Value) "$Prefix mismatch/type: $($field.Key)"
        } else {
            Assert-AG (($value -is [int] -or $value -is [long]) -and $value -eq $field.Value) "$Prefix mismatch/type: $($field.Key)"
        }
    }
}
function Get-AGCurrentConfig([string] $Root) {
    $text = Get-Content -LiteralPath (Join-Path $Root 'app/build.gradle.kts') -Raw
    $expected = [ordered]@{ versionName = '1.2.0'; versionCode = 7; applicationId = 'com.jason.agentgym'; minSdk = 24; targetSdk = 37; compileSdk = 37 }
    foreach ($key in $expected.Keys) {
        $pattern = if ($expected[$key] -is [string]) { '(?m)^\s*' + $key + '\s*=\s*"([^"]+)"\s*$' } else { '(?m)^\s*' + $key + '\s*=\s*(\d+)\s*$' }
        $matches = [regex]::Matches($text, $pattern)
        Assert-AG ($matches.Count -eq 1 -and $matches[0].Groups[1].Value -ceq [string]$expected[$key]) "Frozen current source mismatch/missing: $key"
    }
    $db = Get-Content -LiteralPath (Join-Path $Root 'app/src/main/java/com/jason/agentgym/core/database/AppDatabase.kt') -Raw
    Assert-AG ($db -match '\bversion\s*=\s*10\b') 'Source Room database version mismatch'
    return $expected
}
function Get-AGSourceInputSha([string] $Root, [string] $Commit) {
    Assert-AG ($Commit -cmatch '^[0-9a-f]{40}$') 'ExpectedSourceCommit must be a full source SHA'
    $resolved = (Invoke-AGNative 'git' @('-C', $Root, 'rev-parse', ($Commit + '^{commit}'))).Trim()
    Assert-AG ($resolved -ceq $Commit) 'Source commit unavailable'
    $paths = @('app', 'content-src', 'tools', 'scripts', 'gradle', 'gradlew', 'gradlew.bat', 'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties')
    $null = Invoke-AGNative 'git' (@('-C', $Root, 'diff', '--exit-code', $Commit, '--') + $paths)
    $null = Invoke-AGNative 'git' (@('-C', $Root, 'diff', '--cached', '--exit-code', $Commit, '--') + $paths)
    $untracked = Invoke-AGNative 'git' (@('-C', $Root, 'ls-files', '--others', '--exclude-standard', '--') + $paths)
    Assert-AG ([string]::IsNullOrWhiteSpace($untracked)) 'Untracked build inputs refused'
    $files = Invoke-AGNative 'git' (@('-C', $Root, 'ls-tree', '-r', '--name-only', $Commit, '--') + $paths)
    $manifest = [System.Text.StringBuilder]::new()
    foreach ($file in $files.Split("`n", [System.StringSplitOptions]::RemoveEmptyEntries)) {
        $path = $file.TrimEnd("`r")
        $null = $manifest.Append($path + "`t" + (Get-AGSha (Join-Path $Root $path)) + "`n")
    }
    Assert-AG ($manifest.Length -gt 0) 'Empty source manifest'
    return [Convert]::ToHexString([System.Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($manifest.ToString()))).ToLowerInvariant()
}
function Assert-AGBadging([string] $Badging, [string] $Version, [int] $Code) {
    $package = [regex]::Match($Badging, "package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'")
    Assert-AG $package.Success 'APK package metadata missing'
    Assert-AG ($package.Groups[1].Value -ceq 'com.jason.agentgym') 'APK applicationId mismatch'
    Assert-AG ($package.Groups[2].Value -ceq [string]$Code) 'APK versionCode mismatch'
    Assert-AG ($package.Groups[3].Value -ceq $Version) 'APK versionName mismatch'
    Assert-AG ($Badging -match "(?m)^sdkVersion:'24'\s*$") 'APK minSdk mismatch/missing'
    Assert-AG ($Badging -match "(?m)^targetSdkVersion:'37'\s*$") 'APK targetSdk mismatch/missing'
    Assert-AG ($Badging -match "compileSdkVersion='37'") 'APK compileSdk mismatch/missing'
    Assert-AG ($Badging -match "launchable-activity: name='com\.jason\.agentgym\.MainActivity'") 'MainActivity launcher missing'
}
function Assert-AGSignature([string] $Signature) {
    Assert-AG ($Signature -match '(?m)^Verifies\s*$') 'Signature result unparseable'
    $count = [regex]::Matches($Signature, '(?m)^Number of signers:\s*(\d+)\s*$')
    Assert-AG ($count.Count -eq 1 -and $count[0].Groups[1].Value -ceq '1') 'Exactly one production signer required'
    $certs = [regex]::Matches($Signature, '(?m)^(?:V\d+(?:\.\d+)? Signer(?: #\d+)?|Signer #\d+): certificate SHA-256 digest:\s*([0-9a-fA-F]{64})\s*$')
    Assert-AG ($certs.Count -gt 0) 'Signer certificate SHA-256 digest missing'
    foreach ($cert in $certs) {
        if ($cert.Value -match 'Signer #(\d+):') { Assert-AG ($Matches[1] -ceq '1') 'Unapproved additional signer label refused' }
        Assert-AG ($cert.Groups[1].Value.ToLowerInvariant() -ceq '6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c') 'Production signer certificate SHA-256 mismatch'
    }
    foreach ($line in $Signature.Split("`n")) {
        if ($line -match 'certificate SHA-256 digest:') {
            Assert-AG ($line.Trim() -match '^(?:V\d+(?:\.\d+)? Signer(?: #\d+)?|Signer #\d+): certificate SHA-256 digest:\s*[0-9a-fA-F]{64}$') 'Unrecognized additional signer refused'
        }
    }
    Assert-AG ($Signature -match 'Verified using v2 scheme[^\r\n]*: true') 'API24-compatible v2 signature required'
    foreach ($scheme in @('v1', 'v2', 'v3', 'v3.1', 'v4')) {
        Assert-AG ($Signature -match ('Verified using ' + [regex]::Escape($scheme) + ' scheme[^\r\n]*: (true|false)')) "Signature scheme result missing: $scheme"
    }
}
function Assert-AGAsset([string] $Path, [string] $ExpectedSha) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Path).Path)
    try {
        $entries = @($zip.Entries | Where-Object FullName -CEQ 'assets/content/hello-agents/hello-agents-full-v3.0.json')
        Assert-AG ($entries.Count -eq 1) 'APK must contain exactly one runtime asset'
        $stream = $entries[0].Open()
        $sha = [Security.Cryptography.SHA256]::Create()
        try { $hash = [Convert]::ToHexString($sha.ComputeHash($stream)).ToLowerInvariant() }
        finally { $sha.Dispose(); $stream.Dispose() }
        Assert-AG ($hash -ceq $ExpectedSha) 'APK runtime asset raw SHA256 mismatch'
    } finally { $zip.Dispose() }
}
function Assert-AGSidecar([string] $Path, [string] $Sha, [string] $File) {
    $text = [IO.File]::ReadAllText((Resolve-Path -LiteralPath $Path).Path)
    Assert-AG ($text -cmatch ('\A' + $Sha + '  ' + [regex]::Escape($File) + '\r?\n\z')) 'Sidecar SHA256/filename/format mismatch'
}
function Assert-AGMetadata($Actual, $Expected, [string] $Path, [string] $Sha, [long] $Size) {
    Assert-AGFields $Actual $Expected 'Metadata'
    Assert-AGFields $Actual.apk ([ordered]@{ file = [IO.Path]::GetFileName($Path); sha256 = $Sha; sizeBytes = $Size }) 'Metadata.apk'
    Assert-AGFields $Actual.signing ([ordered]@{ certificateSha256 = '6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c' }) 'Metadata.signing'
    Assert-AG ($Actual.evidence -is [string] -and -not [string]::IsNullOrWhiteSpace($Actual.evidence)) 'Metadata evidence entry missing/type'
}
function Assert-AGBuildReceipt($Build, [string] $Commit, [string] $SourceSha, [string] $ApkSha) {
    Assert-AGFields $Build ([ordered]@{schemaVersion=1; sourceCommit=$Commit; sourceInputSha256=$SourceSha; apkSha256=$ApkSha; cleanSource=$true}) 'Build receipt'
    Assert-AG ($Build.unsignedApkSha256 -is [string] -and $Build.unsignedApkSha256 -cmatch '^[0-9a-f]{64}$') 'Build receipt unsigned APK identity missing'
    Assert-AG ($Build.buildCommand -is [string] -and $Build.buildCommand -match '\bassembleRelease\b') 'Build receipt command missing'
    Assert-AG ($Build.evidence -is [string] -and -not [string]::IsNullOrWhiteSpace($Build.evidence)) 'Build receipt evidence missing'
}

if ($MyInvocation.InvocationName -eq '.') { return }
$ErrorActionPreference = 'Stop'
try {
    $root = Split-Path -Parent $PSScriptRoot
    Assert-AG (-not $Receipt -or -not (Test-Path -LiteralPath $Receipt)) 'Receipt already exists; stale/frozen success receipt refused'
    $signer = '6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c'
    Assert-AG (-not $ExpectedSignerSha256 -or $ExpectedSignerSha256.ToLowerInvariant() -ceq $signer) 'Expected signer differs from frozen production identity'
    Assert-AG ($ExpectedApplicationId -ceq 'com.jason.agentgym') 'Expected applicationId differs from frozen identity'
    if ($IdentityMode -ceq 'HistoricalV111') {
        Assert-AG ($ExpectedVersionName -ceq '1.1.1' -and $ExpectedVersionCode -eq 6 -and $ExpectedSignerSha256.ToLowerInvariant() -ceq $signer) 'Historical mode requires complete explicit frozen version/code/signer'
        Assert-AG (-not $ExpectedSourceCommit -and -not $BuildReceipt -and -not $UnsignedApk -and -not $Metadata -and -not $Sidecar) 'Historical/current mode parameters mixed; historical APK-only verification preserves original metadata'
        $version = '1.1.1'; $code = 6
        $raw = '8c15dc87e3dfb33bff5f5c6ccfdbaf0e4ea084c2843898a566024c2e584e9a52'
    } else {
        $config = Get-AGCurrentConfig $root
        Assert-AG (-not $ExpectedVersionName -or $ExpectedVersionName -ceq $config.versionName) 'Expected versionName differs from frozen current source'
        Assert-AG (-not $PSBoundParameters.ContainsKey('ExpectedVersionCode') -or $ExpectedVersionCode -eq $config.versionCode) 'Expected versionCode differs from frozen current source'
        $version = $config.versionName; $code = $config.versionCode
        $raw = 'e4b7504216ffe91f4bc9303321c7a2f4e8e72ee20f32dd709086a450fa61c362'
    }
    Assert-AG (-not $PSBoundParameters.ContainsKey('ExpectedAssetSha256') -or $ExpectedAssetSha256 -ceq $raw) 'Expected asset identity differs from frozen mode'
    Assert-AG (Test-Path -LiteralPath $Apk -PathType Leaf) 'APK not found'
    $sha = Get-AGSha $Apk; $size = (Get-Item -LiteralPath $Apk).Length
    $sdk = Find-AGSdk; $aapt = Find-AGTool $sdk 'aapt'; $apksigner = Find-AGTool $sdk 'apksigner'
    $badging = Invoke-AGNative $aapt @('dump', 'badging', $Apk)
    Assert-AGBadging $badging $version $code
    $permissions = Invoke-AGNative $aapt @('dump', 'permissions', $Apk)
    Assert-AG ($permissions -notmatch 'android\.permission\.INTERNET') 'INTERNET permission present'
    $manifest = Invoke-AGNative $aapt @('dump', 'xmltree', $Apk, 'AndroidManifest.xml')
    Assert-AG ($manifest -match 'android:allowBackup[^\r\n]*(?:=false|0x0\b)') 'allowBackup must be false'
    Assert-AG ($manifest -notmatch 'android:debuggable[^\r\n]*(?:=true|0xffffffff)') 'Production APK must not be debuggable'
    $activity = [regex]::Match($manifest, 'E: activity\b[^\r\n]*[\s\S]*?A: android:name[^\r\n]*MainActivity[\s\S]*?(?=\r?\n\s*E: (?:activity|service|receiver|provider)\b|\z)')
    Assert-AG ($activity.Success -and $activity.Value -match 'android:exported[^\r\n]*(?:=true|0xffffffff)' -and $activity.Value -match 'android\.intent\.action\.MAIN' -and $activity.Value -match 'android\.intent\.category\.LAUNCHER') 'Exported MainActivity MAIN/LAUNCHER contract failed'
    Assert-AGAsset $Apk $raw
    if ($IdentityMode -ceq 'Current') {
        $identityJson = Invoke-AGNative 'python' @((Join-Path $PSScriptRoot 'verify-current-content.py'), '--apk', $Apk)
        $identity = $identityJson | ConvertFrom-Json -ErrorAction Stop
        Assert-AGFields $identity ([ordered]@{rawSha256=$raw; canonical='66ee8fcc0a12cdc1a30af2f1917c4530c3067d1a86de9511dc895d905eb7af76'; contentVersion='3.0+5caceca4e4c9.p6-02g-final2-closure1'; oldBlocks=2417; newBlocks=2424; questions=369}) 'Producer'
    }
    $signature = Invoke-AGNative $apksigner @('verify', '--verbose', '--print-certs', $Apk)
    Assert-AGSignature $signature
    $expected = [ordered]@{}
    if ($IdentityMode -ceq 'HistoricalV111') {
        Assert-AG ($sha -ceq '235707a86e74c6bbb316df023e10520f4b7cb4e021108116a94923210c6d5d42' -and $size -eq 12431920) 'Frozen historical APK byte identity mismatch'
    } else {
        $sourceSha = Get-AGSourceInputSha $root $ExpectedSourceCommit
        $build = Get-AGJson $BuildReceipt
        Assert-AGBuildReceipt $build $ExpectedSourceCommit $sourceSha $sha
        if (-not $UnsignedApk) { $UnsignedApk = Join-Path $root 'app/build/outputs/apk/release/app-release-unsigned.apk' }
        Assert-AG ((Get-AGSha $UnsignedApk) -ceq $build.unsignedApkSha256) 'Independent unsigned APK/build receipt mismatch'
        Assert-AGBadging (Invoke-AGNative $aapt @('dump', 'badging', $UnsignedApk)) $version $code
        Assert-AGAsset $UnsignedApk $raw
        $expected = [ordered]@{schemaVersion=1; identityMode='Current'; versionName=$version; versionCode=$code; applicationId='com.jason.agentgym'; sourceCommit=$ExpectedSourceCommit; gitCommit=$ExpectedSourceCommit; sourceInputSha256=$sourceSha; buildReceiptSha256=(Get-AGSha $BuildReceipt); unsignedApkSha256=$build.unsignedApkSha256; minSdk=24; targetSdk=37; compileSdk=37; databaseVersion=10; databaseVersionBasis='SOURCE_DECLARATION_PENDING_SIGNED_DEVICE_VALIDATION'; contentVersion=$identity.contentVersion; bundledAssetSha256=$raw; contentCanonicalSha256=$identity.canonical; evidence=$build.evidence}
        if ($Metadata) {
            Assert-AG ([IO.Path]::GetFileName($Apk) -ceq "AgentGym-$version.apk") 'Packaged APK filename mismatch'
            Assert-AGMetadata (Get-AGJson $Metadata) $expected $Apk $sha $size
            if (-not $Sidecar) { $Sidecar = "$Apk.sha256" }
            Assert-AGSidecar $Sidecar $sha ([IO.Path]::GetFileName($Apk))
        } else { Assert-AG (-not $Sidecar) 'Sidecar requires metadata verification' }
    }
    Assert-AG ((Get-AGSha $Apk) -ceq $sha) 'APK drift during verification'
    $result = [ordered]@{status='STATIC_IDENTITY_VERIFIED'; identityMode=$IdentityMode; apkSha256=$sha; sizeBytes=$size; expectedMetadata=$expected; signature=$signature; badging=$badging; pending='Signed RC device/upgrade/DB10/risk acceptance; this is not RC READY'}
    if ($Receipt) { [IO.File]::WriteAllText([IO.Path]::GetFullPath($Receipt), (($result | ConvertTo-Json -Depth 8) + "`n"), [Text.UTF8Encoding]::new($false)) }
    Write-Output "STATIC PASS: production APK; mode=$IdentityMode; sha256=$sha; signed-device gates pending"
    exit 0
} catch {
    Write-Error -Message $_.Exception.Message -ErrorAction Continue
    exit 1
}
