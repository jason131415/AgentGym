# Copies an already signed APK. Never builds, signs, aligns, or installs it.
[CmdletBinding()]
param(
    [string] $ExpectedSignerSha256 = '',
    [int] $ExpectedVersionCode = 0,
    [string] $ExpectedSourceCommit = '',
    [string] $BuildReceipt = '',
    [string] $UnsignedApk = '',
    [string] $Apk = '',
    [string] $OutputDirectory = ''
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$stage = $null
try {
    $buildText = Get-Content -LiteralPath (Join-Path $root 'app/build.gradle.kts') -Raw
    $nameMatch = [regex]::Match($buildText, '(?m)^\s*versionName\s*=\s*"([^"]+)"\s*$')
    $codeMatch = [regex]::Match($buildText, '(?m)^\s*versionCode\s*=\s*(\d+)\s*$')
    if (-not $nameMatch.Success -or -not $codeMatch.Success) { throw 'Source version metadata missing' }
    $versionName = $nameMatch.Groups[1].Value
    $versionCode = [int]$codeMatch.Groups[1].Value
    if ($versionName -cne '1.2.0' -or $versionCode -ne 7) { throw 'Source differs from frozen current 1.2.0/code7' }
    if ($PSBoundParameters.ContainsKey('ExpectedVersionCode') -and $ExpectedVersionCode -ne $versionCode) { throw 'Expected versionCode mismatch' }
    $signer = '6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c'
    if ($ExpectedSignerSha256 -and $ExpectedSignerSha256.ToLowerInvariant() -cne $signer) { throw 'Expected signer differs from frozen production certificate' }
    if (-not $Apk) { $Apk = Join-Path $root 'app/build/outputs/apk/release/app-release.apk' }
    if (-not $BuildReceipt) { $BuildReceipt = Join-Path $root 'build/production/build-receipt.json' }
    if (-not $UnsignedApk) { $UnsignedApk = Join-Path $root 'app/build/outputs/apk/release/app-release-unsigned.apk' }
    if (-not $OutputDirectory) { $OutputDirectory = Join-Path $root 'dist/production-1.2.0' }
    $OutputDirectory = [IO.Path]::GetFullPath($OutputDirectory)
    # No stale dist may be silently reused or overwritten, even after an earlier failure.
    if (Test-Path -LiteralPath $OutputDirectory) { throw 'OutputDirectory already exists; stale/frozen output refused' }
    $parent = Split-Path -Parent $OutputDirectory
    New-Item -ItemType Directory -Path $parent -Force | Out-Null
    $stage = Join-Path $parent ('.INVALID-production-' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $stage | Out-Null
    $verification = Join-Path $stage 'verification.json'
    $verifier = Join-Path $PSScriptRoot 'verify-production-apk.ps1'
    $shell = (Get-Process -Id $PID).Path
    $arguments = @('-NoProfile', '-File', $verifier, '-ExpectedVersionName', $versionName, '-ExpectedVersionCode', [string]$versionCode, '-ExpectedSignerSha256', $signer, '-ExpectedSourceCommit', $ExpectedSourceCommit, '-BuildReceipt', $BuildReceipt, '-UnsignedApk', $UnsignedApk)
    & $shell @arguments -Apk $Apk -Receipt $verification
    if ($LASTEXITCODE -ne 0) { throw 'Production APK/source verification failed; stage INVALID' }
    $verified = Get-Content -LiteralPath $verification -Raw -Encoding utf8 | ConvertFrom-Json -ErrorAction Stop
    if ($verified.status -cne 'STATIC_IDENTITY_VERIFIED' -or $verified.identityMode -cne 'Current') { throw 'Current verification receipt missing' }
    $fileName = "AgentGym-$versionName.apk"
    $destination = Join-Path $stage $fileName
    Copy-Item -LiteralPath $Apk -Destination $destination
    $copiedSha = (Get-FileHash -Algorithm SHA256 -LiteralPath $destination).Hash.ToLowerInvariant()
    $sourceSha = (Get-FileHash -Algorithm SHA256 -LiteralPath $Apk).Hash.ToLowerInvariant()
    if ($copiedSha -cne $verified.apkSha256 -or $sourceSha -cne $verified.apkSha256) { throw 'APK drift during copy; stage INVALID' }
    $metadata = $verified.expectedMetadata
    $metadata | Add-Member -NotePropertyName apk -NotePropertyValue ([ordered]@{file=$fileName;sizeBytes=(Get-Item -LiteralPath $destination).Length;sha256=$copiedSha})
    $metadata | Add-Member -NotePropertyName signing -NotePropertyValue ([ordered]@{certificateSha256=$signer})
    $metadataPath = Join-Path $stage "AgentGym-$versionName-metadata.json"
    [IO.File]::WriteAllText($metadataPath, (($metadata | ConvertTo-Json -Depth 8) + "`n"), [Text.UTF8Encoding]::new($false))
    [IO.File]::WriteAllText("$destination.sha256", "$copiedSha  $fileName`n", [Text.UTF8Encoding]::new($false))
    & $shell @arguments -Apk $destination -Metadata $metadataPath
    if ($LASTEXITCODE -ne 0) { throw 'Packaged three-file verification failed; stage INVALID' }
    # The successful output contains exactly the three frozen deliverables.
    Remove-Item -LiteralPath $verification
    $sealed = @{}
    foreach ($file in Get-ChildItem -LiteralPath $stage -File) { $sealed[$file.Name] = (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash }
    if ($sealed.Count -ne 3) { throw 'Unexpected packaging files; stage INVALID' }
    [IO.Directory]::Move($stage, $OutputDirectory)
    foreach ($name in $sealed.Keys) {
        if ((Get-FileHash -LiteralPath (Join-Path $OutputDirectory $name) -Algorithm SHA256).Hash -cne $sealed[$name]) { throw 'Post-publication-directory move byte drift' }
    }
    & $shell @arguments -Apk (Join-Path $OutputDirectory $fileName) -Metadata (Join-Path $OutputDirectory "AgentGym-$versionName-metadata.json")
    if ($LASTEXITCODE -ne 0) { throw 'Final three-file verification failed' }
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath $Apk).Hash.ToLowerInvariant() -cne $verified.apkSha256) { throw 'Source APK drift after packaging' }
    Write-Output "STATIC PASS: copied three production artifacts; source=$ExpectedSourceCommit; sha256=$copiedSha; signed-device/DB10 acceptance pending"
    exit 0
} catch {
    # Preserve failed stage files with an unmistakable name; never a valid final dist.
    if ($stage -and -not (Test-Path -LiteralPath $stage) -and (Test-Path -LiteralPath $OutputDirectory)) {
        [IO.Directory]::Move($OutputDirectory, $stage)
    }
    Write-Error -Message $_.Exception.Message -ErrorAction Continue
    exit 1
}
