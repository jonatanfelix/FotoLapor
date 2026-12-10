[CmdletBinding()]
param(
    [string]$Serial,
    [string]$EvidenceRoot,
    [switch]$LibraryOnly
)

$script:FotoLaporProjectRoot = Split-Path -Parent $PSScriptRoot
$script:FotoLaporPackage = 'com.fotolapor.poc'
$script:FotoLaporTestPackage = 'com.fotolapor.poc.test'

function Get-FotolaporWirelessCandidates {
    [CmdletBinding()]
    param([AllowEmptyCollection()][string[]]$DeviceLines = @())

    foreach ($line in $DeviceLines) {
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $match = [regex]::Match($line, '^\s*(?<serial>\S+)\s+device\b(?<attributes>.*)$')
        if (-not $match.Success) { continue }

        $deviceSerial = $match.Groups['serial'].Value
        $attributes = $match.Groups['attributes'].Value
        $wirelessTransport = ($deviceSerial -match '^(?:\d{1,3}\.){3}\d{1,3}:\d+$') -or
            ($deviceSerial -match '_adb-tls-connect\._tcp$')
        $expectedModel = $attributes -match '(?i)(?:^|\s)model:Infinix_X6528B(?:\s|$)'

        if ($wirelessTransport -and $expectedModel) {
            [pscustomobject]@{
                Serial = $deviceSerial
                Attributes = $attributes.Trim()
                Kind = 'wireless'
            }
        }
    }
}

function Resolve-FotolaporWirelessDevice {
    [CmdletBinding()]
    param(
        [AllowEmptyCollection()][string[]]$DeviceLines = @(),
        [string]$Serial
    )

    $candidates = @(Get-FotolaporWirelessCandidates -DeviceLines $DeviceLines)
    if (-not [string]::IsNullOrWhiteSpace($Serial)) {
        $selected = @($candidates | Where-Object { $_.Serial -ceq $Serial })
        if ($selected.Count -ne 1) {
            throw 'The requested serial is not an authorized wireless Infinix X6528B device.'
        }
        return [pscustomobject]@{ Kind = 'physical-wireless'; Serial = $selected[0].Serial; Attributes = $selected[0].Attributes }
    }

    if ($candidates.Count -eq 0) {
        throw 'No authorized wireless Infinix X6528B device is connected.'
    }
    if ($candidates.Count -gt 1) {
        throw 'Multiple wireless Infinix X6528B devices are connected; specify the exact serial.'
    }
    return [pscustomobject]@{ Kind = 'physical-wireless'; Serial = $candidates[0].Serial; Attributes = $candidates[0].Attributes }
}

function Resolve-FotolaporTarget {
    [CmdletBinding()]
    param(
        [AllowEmptyCollection()][string[]]$DeviceLines = @(),
        [string]$Serial
    )

    if (-not [string]::IsNullOrWhiteSpace($Serial)) {
        $physical = Resolve-FotolaporWirelessDevice -DeviceLines $DeviceLines -Serial $Serial
        return [pscustomobject]@{ Kind = 'physical-wireless'; Serial = $physical.Serial; Attributes = $physical.Attributes }
    }

    $wireless = @(Get-FotolaporWirelessCandidates -DeviceLines $DeviceLines)
    if ($wireless.Count -gt 1) {
        throw 'Multiple wireless Infinix X6528B devices are connected; refusing an implicit choice.'
    }
    if ($wireless.Count -eq 1) {
        return [pscustomobject]@{ Kind = 'physical-wireless'; Serial = $wireless[0].Serial; Attributes = $wireless[0].Attributes }
    }

    $emulators = @()
    foreach ($line in $DeviceLines) {
        if ([string]::IsNullOrWhiteSpace($line)) { continue }
        $match = [regex]::Match($line, '^\s*(?<serial>emulator-\d+)\s+device\b(?<attributes>.*)$')
        if ($match.Success) {
            $emulators += [pscustomobject]@{
                Serial = $match.Groups['serial'].Value
                Attributes = $match.Groups['attributes'].Value.Trim()
            }
        }
    }
    if ($emulators.Count -gt 1) {
        throw 'Multiple emulators are connected; refusing an implicit fallback.'
    }
    if ($emulators.Count -eq 1) {
        return [pscustomobject]@{ Kind = 'emulator-fallback'; Serial = $emulators[0].Serial; Attributes = $emulators[0].Attributes }
    }

    throw 'No authorized physical target or single connected emulator is available.'
}

