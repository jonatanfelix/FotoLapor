<#
.SYNOPSIS
Resolves the pinned Infinix X6528B over Tailscale and connects the ADB transport.

.DESCRIPTION
Companion to scripts\deploy-physical.ps1 for the case where the handset is not on the
workstation's LAN, so ADB mDNS (_adb-tls-connect._tcp) cannot discover it.

Discovery is read-only: it reads `tailscale status --json` and `adb devices -l`.
`-Action Connect` performs exactly one `adb connect` to the handset's Tailscale IPv4
address and then verifies manufacturer/model/API through the official SDK adb.exe.
`-Action Pair` requires the pairing port and code shown on the handset.
`-Action Pin` rewrites ANDROID_MCP_DEVICE in .omp\mcp.json to the verified endpoint.

It never changes handset settings, never reboots or uninstalls, and never writes
outside this project directory.

.PARAMETER Action
Status | Connect | Pair | Pin | Disconnect. Default Connect.

.PARAMETER Peer
Tailscale hostname, MagicDNS name, or Tailscale IPv4 of the handset. Required only
when more than one Android node is visible on the tailnet.

.PARAMETER Port
ADB port on the handset. Defaults to the port of an existing transport for that peer,
otherwise 5555 (legacy `adb tcpip`). Android Wireless Debugging uses a random port
that the handset displays in Developer options.

.PARAMETER PairPort
Pairing port from the handset's "Pair device with pairing code" dialog.

.PARAMETER Code
Six-digit pairing code from that same dialog.

.PARAMETER Json
Emit one JSON object instead of human-readable lines.

.EXAMPLE
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Status

.EXAMPLE
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Connect -Peer infinix -Port 44137

.EXAMPLE
powershell.exe -NoProfile -File .\scripts\tailscale-adb.ps1 -Action Pair -PairPort 40211 -Code 123456
#>
[CmdletBinding()]
param(
    [ValidateSet('Status', 'Connect', 'Pair', 'Pin', 'Disconnect')]
    [string]$Action = 'Connect',

    [string]$Peer,

    [int]$Port,

    [int]$PairPort,

    [string]$Code,

    [switch]$Json,

    [switch]$LibraryOnly
)

$ErrorActionPreference = 'Stop'

# Dot-sourcing deploy-physical.ps1 with -LibraryOnly rebinds $LibraryOnly in this
# scope, so the decision must be captured first.
$script:TailscaleRunMain = -not $LibraryOnly

# Reuse the deployment runner's ADB path resolution and its exact wireless-Infinix
# acceptance rules instead of introducing a second convention.
. (Join-Path $PSScriptRoot 'deploy-physical.ps1') -LibraryOnly

$script:TailscaleExpectedModel = 'Infinix X6528B'
$script:TailscaleMinimumApi = 33

function Get-TailscaleExecutable {
    [CmdletBinding()]
    param()

    $candidates = @(
        (Join-Path $env:ProgramFiles 'Tailscale\tailscale.exe'),
        (Join-Path ${env:ProgramFiles(x86)} 'Tailscale\tailscale.exe')
    ) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }

    foreach ($candidate in $candidates) {
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }
    $command = Get-Command tailscale.exe -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($null -ne $command) { return $command.Source }
    throw 'The Tailscale CLI was not found; install Tailscale for Windows or put tailscale.exe on PATH.'
}

function Get-TailscaleStatus {
    [CmdletBinding()]
    param([Parameter(Mandatory = $true)][string]$TailscalePath)

    $output = & $TailscalePath status --json 2>&1
    $exitCode = $LASTEXITCODE
    $text = ($output | ForEach-Object { [string]$_ }) -join [Environment]::NewLine
    if ($exitCode -ne 0) {
        throw ("Tailscale is not reachable (tailscale status exited $exitCode). " +
            "Start the service first: Start-Service Tailscale (administrator). Output: $text").Trim()
    }
    try {
        return ($text | ConvertFrom-Json)
    } catch {
        throw 'Tailscale returned status output that is not valid JSON.'
    }
}

