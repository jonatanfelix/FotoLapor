<#
.SYNOPSIS
End-to-end health check for the advisor stack.

.DESCRIPTION
Read-only. Verifies, in order: Scheduled Task registration, the two loopback ports,
the Tailscale backend, the serve mappings, the inspector through the tailnet hostname,
queue authentication, the emulator device, and the SSH block rule. Prints one line per
check and exits non-zero when any check fails.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-advisor-stack.ps1
#>
[CmdletBinding()]
param(
    [string]$HostName = 'fotolapor-ws.taile1e97b.ts.net',
    [int]$InspectorPort = 8787,
    [int]$QueuePort = 8788
)

$ErrorActionPreference = 'Continue'
$projectRoot = Split-Path -Parent $PSScriptRoot
$tailscale = Join-Path $env:ProgramFiles 'Tailscale\tailscale.exe'
$failures = 0

function Report([string]$Name, [bool]$Ok, [string]$Detail) {
    $label = if ($Ok) { 'PASS' } else { 'FAIL'; $script:failures++ }
    Write-Output ("[{0}] {1}{2}" -f $label, $Name, $(if ($Detail) { " - $Detail" } else { '' }))
}

function Get-Token([string]$Name) {
    $path = Join-Path $projectRoot ".omp\$Name"
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { return '' }
    return (Get-Content -LiteralPath $path -Raw).Trim()
}

$task = Get-ScheduledTask -TaskName 'FotoLapor observability' -ErrorAction SilentlyContinue
Report 'scheduled task registered' ($null -ne $task) $(if ($task) { "$($task.State), run level $($task.Principal.RunLevel)" } else { 'missing' })

foreach ($pair in @(@{ Name = 'inspector port'; Port = $InspectorPort }, @{ Name = 'queue port'; Port = $QueuePort })) {
    $listening = $null -ne (Get-NetTCPConnection -State Listen -LocalPort $pair.Port -ErrorAction SilentlyContinue | Select-Object -First 1)
    Report $pair.Name $listening "127.0.0.1:$($pair.Port)"
}

$status = $null
if (Test-Path -LiteralPath $tailscale) {
    try {
        $raw = & $tailscale status --json 2>&1
        if ($LASTEXITCODE -eq 0) { $status = ($raw | Out-String) | ConvertFrom-Json }
    } catch { $status = $null }
}
Report 'tailscale backend running' ($null -ne $status -and [string]$status.BackendState -eq 'Running') $(if ($status) { [string]$status.BackendState } else { 'unreachable' })

$serveText = ''
if (Test-Path -LiteralPath $tailscale) {
    $serveText = (& $tailscale serve status 2>&1 | Out-String)
}
Report 'serve mapping 443' ($serveText -match ":443|$([regex]::Escape($HostName)) \(tailnet only\)" -and $serveText -match [string]$InspectorPort) 'inspector'
Report 'serve mapping 8443' ($serveText -match '8443' -and $serveText -match [string]$QueuePort) 'defect queue'

try {
    $health = (Invoke-WebRequest "https://$HostName/health" -TimeoutSec 20 -UseBasicParsing).Content | ConvertFrom-Json
    Report 'inspector reachable over tailnet' ([bool]$health.ok) "deviceReachable=$($health.deviceReachable)"
} catch {
    Report 'inspector reachable over tailnet' $false $_.Exception.Message
}

$queueToken = Get-Token 'queue-token'
if ($queueToken -eq '') {
    Report 'queue token present' $false '.omp/queue-token missing'
} else {
    Report 'queue token present' $true 'ok'
    try {
        $headers = @{ authorization = "Bearer $queueToken" }
        $tickets = (Invoke-WebRequest "https://${HostName}:8443/tickets" -Headers $headers -TimeoutSec 20 -UseBasicParsing).Content | ConvertFrom-Json
        Report 'queue accepts authenticated read' $true "$($tickets.count) ticket(s) stored"
    } catch {
        Report 'queue accepts authenticated read' $false $_.Exception.Message
    }
    try {
        Invoke-WebRequest "https://${HostName}:8443/tickets" -TimeoutSec 20 -UseBasicParsing | Out-Null
        Report 'queue rejects anonymous read' $false 'returned 200 without a token'
    } catch {
        Report 'queue rejects anonymous read' ([int]$_.Exception.Response.StatusCode -eq 401) "status $([int]$_.Exception.Response.StatusCode)"
    }
}

$pin = ''
$configPath = Join-Path $projectRoot '.omp\mcp.json'
if (Test-Path -LiteralPath $configPath -PathType Leaf) {
    try { $pin = [string](Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json).mcpServers.'fotolapor-android'.env.ANDROID_MCP_DEVICE } catch { $pin = '' }
}
$adb = Join-Path 'C:\Android\Sdk\platform-tools' 'adb.exe'
if (Test-Path -LiteralPath $adb) {
    $devices = (& $adb devices 2>&1 | Out-String)
    $deviceOnline = $pin -ne '' -and $devices -match ("(?m)^" + [regex]::Escape($pin) + "\s+device\b")
    Report 'pinned device online' $deviceOnline "pin=$pin"
} else {
    Report 'pinned device online' $false 'adb.exe not found'
}

$rule = Get-NetFirewallRule -DisplayName 'FotoLapor: block Tailscale inbound SSH (tcp 22)' -ErrorAction SilentlyContinue
Report 'ssh block rule active' ($null -ne $rule -and $rule.Action -eq 'Block' -and $rule.Enabled -eq 'True') 'tailnet tcp/22'

Write-Output ''
if ($failures -gt 0) {
    Write-Output "ADVISOR_STACK_FAIL: $failures check(s) failed"
    exit 1
}
Write-Output 'ADVISOR_STACK_PASS'