function Resolve-FotolaporMdnsEndpoint {
    [CmdletBinding()]
    param(
        [AllowEmptyCollection()][string[]]$ServiceLines = @(),
        [Parameter(Mandatory = $true)][string]$PinnedSerial
    )

    $suffix = '._adb-tls-connect._tcp'
    if (-not $PinnedSerial.EndsWith($suffix, [StringComparison]::Ordinal)) {
        throw 'The pinned ADB serial is not a Wireless Debugging TLS service serial.'
    }
    $serviceName = $PinnedSerial.Substring(0, $PinnedSerial.Length - $suffix.Length)
    $pattern = '^\s*' + [regex]::Escape($serviceName) +
        '\s+_adb-tls-connect\._tcp\s+(?<endpoint>(?:\d{1,3}\.){3}\d{1,3}:\d+)\s*$'
    $matches = @($ServiceLines | ForEach-Object {
        [regex]::Match($_, $pattern, [System.Text.RegularExpressions.RegexOptions]::CultureInvariant)
    } | Where-Object { $_.Success })

    if ($matches.Count -gt 1) {
        throw 'Multiple mDNS endpoints matched the pinned Wireless Debugging service.'
    }
    if ($matches.Count -eq 1) { return $matches[0].Groups['endpoint'].Value }
    return $null
}

function Get-FotolaporConfiguredWirelessSerial {
    $configPath = Join-Path $script:FotoLaporProjectRoot '.omp\mcp.json'
    if (-not (Test-Path -LiteralPath $configPath -PathType Leaf)) { return $null }

    try {
        $config = Get-Content -LiteralPath $configPath -Raw | ConvertFrom-Json
        $server = $config.mcpServers.'fotolapor-android'
        if ($null -eq $server -or $null -eq $server.env) { return $null }
        return [string]$server.env.ANDROID_MCP_DEVICE
    } catch {
        throw 'Could not safely read the pinned Android MCP device from .omp/mcp.json.'
    }
}

function Get-FotolaporAdbPath {
    $sdkRoots = @()
    if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_SDK_ROOT)) { $sdkRoots += $env:ANDROID_SDK_ROOT }
    if (-not [string]::IsNullOrWhiteSpace($env:ANDROID_HOME)) { $sdkRoots += $env:ANDROID_HOME }
    $sdkRoots += 'C:\Android\Sdk'

    foreach ($root in ($sdkRoots | Select-Object -Unique)) {
        $candidate = Join-Path $root 'platform-tools\adb.exe'
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { return $candidate }
    }

    $pathCommands = @(Get-Command adb.exe -All -ErrorAction SilentlyContinue | Where-Object { $_.CommandType -eq 'Application' })
    if ($pathCommands.Count -eq 1) { return $pathCommands[0].Source }
    if ($pathCommands.Count -gt 1) {
        throw 'Multiple PATH adb.exe copies exist and no Android SDK ADB was found; refusing an ambiguous ADB server.'
    }
    throw 'Official Android SDK platform-tools adb.exe was not found.'
}

function ConvertTo-FotolaporWindowsArgument {
    param([AllowEmptyString()][string]$Value)

    if ($Value.Length -eq 0) { return '""' }
    $escaped = [regex]::Replace($Value, '(\\*)"', '$1$1\"')
    $escaped = [regex]::Replace($escaped, '(\\+)$', '$1$1')
    return '"' + $escaped + '"'
}


