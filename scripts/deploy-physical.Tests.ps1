. (Join-Path $PSScriptRoot 'deploy-physical.ps1') -LibraryOnly

Describe 'FotoLapor physical deployment target selection' {
    It 'selects the wireless Infinix and excludes USB, emulator, and unauthorized devices' {
        $devices = @(
            'USB-SERIAL-1 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:1',
            'adb-TEST-SERIAL-abc._adb-tls-connect._tcp device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:2',
            'emulator-5554 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:3',
            'adb-OTHER._adb-tls-connect._tcp unauthorized product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:4'
        )

        $candidates = @(Get-FotolaporWirelessCandidates -DeviceLines $devices)
        $candidates.Count | Should Be 1
        $candidates[0].Serial | Should Be 'adb-TEST-SERIAL-abc._adb-tls-connect._tcp'
        $selected = Resolve-FotolaporWirelessDevice -DeviceLines $devices -Serial 'adb-TEST-SERIAL-abc._adb-tls-connect._tcp'
        $selected.Kind | Should Be 'physical-wireless'
    }

    It 'accepts a connected direct IP-port transport only for the expected Infinix model' {
        $devices = @(
            '192.168.18.96:44137 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:7',
            '192.168.18.97:5555 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:8'
        )

        $candidates = @(Get-FotolaporWirelessCandidates -DeviceLines $devices)
        $candidates.Count | Should Be 1
        $candidates[0].Serial | Should Be '192.168.18.96:44137'
    }

    It 'refuses ambiguous wireless Infinix devices instead of choosing the first' {
        $devices = @(
            'adb-TEST-A-abc._adb-tls-connect._tcp device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:2',
            '192.168.18.97:44137 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:9'
        )

        { Resolve-FotolaporWirelessDevice -DeviceLines $devices } | Should Throw
    }

    It 'refuses an explicitly requested USB serial' {
        $devices = @(
            'USB-SERIAL-1 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:1'
        )

        { Resolve-FotolaporWirelessDevice -DeviceLines $devices -Serial 'USB-SERIAL-1' } | Should Throw
    }
}

Describe 'FotoLapor target fallback' {
    It 'uses the connected emulator only when no wireless Infinix is present' {
        $devices = @(
            'emulator-5554 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:3'
        )

        $target = Resolve-FotolaporTarget -DeviceLines $devices
        $target.Kind | Should Be 'emulator-fallback'
        $target.Serial | Should Be 'emulator-5554'
    }

    It 'does not fall back when an explicit serial is invalid or wired' {
        $devices = @(
            'USB-SERIAL-1 device product:X6528B-OP model:Infinix_X6528B device:Infinix-X6528B transport_id:1',
            'emulator-5554 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:3'
        )

        { Resolve-FotolaporTarget -DeviceLines $devices -Serial 'USB-SERIAL-1' } | Should Throw
    }

    It 'refuses an implicit emulator fallback when multiple emulators are online' {
        $devices = @(
            'emulator-5554 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:3',
            'emulator-5556 device product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64 device:emu64xa transport_id:4'
        )

        { Resolve-FotolaporTarget -DeviceLines $devices } | Should Throw
    }
}

Describe 'FotoLapor mDNS endpoint resolution' {
    It 'maps only the configured TLS service to its current endpoint' {
        $services = @(
            'adb-TEST-SERIAL-abc    _adb-tls-connect._tcp    192.168.18.96:44137',
            'adb-OTHER-SERIAL-xyz   _adb-tls-connect._tcp    192.168.18.97:41545'
        )

        $endpoint = Resolve-FotolaporMdnsEndpoint -ServiceLines $services -PinnedSerial 'adb-TEST-SERIAL-abc._adb-tls-connect._tcp'
        $endpoint | Should Be '192.168.18.96:44137'
    }

    It 'rejects duplicate advertisements for the same pinned service' {
        $services = @(
            'adb-TEST-SERIAL-abc    _adb-tls-connect._tcp    192.168.18.96:44137',
            'adb-TEST-SERIAL-abc    _adb-tls-connect._tcp    192.168.18.96:44138'
        )

        { Resolve-FotolaporMdnsEndpoint -ServiceLines $services -PinnedSerial 'adb-TEST-SERIAL-abc._adb-tls-connect._tcp' } | Should Throw
    }
}
