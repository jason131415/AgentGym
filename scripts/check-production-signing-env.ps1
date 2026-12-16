[CmdletBinding()]
param([switch] $NoSecrets)

$names = @(
    'AGENTGYM_SIGNING_STORE_FILE',
    'AGENTGYM_SIGNING_STORE_PASSWORD',
    'AGENTGYM_SIGNING_KEY_ALIAS',
    'AGENTGYM_SIGNING_KEY_PASSWORD'
)
$present = @($names | Where-Object { $null -ne [Environment]::GetEnvironmentVariable($_) })
$missing = @($names | Where-Object { [string]::IsNullOrEmpty([Environment]::GetEnvironmentVariable($_)) })

if ($present.Count -eq 0) {
    Write-Output 'NOT_CONFIGURED'
    exit 0
}
if ($missing.Count -gt 0) {
    Write-Output 'INCOMPLETE'
    $missing | ForEach-Object { Write-Output $_ }
    exit 1
}
if (-not (Test-Path -LiteralPath ([Environment]::GetEnvironmentVariable('AGENTGYM_SIGNING_STORE_FILE')) -PathType Leaf)) {
    Write-Output 'INCOMPLETE'
    Write-Output 'AGENTGYM_SIGNING_STORE_FILE'
    exit 1
}
Write-Output 'COMPLETE'
exit 0