function Protect-FotolaporAdbListing {
    param([string]$Text)

    $safeLines = foreach ($line in ($Text -split '\r?\n')) {
        $deviceMatch = [regex]::Match($line, '^(?<indent>\s*)(?<serial>\S+)(?<state>\s+(?:device|offline|unauthorized|no permissions)\b.*)$')
        if ($deviceMatch.Success) {
            $replacement = if ($deviceMatch.Groups['serial'].Value -match '^emulator-\d+$') { '<EMULATOR_SERIAL>' } else { '<DEVICE_SERIAL>' }
            $line = $deviceMatch.Groups['indent'].Value + $replacement + $deviceMatch.Groups['state'].Value
        }
        if ($line -match '_adb-tls-connect\._tcp') {
            $line = [regex]::Replace($line, '^\s*adb-\S+', '<WIRELESS_SERVICE>')
            $line = [regex]::Replace($line, '(?:\d{1,3}\.){3}\d{1,3}:\d+', '<DEVICE_ENDPOINT>')
        }
        $line
    }
    return ($safeLines -join [Environment]::NewLine)
}

function Protect-FotolaporNetworkEndpoint {
    param([string]$Text)
    return [regex]::Replace($Text, '(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}:\d+(?!\d)', '<DEVICE_ENDPOINT>') 
}
function Write-FotolaporLog {
    param(
        [string]$Path,
        [string]$Command,
        [int]$ExitCode,
        [string]$Output,
        [string]$RedactSerial,
        [switch]$TimedOut
    )

    $safeCommand = $Command
    $safeOutput = [string]$Output
    if (-not [string]::IsNullOrWhiteSpace($RedactSerial)) {
        $safeCommand = $safeCommand.Replace($RedactSerial, '<DEVICE_SERIAL>')
        $safeOutput = $safeOutput.Replace($RedactSerial, '<DEVICE_SERIAL>')
    }
    if ($safeCommand -match '(?i)adb\.exe.*\bdevices\b') {
        $safeOutput = Protect-FotolaporAdbListing -Text $safeOutput
    }
    if ($safeCommand -match '(?i)adb\.exe.*\bmdns\s+services\b') {
        $safeOutput = Protect-FotolaporAdbListing -Text $safeOutput
    }
    $safeCommand = Protect-FotolaporNetworkEndpoint -Text $safeCommand
    $safeOutput = Protect-FotolaporNetworkEndpoint -Text $safeOutput
    $status = if ($TimedOut) { 'TIMEOUT' } else { [string]$ExitCode }
    $content = @(
        "utc: $([DateTime]::UtcNow.ToString('o'))",
        "command: $safeCommand",
        "exit_code: $status",
        '--- output ---',
        $safeOutput
    ) -join [Environment]::NewLine
    [System.IO.File]::WriteAllText($Path, $content, [System.Text.UTF8Encoding]::new($false))
}

function Invoke-FotolaporProcess {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory = $true)][string]$FilePath,
        [Parameter(Mandatory = $true)][string[]]$Arguments,
        [Parameter(Mandatory = $true)][string]$WorkingDirectory,
        [Parameter(Mandatory = $true)][string]$LogPath,
        [int]$TimeoutSeconds = 120,
        [string]$RedactSerial,
        [switch]$AllowFailure
    )

    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = $FilePath
    $psi.Arguments = [string]::Join(' ', @($Arguments | ForEach-Object { ConvertTo-FotolaporWindowsArgument -Value ([string]$_) }))
    $psi.WorkingDirectory = $WorkingDirectory
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true

    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $psi
    $command = '"' + $FilePath + '" ' + ($Arguments -join ' ')
    $timedOut = $false
    $exitCode = -1
    $output = ''

    try {
        if (-not $process.Start()) { throw "Could not start $FilePath." }
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()
        if (-not $process.WaitForExit($TimeoutSeconds * 1000)) {
            $timedOut = $true
            try { $process.Kill() } catch { }
            $process.WaitForExit()
        }
        $stdout = $stdoutTask.Result
        $stderr = $stderrTask.Result
        $exitCode = if ($timedOut) { 124 } else { $process.ExitCode }
        $output = $stdout
        if (-not [string]::IsNullOrWhiteSpace($stderr)) {
            $output += [Environment]::NewLine + '--- stderr ---' + [Environment]::NewLine + $stderr
        }
    } catch {
        $output = $_.Exception.Message
    } finally {
        Write-FotolaporLog -Path $LogPath -Command $command -ExitCode $exitCode -Output $output -RedactSerial $RedactSerial -TimedOut:$timedOut
        $process.Dispose()
    }

    if ($timedOut) { throw "Command timed out after $TimeoutSeconds seconds: $command" }
    if ($exitCode -ne 0 -and -not $AllowFailure) { throw "Command failed with exit code ${exitCode}: $command" }
    return [pscustomobject]@{ ExitCode = $exitCode; Text = $output; LogPath = $LogPath }
}

