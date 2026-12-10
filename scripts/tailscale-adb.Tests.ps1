. (Join-Path $PSScriptRoot 'tailscale-adb.ps1') -LibraryOnly

function New-TailscaleNode {
    param([string]$HostName, [string]$DnsName, [string]$OS, [bool]$Online, [string[]]$Addresses)
    [pscustomobject]@{
        HostName     = $HostName
        DNSName      = $DnsName
        OS           = $OS
        Online       = $Online
        TailscaleIPs = $Addresses
    }
}

function New-TailscaleStatus {
    param([object[]]$Peers)
    $peerMap = [pscustomobject]@{}
    for ($i = 0; $i -lt $Peers.Count; $i++) {
        $peerMap | Add-Member -NotePropertyName "node$i" -NotePropertyValue $Peers[$i]
    }
    [pscustomobject]@{
        Self = New-TailscaleNode -HostName 'ws' -DnsName 'ws.tail1234.ts.net' -OS 'windows' -Online $true -Addresses @('100.64.0.1')
        Peer = $peerMap
    }
}

$androidPeer = New-TailscaleNode -HostName 'infinix' -DnsName 'infinix.tail1234.ts.net' -OS 'android' -Online $true -Addresses @('100.64.0.9', 'fd7a::9')
$secondAndroidPeer = New-TailscaleNode -HostName 'pixel' -DnsName 'pixel.tail1234.ts.net' -OS 'android' -Online $false -Addresses @('100.64.0.10')
$windowsPeer = New-TailscaleNode -HostName 'laptop' -DnsName 'laptop.tail1234.ts.net' -OS 'windows' -Online $true -Addresses @('100.64.0.11')

Describe 'FotoLapor Tailscale peer discovery' {
    It 'lists only Android peers and prefers the IPv4 address' {
        $status = New-TailscaleStatus -Peers @($androidPeer, $secondAndroidPeer, $windowsPeer)
        $peers = @(Get-TailscaleAndroidPeers -Status $status)

        $peers.Count | Should Be 2
        ($peers | Where-Object { $_.HostName -eq 'infinix' }).IPv4 | Should Be '100.64.0.9'
        ($peers.HostName -contains 'laptop') | Should Be $false
    }

    It 'refuses to choose between multiple Android peers' {
        $status = New-TailscaleStatus -Peers @($androidPeer, $secondAndroidPeer)
        { Resolve-TailscaleAndroidPeer -Status $status } | Should Throw
    }

    It 'resolves a single Android peer without an explicit selector' {
        $status = New-TailscaleStatus -Peers @($androidPeer, $windowsPeer)
        (Resolve-TailscaleAndroidPeer -Status $status).IPv4 | Should Be '100.64.0.9'
    }

    It 'resolves the selector by hostname, IPv4, or MagicDNS name' {
        $status = New-TailscaleStatus -Peers @($androidPeer, $secondAndroidPeer)

        (Resolve-TailscaleAndroidPeer -Status $status -Peer 'infinix').IPv4 | Should Be '100.64.0.9'
        (Resolve-TailscaleAndroidPeer -Status $status -Peer '100.64.0.10').HostName | Should Be 'pixel'
        (Resolve-TailscaleAndroidPeer -Status $status -Peer 'infinix.tail1234.ts.net').IPv4 | Should Be '100.64.0.9'
    }

    It 'rejects a selector that is not an Android node' {
        $status = New-TailscaleStatus -Peers @($androidPeer, $windowsPeer)
        { Resolve-TailscaleAndroidPeer -Status $status -Peer 'laptop' } | Should Throw
    }

    It 'explains an empty tailnet instead of returning nothing' {
        $status = New-TailscaleStatus -Peers @($windowsPeer)
        { Resolve-TailscaleAndroidPeer -Status $status } | Should Throw
    }
}

Describe 'FotoLapor Tailscale transport acceptance' {
    It 'accepts a Tailscale 100.x endpoint for the pinned Infinix only' {
        $devices = @(
            '100.64.0.9:44137 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:7',
            '100.64.0.12:44137 device product:other model:Infinix_X680 device:other transport_id:8'
        )

        $candidates = @(Get-FotolaporWirelessCandidates -DeviceLines $devices)
        $candidates.Count | Should Be 1
        $candidates[0].Serial | Should Be '100.64.0.9:44137'
    }
}