function Get-TailscaleAndroidPeers {
    [CmdletBinding()]
    param([Parameter(Mandatory = $true)]$Status)

    $peers = @()
    if ($null -eq $Status -or -not $Status.PSObject.Properties['Peer'] -or $null -eq $Status.Peer) {
        return $peers
    }
    foreach ($property in $Status.Peer.PSObject.Properties) {
        $node = $property.Value
        if ($null -eq $node -or [string]$node.OS -ne 'android') { continue }
        $ipv4 = @($node.TailscaleIPs | Where-Object { $_ -match '^(?:\d{1,3}\.){3}\d{1,3}$' }) | Select-Object -First 1
        if ([string]::IsNullOrWhiteSpace($ipv4)) { continue }
        $peers += [pscustomobject]@{
            HostName = [string]$node.HostName
            DnsName  = [string]$node.DNSName
            IPv4     = [string]$ipv4
            Online   = [bool]$node.Online
        }
    }
    return $peers
}

function Resolve-TailscaleAndroidPeer {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)]$Status,
        [string]$Peer
    )

    $peers = @(Get-TailscaleAndroidPeers -Status $Status)
    if ($peers.Count -eq 0) {
        throw 'No Android node is visible on this tailnet; install and sign in to Tailscale on the Infinix X6528B.'
    }
    if ([string]::IsNullOrWhiteSpace($Peer)) {
        if ($peers.Count -gt 1) {
            $listing = ($peers | ForEach-Object { "$($_.HostName) ($($_.IPv4))" }) -join ', '
            throw "Multiple Android nodes are visible on this tailnet ($listing); pass -Peer to choose exactly one."
        }
        return $peers[0]
    }

    $matches = @($peers | Where-Object {
            $_.IPv4 -eq $Peer -or
            $_.HostName -eq $Peer -or
            ($_.DnsName -eq $Peer) -or
            ($_.DnsName -like "$Peer.*") -or
            ($_.HostName -like "$Peer.*")
        })
    if ($matches.Count -ne 1) {
        throw "Peer '$Peer' did not match exactly one Android node on this tailnet."
    }
    return $matches[0]
}

function Get-AdbDeviceLines {
    [CmdletBinding()]
    param([Parameter(Mandatory = $true)][string]$AdbPath)

    $output = & $AdbPath devices -l 2>&1
    return @(($output | ForEach-Object { [string]$_ }) -join [Environment]::NewLine -split '\r?\n')
}

function Get-AuthorizedInfinixTransport {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$PeerIPv4
    )

    $lines = Get-AdbDeviceLines -AdbPath $AdbPath
    $candidates = @(Get-FotolaporWirelessCandidates -DeviceLines $lines |
            Where-Object { $_.Serial -like "${PeerIPv4}:*" })
    if ($candidates.Count -gt 1) {
        throw "Multiple authorized ADB transports point at $PeerIPv4; refusing an implicit choice."
    }
    if ($candidates.Count -eq 1) { return $candidates[0] }
    return $null
}

function Assert-InfinixIdentity {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$Serial
    )

    $manufacturer = (& $AdbPath -s $Serial shell getprop ro.product.manufacturer 2>&1 | Out-String).Trim()
    $model = (& $AdbPath -s $Serial shell getprop ro.product.model 2>&1 | Out-String).Trim()
    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk 2>&1 | Out-String).Trim()

    if ($manufacturer -notmatch '(?i)^INFINIX$' -or $model -notmatch '(?i)^Infinix\s+X6528B$') {
        throw "ADB transport $Serial is not the pinned handset: manufacturer='$manufacturer', model='$model'."
    }
    if ($api -notmatch '^\d+$' -or [int]$api -lt $script:TailscaleMinimumApi) {
        throw "ADB transport $Serial reports API '$api', below the required API $($script:TailscaleMinimumApi)."
    }
    return [pscustomobject]@{ Manufacturer = $manufacturer; Model = $model; Api = [int]$api }
}