function Invoke-FotolaporAdb {
    param(
        [string]$AdbPath,
        [string]$Serial,
        [string[]]$Arguments,
        [string]$LogPath,
        [string]$EvidenceDirectory,
        [int]$TimeoutSeconds = 120,
        [switch]$AllowFailure
    )

    $adbArguments = @()
    if (-not [string]::IsNullOrWhiteSpace($Serial)) { $adbArguments += @('-s', $Serial) }
    $adbArguments += $Arguments
    return Invoke-FotolaporProcess -FilePath $AdbPath -Arguments $adbArguments -WorkingDirectory $EvidenceDirectory `
        -LogPath $LogPath -TimeoutSeconds $TimeoutSeconds -RedactSerial $Serial -AllowFailure:$AllowFailure
}

function Get-FotolaporRemoteEvidenceNames {
    param([string]$AdbPath, [string]$Serial, [string]$EvidenceDirectory, [string]$LogName = 'device-evidence-list.log')

    $remoteRoot = '/sdcard/Android/data/com.fotolapor.poc/files'
    $result = Invoke-FotolaporAdb -AdbPath $AdbPath -Serial $Serial -Arguments @('shell', 'ls', '-1', $remoteRoot) `
        -LogPath (Join-Path $EvidenceDirectory $LogName) -EvidenceDirectory $EvidenceDirectory `
        -TimeoutSeconds 30 -AllowFailure
    if ($result.ExitCode -ne 0 -and $result.Text -notmatch '(?i)No such file or directory|cannot access') {
        throw 'Could not list the app-scoped Gate 2 evidence directory.'
    }
    return @($result.Text -split '\r?\n' | ForEach-Object { $_.Trim() } | Where-Object { $_ -match '^gate2-evidence-' })
}

function Invoke-FotolaporDeployment {
    [CmdletBinding()]
    param(
        [string]$RequestedSerial,
        [string]$EvidenceRoot
    )

    $projectRoot = $script:FotoLaporProjectRoot
    if ([string]::IsNullOrWhiteSpace($EvidenceRoot)) {
        $EvidenceRoot = Join-Path $projectRoot 'test-results\physical-device'
    }
    if (-not (Test-Path -LiteralPath $EvidenceRoot -PathType Container)) {
        New-Item -ItemType Directory -Path $EvidenceRoot | Out-Null
    }

    $runId = [DateTime]::UtcNow.ToString('yyyyMMdd-HHmmssZ')
    $runDirectory = Join-Path $EvidenceRoot "hybrid-$runId"
    $suffix = 1
    while (Test-Path -LiteralPath $runDirectory) {
        $runDirectory = Join-Path $EvidenceRoot "hybrid-$runId-$suffix"
        $suffix++
    }
    New-Item -ItemType Directory -Path $runDirectory | Out-Null
    $script:FotoLaporRunDirectory = $runDirectory
    $target = $null
    $pinnedSerial = $RequestedSerial
    $serialWasExplicit = -not [string]::IsNullOrWhiteSpace($RequestedSerial)

    try {
        $adbPath = Get-FotolaporAdbPath
        $adbVersion = Invoke-FotolaporProcess -FilePath $adbPath -Arguments @('version') -WorkingDirectory $projectRoot `
            -LogPath (Join-Path $runDirectory 'adb-version.log') -TimeoutSeconds 30
        $devicesResult = Invoke-FotolaporProcess -FilePath $adbPath -Arguments @('devices', '-l') -WorkingDirectory $projectRoot `
            -LogPath (Join-Path $runDirectory 'adb-devices.log') -TimeoutSeconds 30
        $deviceLines = @($devicesResult.Text -split '\r?\n')

        if ([string]::IsNullOrWhiteSpace($pinnedSerial)) {
            $pinnedSerial = Get-FotolaporConfiguredWirelessSerial
        }

        if (-not [string]::IsNullOrWhiteSpace($pinnedSerial)) {
            $pinnedTarget = @(Get-FotolaporWirelessCandidates -DeviceLines $deviceLines | Where-Object { $_.Serial -ceq $pinnedSerial })
            if ($pinnedTarget.Count -eq 1) {
                $target = Resolve-FotolaporWirelessDevice -DeviceLines $deviceLines -Serial $pinnedSerial
            } elseif (-not $serialWasExplicit -and $pinnedSerial -match '_adb-tls-connect\._tcp$') {
                $mdnsResult = Invoke-FotolaporProcess -FilePath $adbPath -Arguments @('mdns', 'services') -WorkingDirectory $projectRoot `
                    -LogPath (Join-Path $runDirectory 'adb-mdns-services.log') -TimeoutSeconds 30 -AllowFailure
                $serviceLines = @($mdnsResult.Text -split '\r?\n')
                $endpoint = Resolve-FotolaporMdnsEndpoint -ServiceLines $serviceLines -PinnedSerial $pinnedSerial
                if (-not [string]::IsNullOrWhiteSpace($endpoint)) {
                    $connectResult = Invoke-FotolaporProcess -FilePath $adbPath -Arguments @('connect', $endpoint) -WorkingDirectory $projectRoot `
                        -LogPath (Join-Path $runDirectory 'adb-reconnect.log') -TimeoutSeconds 30 -AllowFailure
                    if ($connectResult.ExitCode -ne 0) { throw 'ADB could not reconnect to the exact pinned Wireless Debugging mDNS endpoint.' }
                    $devicesResult = Invoke-FotolaporProcess -FilePath $adbPath -Arguments @('devices', '-l') -WorkingDirectory $projectRoot `
                        -LogPath (Join-Path $runDirectory 'adb-devices-after-reconnect.log') -TimeoutSeconds 30
                    $deviceLines = @($devicesResult.Text -split '\r?\n')
                    $target = Resolve-FotolaporWirelessDevice -DeviceLines $deviceLines -Serial $endpoint
                }
            }

            if ($null -eq $target) {
                if ($serialWasExplicit) {
                    throw 'The explicitly selected Infinix wireless serial is not connected. No USB retry or pairing was attempted.'
                }
                $emulatorLines = @($deviceLines | Where-Object { $_ -match '^\s*emulator-\d+\s+device\b' })
                $target = Resolve-FotolaporTarget -DeviceLines $emulatorLines
            }
        } else {
            $target = Resolve-FotolaporTarget -DeviceLines $deviceLines
        }

        $serial = $target.Serial
        $manufacturer = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'ro.product.manufacturer') `
            -LogPath (Join-Path $runDirectory 'device-manufacturer.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $model = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'ro.product.model') `
            -LogPath (Join-Path $runDirectory 'device-model.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $release = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'ro.build.version.release') `
            -LogPath (Join-Path $runDirectory 'device-release.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $api = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'ro.build.version.sdk') `
            -LogPath (Join-Path $runDirectory 'device-api.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $abi = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'ro.product.cpu.abi') `
            -LogPath (Join-Path $runDirectory 'device-abi.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $resolution = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'wm', 'size') `
            -LogPath (Join-Path $runDirectory 'device-resolution.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        $bootCompleted = (Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'getprop', 'sys.boot_completed') `
            -LogPath (Join-Path $runDirectory 'device-boot-completed.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 30).Text.Trim()
        if ($bootCompleted -ne '1') { throw "Target Android has not completed boot; observed sys.boot_completed='$bootCompleted'." }

        if ($target.Kind -eq 'physical-wireless') {
            if ($manufacturer -notmatch '(?i)^INFINIX$' -or $model -notmatch '(?i)^Infinix\s+X6528B$' -or [int]$api -lt 33) {
                throw "Pinned physical device identity mismatch: manufacturer='$manufacturer', model='$model', API='$api'."
            }
        } else {
            if ($serial -notmatch '^emulator-\d+$' -or [int]$api -ne 36) {
                throw "Emulator fallback must be one API36 AVD; observed serial='$serial', API='$api'."
            }
        }

        $deviceKind = $target.Kind
        $deviceInfo = @(
            '# FotoLapor deployment target',
            '',
            "- Target kind: $deviceKind",
            '- Serial: redacted in evidence; explicit serial selection is enforced by the runner.',
            "- Manufacturer: $manufacturer",
            "- Model: $model",
            "- Android release: $release",
            "- API: $api",
            "- ABI: $abi",
            "- Resolution: $resolution",
            "- Boot completed: $bootCompleted",
            "- ADB path: $adbPath",
            '',
            'No pairing, USB install, data clearing, uninstall, or network-setting changes were performed.'
        ) -join [Environment]::NewLine
        [System.IO.File]::WriteAllText((Join-Path $runDirectory 'device-info.md'), $deviceInfo, [System.Text.UTF8Encoding]::new($false))

        $gradleWrapper = Join-Path $projectRoot 'gradlew.bat'
        if (-not (Test-Path -LiteralPath $gradleWrapper -PathType Leaf)) { throw 'Gradle wrapper is missing.' }
        $buildLog = Join-Path $runDirectory 'build-log.txt'
        $buildOutput = @(& $gradleWrapper ':app:assembleDebug' ':app:assembleDebugAndroidTest' '--no-daemon' 2>&1)
        $buildExitCode = $LASTEXITCODE
        $buildText = ($buildOutput | ForEach-Object { [string]$_ }) -join [Environment]::NewLine
        Write-FotolaporLog -Path $buildLog -Command 'gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon' `
            -ExitCode $buildExitCode -Output $buildText -RedactSerial $serial
        if ($buildExitCode -ne 0) { throw "Gradle build failed with exit code $buildExitCode." }

        $appApk = Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk'
        $testApk = Join-Path $projectRoot 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
        if (-not (Test-Path -LiteralPath $appApk -PathType Leaf)) { throw 'Debug app APK was not produced.' }
        if (-not (Test-Path -LiteralPath $testApk -PathType Leaf)) { throw 'Debug AndroidTest APK was not produced.' }
        $appHash = (Get-FileHash -LiteralPath $appApk -Algorithm SHA256).Hash.ToLowerInvariant()
        $testHash = (Get-FileHash -LiteralPath $testApk -Algorithm SHA256).Hash.ToLowerInvariant()
        $apkManifest = @{
            appApk = [pscustomobject]@{ path = $appApk; sha256 = $appHash; bytes = (Get-Item -LiteralPath $appApk).Length }
            androidTestApk = [pscustomobject]@{ path = $testApk; sha256 = $testHash; bytes = (Get-Item -LiteralPath $testApk).Length }
            package = $script:FotoLaporPackage
            testPackage = $script:FotoLaporTestPackage
            variant = 'debug'
        } | ConvertTo-Json -Depth 4
        [System.IO.File]::WriteAllText((Join-Path $runDirectory 'apk-manifest.json'), $apkManifest, [System.Text.UTF8Encoding]::new($false))

        $remoteApp = "/data/local/tmp/fotolapor-$runId-app.apk"
        $remoteTest = "/data/local/tmp/fotolapor-$runId-androidTest.apk"
        foreach ($item in @(
            [pscustomobject]@{ Local = $appApk; Remote = $remoteApp; Hash = $appHash; Log = 'push-app.log' },
            [pscustomobject]@{ Local = $testApk; Remote = $remoteTest; Hash = $testHash; Log = 'push-test.log' }
        )) {
            Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('push', $item.Local, $item.Remote) `
                -LogPath (Join-Path $runDirectory $item.Log) -EvidenceDirectory $runDirectory -TimeoutSeconds 180 | Out-Null
            $remoteHashResult = Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'sha256sum', $item.Remote) `
                -LogPath (Join-Path $runDirectory ($item.Log -replace '\.log$', '-sha256.log')) -EvidenceDirectory $runDirectory -TimeoutSeconds 30
            if ($remoteHashResult.Text -notmatch ('(?i)^\s*' + [regex]::Escape($item.Hash))) {
                throw "Remote APK hash did not match the freshly built local APK: $($item.Log)."
            }
        }

        $appInstall = Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'pm', 'install', '-r', $remoteApp) `
            -LogPath (Join-Path $runDirectory 'install-app.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 180
        if ($appInstall.Text -notmatch '(?m)^Success\s*$') { throw 'Package Manager did not report Success for the app update.' }
        $testInstall = Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('shell', 'pm', 'install', '-r', $remoteTest) `
            -LogPath (Join-Path $runDirectory 'install-test.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 180
        if ($testInstall.Text -notmatch '(?m)^Success\s*$') { throw 'Package Manager did not report Success for the instrumentation test update.' }

        $beforeEvidence = @(Get-FotolaporRemoteEvidenceNames -AdbPath $adbPath -Serial $serial -EvidenceDirectory $runDirectory -LogName 'device-evidence-list-before.log')
        $instrumentationClass = 'com.fotolapor.poc.Gate2InstrumentedTest#importsTwentyPhotosWithoutRequiringAirplaneMode'
        $instrumentation = Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @(
            'shell', 'am', 'instrument', '-w', '-e', 'class', $instrumentationClass,
            'com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner'
        ) -LogPath (Join-Path $runDirectory 'instrumentation.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 360
        if ($instrumentation.Text -notmatch '(?m)OK \(1 test\)' -or $instrumentation.Text -match '(?i)FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed') {
            throw 'The focused physical DOCX to 20-photo to PDF instrumentation case did not report exactly one passing test.'
        }

        $afterEvidence = @(Get-FotolaporRemoteEvidenceNames -AdbPath $adbPath -Serial $serial -EvidenceDirectory $runDirectory -LogName 'device-evidence-list-after.log')
        $newEvidence = @($afterEvidence | Where-Object { $beforeEvidence -notcontains $_ })
        if ($newEvidence.Count -ne 1) { throw "Expected exactly one new app-scoped Gate 2 evidence directory; found $($newEvidence.Count)." }
        $remoteEvidence = "/sdcard/Android/data/com.fotolapor.poc/files/$($newEvidence[0])"
        $localEvidence = Join-Path $runDirectory 'gate2'
        New-Item -ItemType Directory -Path $localEvidence | Out-Null
        Invoke-FotolaporAdb -AdbPath $adbPath -Serial $serial -Arguments @('pull', $remoteEvidence, $localEvidence) `
            -LogPath (Join-Path $runDirectory 'evidence-pull.log') -EvidenceDirectory $runDirectory -TimeoutSeconds 180 | Out-Null
        $pulledDirectory = Join-Path $localEvidence $newEvidence[0]
        $requiredFiles = @('input.docx', 'gate2-output.pdf', 'benchmark.json', 'status.json')
        foreach ($name in $requiredFiles) {
            if (-not (Test-Path -LiteralPath (Join-Path $pulledDirectory $name) -PathType Leaf)) {
                throw "Physical Gate 2 evidence is incomplete; missing $name."
            }
        }
        $statusJson = Get-Content -LiteralPath (Join-Path $pulledDirectory 'status.json') -Raw | ConvertFrom-Json
        $benchmarkJson = Get-Content -LiteralPath (Join-Path $pulledDirectory 'benchmark.json') -Raw | ConvertFrom-Json
        if ($statusJson.instrumentation -ne 'PASS' -or [int]$benchmarkJson.photoCount -ne 20 -or $benchmarkJson.pdfRendererVerified -ne $true) {
            throw 'Pulled device evidence did not confirm instrumentation PASS, 20 photos, and PDF renderer verification.'
        }

        $pdfPath = Join-Path $pulledDirectory 'gate2-output.pdf'
        $pdfHash = (Get-FileHash -LiteralPath $pdfPath -Algorithm SHA256).Hash.ToLowerInvariant()
        $summary = @(
            '# FotoLapor hybrid physical run',
            '',
            "- Run ID: $runId",
            "- Target: $deviceKind ($manufacturer $model, Android $release/API $api)",
            '- Device serial: redacted in evidence.',
            "- Gradle: PASS (exit $buildExitCode).",
            "- App APK SHA-256: $appHash",
            "- AndroidTest APK SHA-256: $testHash",
            '- Install: PASS via `pm install -r`; app data was preserved.',
            '- Instrumentation: PASS (`importsTwentyPhotosWithoutRequiringAirplaneMode`, 1 test).',
            "- PDF: $([int]$benchmarkJson.pdfPageCount) pages, $([int]$benchmarkJson.pdfBytes) bytes, SHA-256 $pdfHash.",
            '- PDFRenderer: verified by the on-device test; footer glyphs and footer ink are asserted on every page.',
            "- Photo count/order: $([int]$benchmarkJson.photoCount) photos; per-photo source hashes are stored in benchmark.json.",
            "- Evidence directory: $pulledDirectory",
            '- UI screenshot, hierarchy, app launch, and logcat are collected separately by Android MCP through OMP.',
            '- Network settings were not changed. The target app has no INTERNET permission; this test does not toggle Wi-Fi/mobile data.',
            '- No app data was cleared and no package was uninstalled.'
        ) -join [Environment]::NewLine
        [System.IO.File]::WriteAllText((Join-Path $runDirectory 'run-summary.md'), $summary, [System.Text.UTF8Encoding]::new($false))
        [pscustomobject]@{ EvidenceDirectory = $runDirectory; PdfPath = $pdfPath; TargetKind = $deviceKind; Serial = $serial }
    } catch {
        $safeError = $_.Exception.Message
        if (-not [string]::IsNullOrWhiteSpace($pinnedSerial)) { $safeError = $safeError.Replace($pinnedSerial, '<DEVICE_SERIAL>') }
        $safeError = Protect-FotolaporNetworkEndpoint -Text $safeError
        $failure = @(
            '# FotoLapor hybrid run - FAILED',
            '',
            "- Run ID: $runId",
            "- Target kind: $(if ($null -eq $target) { 'UNRESOLVED' } else { $target.Kind })",
            '- Serial: redacted in evidence.',
            "- Failure: $safeError",
            '- Inspect the preceding per-command logs. The runner does not retry USB, clear data, uninstall packages, or pair devices.'
        ) -join [Environment]::NewLine
        [System.IO.File]::WriteAllText((Join-Path $runDirectory 'run-summary.md'), $failure, [System.Text.UTF8Encoding]::new($false))
        throw
    }
}

if (-not $LibraryOnly) {
    try {
        $result = Invoke-FotolaporDeployment -RequestedSerial $Serial -EvidenceRoot $EvidenceRoot
        Write-Output "DEPLOYMENT_PASS: $($result.EvidenceDirectory)"
        Write-Output "PDF: $($result.PdfPath)"
        exit 0
    } catch {
        $safeConsoleError = $_.Exception.Message
        $serialToRedact = $Serial
        if ([string]::IsNullOrWhiteSpace($serialToRedact)) {
            try { $serialToRedact = Get-FotolaporConfiguredWirelessSerial } catch { }
        }
        if (-not [string]::IsNullOrWhiteSpace($serialToRedact)) {
            $safeConsoleError = $safeConsoleError.Replace($serialToRedact, '<DEVICE_SERIAL>')
        }
        $safeConsoleError = Protect-FotolaporNetworkEndpoint -Text $safeConsoleError
        Write-Error $safeConsoleError
        if ($script:FotoLaporRunDirectory) { Write-Error "Evidence: $script:FotoLaporRunDirectory" }
        exit 1
    }
}
