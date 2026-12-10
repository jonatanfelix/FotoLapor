<#
.SYNOPSIS
Blocks inbound SSH (tcp/22) from the Tailscale CGNAT range on this workstation.

.DESCRIPTION
Local belt behind the tailnet ACL: even with the default allow-all policy, a tailnet
node cannot reach sshd. LAN access (192.168.18.0/24, used by the MiniPC) is untouched
because 192.168.x.x is outside 100.64.0.0/10.

Windows Firewall evaluates block rules before allow rules, so this rule cannot be
punched through by a more specific allow rule inside the same range. To permit one
trusted tailnet address later, narrow -RemoteRange instead of adding an allow rule.

Requires an elevated shell. Exports the current firewall policy first, and refuses to
apply when that export fails.

.PARAMETER RemoteRange
Remote address range to block. Default 100.64.0.0/10 (all of Tailscale).

.PARAMETER BackupDirectory
Where the policy export is written. Default <project>\.omp.

.PARAMETER Rollback
Removes the rule instead of creating it. No backup is taken.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\block-tailscale-ssh.ps1

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\block-tailscale-ssh.ps1 -Rollback
#>
[CmdletBinding()]
param(
    [string]$RemoteRange = '100.64.0.0/10',
    [string]$BackupDirectory,
    [switch]$Rollback
)

$ErrorActionPreference = 'Stop'
$ruleName = 'FotoLapor: block Tailscale inbound SSH (tcp 22)'
$projectRoot = Split-Path -Parent $PSScriptRoot

function Assert-Elevated {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object Security.Principal.WindowsPrincipal($identity)
    if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
        throw 'This script must run elevated: it changes Windows Firewall policy.'
    }
}

Assert-Elevated

if ($Rollback) {
    $existing = @(Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue)
    if ($existing.Count -eq 0) {
        Write-Output "ROLLBACK_NOOP: '$ruleName' is not present"
        exit 0
    }
    $existing | Remove-NetFirewallRule
    $still = @(Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue)
    if ($still.Count -ne 0) { throw "Rule '$ruleName' survived removal." }
    Write-Output "ROLLBACK_OK: removed '$ruleName'"
    exit 0
}

if ([string]::IsNullOrWhiteSpace($BackupDirectory)) {
    $BackupDirectory = Join-Path $projectRoot '.omp'
}
if (-not (Test-Path -LiteralPath $BackupDirectory -PathType Container)) {
    New-Item -ItemType Directory -Path $BackupDirectory -Force | Out-Null
}
$stamp = [DateTime]::UtcNow.ToString('yyyyMMdd-HHmmssZ')
$backupPath = Join-Path $BackupDirectory "firewall-policy-$stamp.wfw"

& netsh advfirewall export $backupPath | Out-Null
if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $backupPath -PathType Leaf)) {
    throw "Firewall policy export failed; refusing to change rules. netsh exit $LASTEXITCODE"
}
$backupSize = (Get-Item -LiteralPath $backupPath).Length
if ($backupSize -lt 1024) {
    throw "Firewall policy export looks empty ($backupSize bytes); refusing to change rules."
}
Write-Output "BACKUP: $backupPath ($backupSize bytes)"

@(Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue) | Remove-NetFirewallRule -ErrorAction SilentlyContinue

New-NetFirewallRule -DisplayName $ruleName `
    -Description 'FotoLapor: tailnet nodes must not reach sshd. Remove with -Rollback.' `
    -Direction Inbound -Action Block -Protocol TCP -LocalPort 22 `
    -RemoteAddress $RemoteRange -Profile Any -Enabled True | Out-Null

$rule = Get-NetFirewallRule -DisplayName $ruleName
$addresses = @(($rule | Get-NetFirewallAddressFilter).RemoteAddress)
$ports = ($rule | Get-NetFirewallPortFilter).LocalPort

function ConvertTo-NetmaskForm {
    param([string]$Cidr)
    $parts = $Cidr -split '/'
    if ($parts.Count -ne 2) { return $Cidr }
    $prefix = 0
    if (-not [int]::TryParse($parts[1], [ref]$prefix) -or $prefix -lt 0 -or $prefix -gt 32) { return $Cidr }

    [uint64]$mask = 0
    for ($bit = 0; $bit -lt 32; $bit++) {
        if ($bit -lt $prefix) { $mask = $mask -bor ([uint64]1 -shl (31 - $bit)) }
    }
    $octets = @(
        [int](($mask -shr 24) -band 0xFF),
        [int](($mask -shr 16) -band 0xFF),
        [int](($mask -shr 8) -band 0xFF),
        [int]($mask -band 0xFF)
    )
    return "$($parts[0])/" + ($octets -join '.')
}

$expectedMaskForm = ConvertTo-NetmaskForm -Cidr $RemoteRange
$observed = $addresses -join ','

if ($rule.Action -ne 'Block' -or $rule.Enabled -ne 'True') {
    throw "Rule '$ruleName' is not an enabled block rule."
}
if ($observed -notmatch [regex]::Escape($RemoteRange) -and $observed -notmatch [regex]::Escape($expectedMaskForm)) {
    throw "Rule '$ruleName' has unexpected remote addresses: $observed (expected $RemoteRange or $expectedMaskForm)"
}
if ([string]$ports -notmatch '22') {
    throw "Rule '$ruleName' has unexpected local port: $ports"
}

Write-Output "RULE: $ruleName"
Write-Output "PROFILE: $($rule.Profile) | ACTION: $($rule.Action) | DIRECTION: $($rule.Direction)"
Write-Output "PORT: $ports | REMOTE: $addresses | ENABLED: $($rule.Enabled)"
Write-Output "BACKUP_FOR_ROLLBACK: $backupPath"
Write-Output 'APPLIED: inbound tcp/22 from Tailscale range is now blocked; LAN access is unaffected.'