function Set-PinnedAndroidDevice {
    [CmdletBinding()]
    param([Parameter(Mandatory = $true)][string]$Serial)

    $configPath = Join-Path $script:FotoLaporProjectRoot '.omp\mcp.json'
    if (-not (Test-Path -LiteralPath $configPath -PathType Leaf)) {
        throw 'Could not find .omp\mcp.json to pin the device serial.'
    }
    $content = [System.IO.File]::ReadAllText($configPath)
    $pattern = '("ANDROID_MCP_DEVICE"\s*:\s*")[^"]*(")'
    if (-not [regex]::IsMatch($content, $pattern)) {
        throw '.omp\mcp.json has no ANDROID_MCP_DEVICE entry to update.'
    }
    $updated = [regex]::Replace($content, $pattern, { param($match) $match.Groups[1].Value + $Serial + $match.Groups[2].Value })
    if ($updated -ne $content) {
        [System.IO.File]::WriteAllText($configPath, $updated, [System.Text.UTF8Encoding]::new($false))
    }
    return $configPath
}

function Write-TailscaleAdbResult {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][string]$Outcome,
        [string]$Serial,
        [string]$PeerIPv4,
        [string]$PeerHostName,
        [string]$Detail,
        [switch]$Pass
    )

    if ($Json) {
        [pscustomobject]@{
            outcome  = $Outcome
            pass     = [bool]$Pass
            serial   = $Serial
            peerIPv4 = $PeerIPv4
            peer     = $PeerHostName
            detail   = $Detail
        } | ConvertTo-Json -Compress
        return
    }

    if ($Serial) { Write-Output "serial: $Serial" }
    if ($PeerIPv4) { Write-Output "peer: $PeerHostName ($PeerIPv4)" }
    if ($Detail) { Write-Output $Detail }
    Write-Output ("TAILSCALE_ADB_{0}: {1}" -f $(if ($Pass) { 'PASS' } else { 'FAIL' }), $Outcome)
}

