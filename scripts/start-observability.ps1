<#
.SYNOPSIS
Starts the two observability processes the advisor stack depends on.

.DESCRIPTION
Idempotent: a port that is already listening is left alone, so running this at logon
while a manual instance is up changes nothing. Both processes bind loopback only;
reachability to the tailnet is `tailscale serve`, not this script.

Invoked by the "FotoLapor observability" scheduled task at logon, and safe to run by
hand from the project root.

.PARAMETER Device
Android device serial the inspector targets. Defaults to ANDROID_MCP_DEVICE from
.omp\mcp.json, then emulator-5554.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\start-observability.ps1
#>
[CmdletBinding()]
param([string]$Device)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$logPath = Join-Path $projectRoot '.omp\services.log'
$node = (Get-Command node.exe -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $node) { throw 'node.exe was not found on PATH; the observability processes cannot start.' }

if ([string]::IsNullOrWhiteSpace($Device)) {
    $configPath = Join-Path $projectRoot '.omp\mcp.json'
    if (Test-Path -LiteralPath $configPath -PathType Leaf) {
        try {
            $config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
            $Device = [string]$config.mcpServers.'fotolapor-android'.env.ANDROID_MCP_DEVICE
        } catch {
            $Device = ''
        }
    }
    if ([string]::IsNullOrWhiteSpace($Device)) { $Device = 'emulator-5554' }
}

function Write-Log([string]$Message) {
    $line = '{0} {1}' -f ([DateTime]::UtcNow.ToString('o')), $Message
    Add-Content -LiteralPath $logPath -Value $line -Encoding utf8
}

function Test-Port([int]$Port) {
    return $null -ne (Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue | Select-Object -First 1)
}

function Start-NodeProcess([string]$Script, [int]$Port, [hashtable]$Environment) {
    if (Test-Port -Port $Port) {
        Write-Log "skip: port $Port already listening"
        return
    }
    foreach ($key in $Environment.Keys) { Set-Item -Path "env:$key" -Value $Environment[$key] }
    $arguments = @((Join-Path $projectRoot $Script), '--port', "$Port")
    Start-Process -FilePath $node -ArgumentList $arguments -WorkingDirectory $projectRoot -WindowStyle Hidden
    Write-Log "started: $Script on $Port (device: $($Environment['ANDROID_MCP_DEVICE']))"
    foreach ($key in $Environment.Keys) { Remove-Item -Path "env:$key" -ErrorAction SilentlyContinue }
}

if (-not (Test-Path -LiteralPath (Split-Path -Parent $logPath) -PathType Container)) {
    New-Item -ItemType Directory -Path (Split-Path -Parent $logPath) -Force | Out-Null
}

Start-NodeProcess -Script 'scripts/emulator-inspector/server.js' -Port 8787 -Environment @{ ANDROID_MCP_DEVICE = $Device }
Start-NodeProcess -Script 'scripts/defect-queue/server.js' -Port 8788 -Environment @{}

Start-Sleep -Seconds 2
$inspector = Test-Port -Port 8787
$queue = Test-Port -Port 8788
Write-Log "result: inspector8787=$inspector queue8788=$queue"
if (-not ($inspector -and $queue)) {
    throw "One or more observability processes did not bind (8787=$inspector, 8788=$queue). See $logPath"
}
Write-Output "OBSERVABILITY_PASS: inspector 8787, queue 8788 (device $Device)"