if ($script:TailscaleRunMain) {
    $tailscalePath = Get-TailscaleExecutable
    $status = Get-TailscaleStatus -TailscalePath $tailscalePath
    $adbPath = Get-FotolaporAdbPath

    if ([string]$status.BackendState -ne 'Running') {
        $authHint = if ([string]::IsNullOrWhiteSpace([string]$status.AuthURL)) { '' } else { " Authenticate at $($status.AuthURL)." }
        throw ("Tailscale backend state is '$($status.BackendState)'; this workstation is not logged in to a tailnet." +
            "$authHint Run 'tailscale up' from an elevated shell if no authentication URL is shown.")
    }

    if ($Action -eq 'Status') {
        $selfIpv4 = @($status.Self.TailscaleIPs | Where-Object { $_ -match '^(?:\d{1,3}\.){3}\d{1,3}$' }) | Select-Object -First 1
        $peers = @(Get-TailscaleAndroidPeers -Status $status)
        if ($Json) {
            [pscustomobject]@{
                outcome    = 'status'
                pass       = $true
                selfIPv4   = [string]$selfIpv4
                androidPeer = @($peers | ForEach-Object { [pscustomobject]@{ hostName = $_.HostName; ipv4 = $_.IPv4; online = $_.Online } })
                adbDevices = @(Get-AdbDeviceLines -AdbPath $adbPath | Where-Object { $_ -match '\sdevice\b|\sunauthorized\b' })
            } | ConvertTo-Json -Depth 4 -Compress
            return
        }
        Write-Output "workstation: $($status.Self.HostName) ($selfIpv4)"
        if ($peers.Count -eq 0) {
            Write-Output 'android peers: none visible on this tailnet'
        } else {
            foreach ($androidPeer in $peers) {
                $state = if ($androidPeer.Online) { 'online' } else { 'offline' }
                Write-Output "android peer: $($androidPeer.HostName) ($($androidPeer.IPv4)) $state"
            }
        }
        Write-Output 'adb devices:'
        Get-AdbDeviceLines -AdbPath $adbPath | Where-Object { $_ -match '\S' } | ForEach-Object { Write-Output "  $_" }
        Write-Output 'TAILSCALE_ADB_PASS: status'
        return
    }

    if ($Action -eq 'Pair') {
        if ($PairPort -le 0 -or [string]::IsNullOrWhiteSpace($Code)) {
            throw '-Action Pair requires -PairPort and -Code from the handset pairing dialog.'
        }
        $peer = Resolve-TailscaleAndroidPeer -Status $status -Peer $Peer
        $pairOutput = (& $adbPath pair "$($peer.IPv4):$PairPort" $Code 2>&1 | Out-String).Trim()
        if ($LASTEXITCODE -ne 0 -or $pairOutput -notmatch 'Successfully paired') {
            throw "ADB pairing with $($peer.IPv4):$PairPort failed: $pairOutput"
        }
        Write-TailscaleAdbResult -Outcome 'paired' -PeerIPv4 $peer.IPv4 -PeerHostName $peer.HostName -Detail $pairOutput -Pass
        return
    }

    $peer = Resolve-TailscaleAndroidPeer -Status $status -Peer $Peer
    $transport = Get-AuthorizedInfinixTransport -AdbPath $adbPath -PeerIPv4 $peer.IPv4

    if ($Action -eq 'Disconnect') {
        if ($null -eq $transport) {
            Write-TailscaleAdbResult -Outcome 'no authorized transport for the peer' -PeerIPv4 $peer.IPv4 -PeerHostName $peer.HostName -Detail 'nothing to disconnect'
            return
        }
        $disconnectOutput = (& $adbPath disconnect $transport.Serial 2>&1 | Out-String).Trim()
        Write-TailscaleAdbResult -Outcome 'disconnected' -Serial $transport.Serial -PeerIPv4 $peer.IPv4 -PeerHostName $peer.HostName -Detail $disconnectOutput -Pass
        return
    }

    if ($null -eq $transport) {
        $effectivePort = $Port
        if ($effectivePort -le 0) {
            $existing = @(Get-AdbDeviceLines -AdbPath $adbPath |
                    ForEach-Object { [regex]::Match($_, "^\s*$([regex]::Escape($peer.IPv4)):(?<port>\d+)\s") } |
                    Where-Object { $_.Success })
            $effectivePort = if ($existing.Count -ge 1) { [int]$existing[0].Groups['port'].Value } else { 5555 }
        }
        $endpoint = "$($peer.IPv4):$effectivePort"
        $connectOutput = (& $adbPath connect $endpoint 2>&1 | Out-String).Trim()
        if ($LASTEXITCODE -ne 0 -or $connectOutput -notmatch 'connected to') {
            throw ("ADB could not connect to $endpoint. On the handset enable Developer options -> Wireless debugging, " +
                "read the current port from that screen, and pass it with -Port. Output: $connectOutput")
        }
        $transport = Get-AuthorizedInfinixTransport -AdbPath $adbPath -PeerIPv4 $peer.IPv4
        if ($null -eq $transport) {
            throw "ADB connected to $endpoint but no authorized Infinix transport is listed; the handset may require on-device authorization."
        }
    }

    $identity = Assert-InfinixIdentity -AdbPath $adbPath -Serial $transport.Serial
    $detail = "verified $($identity.Manufacturer) $($identity.Model) API $($identity.Api)"

    if ($Action -eq 'Pin') {
        $configPath = Set-PinnedAndroidDevice -Serial $transport.Serial
        Write-TailscaleAdbResult -Outcome "pinned $transport.Serial in $configPath" -Serial $transport.Serial `
            -PeerIPv4 $peer.IPv4 -PeerHostName $peer.HostName -Detail $detail -Pass
        return
    }

    Write-TailscaleAdbResult -Outcome 'connected' -Serial $transport.Serial -PeerIPv4 $peer.IPv4 `
        -PeerHostName $peer.HostName -Detail $detail -Pass
}
