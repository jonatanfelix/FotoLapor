[CmdletBinding()]
param(
[string]$Serial = 'emulator-5560',
[ValidateSet('cancel', 'save', 'save-recreate')][string]$Action = 'cancel',
[ValidateRange(1, 30)][int]$PhotoCount = 1,
[int]$TimeoutSeconds = 300
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

if ($Serial -ne 'emulator-5560') {
    throw 'This runner is restricted to the owner-selected emulator-5560; physical devices and other emulators are not permitted.'
}
if ($TimeoutSeconds -lt 30 -or $TimeoutSeconds -gt 600) {
    throw 'TimeoutSeconds must be between 30 and 600.'
}

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$adb = (Get-Command adb.exe -ErrorAction Stop).Source
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$evidence = Join-Path $projectRoot ("test-results/story-1-10/api36/picker-{0}-{1}-photos-{2}" -f $Action, $PhotoCount, (Get-Date -Format 'yyyyMMdd-HHmmss'))
$screenshots = Join-Path $evidence 'screenshots'
$null = New-Item -ItemType Directory -Path $screenshots -Force

function Save-CommandOutput([string]$Path, [scriptblock]$Command) {
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $output = & $Command 2>&1
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousPreference
    }
    @($output | ForEach-Object { $_.ToString() }) | Set-Content -Path $Path -Encoding utf8
    if ($exitCode -ne 0) { throw "Command failed with exit code $exitCode. Evidence: $Path" }
    return $output
}

function Read-DeviceProperty([string]$Name) {
    $value = & $adb -s $Serial shell getprop $Name
    if ($LASTEXITCODE -ne 0) { throw "Could not read emulator property $Name." }
    return ($value -join '').Trim()
}

$logcatProcess = $null
$testProcess = $null
try {
    $deviceState = Save-CommandOutput (Join-Path $evidence 'adb-device-state.txt') { & $adb -s $Serial get-state }
    if (($deviceState -join "`n").Trim() -ne 'device') {
        throw "Selected API36 emulator is not authorized and online: $Serial"
    }

    $api = Read-DeviceProperty 'ro.build.version.sdk'
    $avdName = Read-DeviceProperty 'ro.boot.qemu.avd_name'
    $emulatorFlag = Read-DeviceProperty 'ro.kernel.qemu'
    $airplaneMode = ((& $adb -s $Serial shell settings get global airplane_mode_on) -join '').Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Could not verify emulator airplane mode.' }
    @("serial=$Serial", "avd=$avdName", "api=$api", "emulator=$emulatorFlag", "airplaneMode=$airplaneMode") |
        Set-Content -Path (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $avdName -ne 'FotoLapor_API36_Overnight' -or $emulatorFlag -ne '1') {
        throw 'This test is restricted to FotoLapor_API36_Overnight on API36.'
    }
    if ($airplaneMode -ne '1') {
        throw 'Offline precondition failed: airplane mode is not already enabled; this script will not change device connectivity.'
    }
    if (-not (Test-Path $wrapper)) { throw "Gradle wrapper not found: $wrapper" }

    $buildStdout = Join-Path $evidence 'build-stdout.txt'
    $buildStderr = Join-Path $evidence 'build-stderr.txt'
    $build = Start-Process -FilePath $env:ComSpec `
        -ArgumentList @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain") `
        -WorkingDirectory $projectRoot `
        -PassThru -Wait -NoNewWindow -RedirectStandardOutput $buildStdout -RedirectStandardError $buildStderr
    @("exitCode=$($build.ExitCode)", '--- stdout ---') + (Get-Content $buildStdout) + @('--- stderr ---') +
        (Get-Content $buildStderr) | Set-Content -Path (Join-Path $evidence 'build.log') -Encoding utf8
    if ($build.ExitCode -ne 0) { throw "Gradle build failed. Evidence: $evidence/build.log" }
    if (-not (Test-Path $appApk) -or -not (Test-Path $testApk)) { throw 'Expected debug or instrumentation APK is missing.' }
    (Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant() |
        Set-Content (Join-Path $evidence 'app-apk-sha256.txt') -Encoding utf8
    (Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant() |
        Set-Content (Join-Path $evidence 'android-test-apk-sha256.txt') -Encoding utf8

    Save-CommandOutput (Join-Path $evidence 'install-app.txt') { & $adb -s $Serial install -r $appApk } | Out-Null
    Save-CommandOutput (Join-Path $evidence 'install-test.txt') { & $adb -s $Serial install -r $testApk } | Out-Null
    Save-CommandOutput (Join-Path $evidence 'logcat-clear.txt') { & $adb -s $Serial logcat -c } | Out-Null

    $logcatPath = Join-Path $evidence 'logcat.txt'
    $logcatError = Join-Path $evidence 'logcat-stderr.txt'
    $logcatProcess = Start-Process -FilePath $adb `
        -ArgumentList @('-s', $Serial, 'logcat', '-v', 'threadtime') `
        -PassThru -NoNewWindow -RedirectStandardOutput $logcatPath -RedirectStandardError $logcatError

    $testStdout = Join-Path $evidence 'instrumentation.txt'
    $testStderr = Join-Path $evidence 'instrumentation-stderr.txt'
    $testArguments = @(
        '-s', $Serial, 'shell', 'am', 'instrument', '-w', '-r'
        '-e', 'class', 'com.fotolapor.poc.report.ProductPdfExportUiRecoveryInstrumentedTest#destinationPickerCancelOrSaveKeepsOnlyVerifiedState'
        '-e', 'hostPickerAction', $Action
        '-e', 'hostPhotoCount', [string]$PhotoCount
        'com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner'
    )
    $testProcess = Start-Process -FilePath $adb -ArgumentList $testArguments `
        -PassThru -NoNewWindow -RedirectStandardOutput $testStdout -RedirectStandardError $testStderr

    $pickerDeadline = (Get-Date).AddSeconds($TimeoutSeconds)
    $pickerStarted = $false
    $pickerDisplayed = $false
    while ((Get-Date) -lt $pickerDeadline) {
        if (Test-Path $logcatPath) {
            $currentLog = Get-Content $logcatPath -Raw -ErrorAction SilentlyContinue
            if ($currentLog -and
                $currentLog.Contains('act=android.intent.action.CREATE_DOCUMENT') -and
                $currentLog.Contains('cmp=com.google.android.documentsui/com.android.documentsui.picker.PickActivity')) {
                $pickerStarted = $true
            }
            if ($pickerStarted -and
                $currentLog.Contains('Displayed com.google.android.documentsui/com.android.documentsui.picker.PickActivity')) {
                $pickerDisplayed = $true
                break
            }
        }
        if ($testProcess.HasExited) { break }
        Start-Sleep -Milliseconds 250
    }
    if (-not $pickerStarted -or -not $pickerDisplayed) {
        if (-not $testProcess.HasExited) {
            Save-CommandOutput (Join-Path $evidence 'stop-timed-out-instrumentation.txt') {
                & $adb -s $Serial shell am force-stop com.fotolapor.poc.test
            } | Out-Null
            if (-not $testProcess.WaitForExit(10000)) { Stop-Process -Id $testProcess.Id -Force }
        }
        throw "DocumentsUI ACTION_CREATE_DOCUMENT did not become visible within $TimeoutSeconds seconds. Evidence: $evidence"
    }

    if ($Action -ne 'cancel') {
        $controlDeadline = (Get-Date).AddSeconds($TimeoutSeconds)
        $saveControlReady = $false
        while ((Get-Date) -lt $controlDeadline) {
            if (Test-Path $logcatPath) {
                $currentLog = Get-Content $logcatPath -Raw -ErrorAction SilentlyContinue
                if ($currentLog -and $currentLog.Contains('picker-save-control-ready')) {
                    $saveControlReady = $true
                    break
                }
            }
            if ($testProcess.HasExited) { break }
            Start-Sleep -Milliseconds 250
        }
        if (-not $saveControlReady) {
            throw "Instrumentation did not expose the DocumentsUI Save control. Evidence: $evidence"
        }
    }
    $remotePickerScreenshot = if ($Action -eq 'save-recreate') {
        '/sdcard/Android/data/com.fotolapor.poc/files/story-1-10/documentsui.png'
    } else {
        '/sdcard/Download/FotoLapor-story110-documentsui.png'
    }
    if ($Action -ne 'save-recreate') {
        Save-CommandOutput (Join-Path $evidence 'picker-screencap.txt') {
            & $adb -s $Serial shell screencap -p $remotePickerScreenshot
        } | Out-Null
    }
    Save-CommandOutput (Join-Path $evidence 'picker-screenshot-pull.txt') {
        & $adb -s $Serial pull $remotePickerScreenshot (Join-Path $screenshots 'documentsui.png')
    } | Out-Null
    if (-not (Test-Path (Join-Path $screenshots 'documentsui.png'))) { throw 'The actual DocumentsUI screenshot was not pulled.' }
    if ($Action -ne 'cancel') {
        $remotePickerHierarchy = '/sdcard/Android/data/com.fotolapor.poc/files/story-1-10/documentsui.xml'
        Save-CommandOutput (Join-Path $evidence 'picker-hierarchy-pull.txt') {
            & $adb -s $Serial pull $remotePickerHierarchy (Join-Path $screenshots 'documentsui.xml')
        } | Out-Null
        if (-not (Test-Path (Join-Path $screenshots 'documentsui.xml'))) {
            throw 'The instrumentation-generated DocumentsUI Save control was not pulled.'
        }
    }

    if ($Action -eq 'cancel') {
        Save-CommandOutput (Join-Path $evidence 'cancel-picker.txt') {
            & $adb -s $Serial shell input keyevent KEYCODE_BACK
        } | Out-Null
    } elseif ($Action -eq 'save') {
        [xml]$pickerUi = Get-Content -Path (Join-Path $screenshots 'documentsui.xml') -Raw
        $saveNode = $pickerUi.SelectNodes('//node') |
            Where-Object { $_.GetAttribute('text') -match '^(SAVE|Save)$' -and $_.GetAttribute('clickable') -eq 'true' } |
            Select-Object -First 1
        if ($null -eq $saveNode) { throw "DocumentsUI exposed no clickable Save control. See $evidence/screenshots/documentsui.xml" }
        $bounds = [regex]::Match($saveNode.GetAttribute('bounds'), '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$')
        if (-not $bounds.Success) { throw 'Could not read the actual Save control bounds from UIAutomator.' }
        $tapX = [int](([int]$bounds.Groups[1].Value + [int]$bounds.Groups[3].Value) / 2)
        $tapY = [int](([int]$bounds.Groups[2].Value + [int]$bounds.Groups[4].Value) / 2)
        Save-CommandOutput (Join-Path $evidence 'save-picker.txt') {
            & $adb -s $Serial shell input tap $tapX $tapY
        } | Out-Null

        $shareDeadline = (Get-Date).AddSeconds($TimeoutSeconds)
        $shareSheetDisplayed = $false
        while ((Get-Date) -lt $shareDeadline) {
            $activityState = & $adb -s $Serial shell dumpsys activity activities 2>&1
            $shareComponentFocused = $LASTEXITCODE -eq 0 -and
                (($activityState -join "`n") -match 'topResumedActivity=.*com\.android\.intentresolver/.*ChooserActivity')
            $currentLog = Get-Content $logcatPath -Raw -ErrorAction SilentlyContinue
            $chooserDrawn = $currentLog -and
                ($currentLog.Contains('Displayed com.android.intentresolver/.ChooserActivityLauncher') -or
                    $currentLog.Contains('Displayed com.android.intentresolver/.ChooserActivity'))
            if ($shareComponentFocused -and $chooserDrawn) {
                Start-Sleep -Milliseconds 500
                $shareSheetDisplayed = $true
                break
            }
            if ($testProcess.HasExited) { break }
            Start-Sleep -Milliseconds 250
        }
        if (-not $shareSheetDisplayed) {
            throw "The Android Sharesheet never became the top-resumed, displayed component; see $evidence/logcat.txt and instrumentation.txt"
        }
        $remoteShareScreenshot = '/sdcard/Download/FotoLapor-story110-sharesheet.png'
        Save-CommandOutput (Join-Path $evidence 'sharesheet-screencap.txt') {
            & $adb -s $Serial shell screencap -p $remoteShareScreenshot
        } | Out-Null
        Save-CommandOutput (Join-Path $evidence 'sharesheet-screenshot-pull.txt') {
            & $adb -s $Serial pull $remoteShareScreenshot (Join-Path $screenshots 'sharesheet.png')
        } | Out-Null
        Save-CommandOutput (Join-Path $evidence 'dismiss-sharesheet.txt') {
            & $adb -s $Serial shell input keyevent KEYCODE_BACK
        } | Out-Null
    }

    $processWaitMilliseconds = if ($Action -eq 'save-recreate') {
        ($TimeoutSeconds + 45) * 1000
    } else {
        45000
    }
    if (-not $testProcess.WaitForExit($processWaitMilliseconds)) {
        Save-CommandOutput (Join-Path $evidence 'stop-hung-instrumentation.txt') {
            & $adb -s $Serial shell am force-stop com.fotolapor.poc.test
        } | Out-Null
        if (-not $testProcess.WaitForExit(10000)) { Stop-Process -Id $testProcess.Id -Force }
        throw "Instrumentation did not finish after the controlled picker action within $processWaitMilliseconds ms."
    }
    $testProcess.Refresh()
    $testExit = $testProcess.ExitCode
    $testExitText = if ([string]::IsNullOrWhiteSpace([string]$testExit)) { 'UNAVAILABLE' } else { [string]$testExit }
    $testOutput = Get-Content $testStdout -Raw -ErrorAction SilentlyContinue
    $runnerPassed = $testOutput -match 'OK \(1 test\)' -and $testOutput -notmatch 'FAILURES!!!|INSTRUMENTATION_FAILED'
    $hostProcessFailed = $testExitText -ne 'UNAVAILABLE' -and [int]$testExitText -ne 0
    if ($hostProcessFailed -or -not $runnerPassed) {
        throw "Picker $Action instrumentation failed (ADB process exit $testExitText). Evidence: $testStdout"
    }

    $acceptance = ''
    if ($Action -eq 'cancel') {
        $remoteCancelledScreenshot = '/sdcard/Android/data/com.fotolapor.poc/files/story-1-10/picker-cancelled.png'
        Save-CommandOutput (Join-Path $evidence 'cancelled-screenshot-pull.txt') {
            & $adb -s $Serial pull $remoteCancelledScreenshot (Join-Path $screenshots 'picker-cancelled.png')
        } | Out-Null
        if (-not (Test-Path (Join-Path $screenshots 'picker-cancelled.png'))) { throw 'The post-cancel app screenshot was not retrieved.' }
        $acceptance = 'DocumentsUI launched; picker canceled; AWAITING_DESTINATION persisted; verified private PDF and snapshot remained unchanged; share stayed unavailable'
    } else {
        $remoteAppEvidence = '/sdcard/Android/data/com.fotolapor.poc/files/story-1-10'
        $localAppEvidence = Join-Path $evidence 'app-evidence'
        $null = New-Item -ItemType Directory -Path $localAppEvidence -Force
        Save-CommandOutput (Join-Path $evidence 'app-evidence-pull.txt') {
            & $adb -s $Serial pull "$remoteAppEvidence/picker-save-metadata.txt" $localAppEvidence
        } | Out-Null
        Save-CommandOutput (Join-Path $evidence 'private-pdf-pull.txt') {
            & $adb -s $Serial pull "$remoteAppEvidence/private-pdf-expected.pdf" $localAppEvidence
        } | Out-Null
        $metadata = Get-Content (Join-Path $localAppEvidence 'picker-save-metadata.txt')
        $expectedFileName = ($metadata | Where-Object { $_ -like 'expectedFileName=*' } | Select-Object -First 1) -replace '^expectedFileName=', ''
        $expectedHash = ($metadata | Where-Object { $_ -like 'privatePdfSha256=*' } | Select-Object -First 1) -replace '^privatePdfSha256=', ''
        $expectedBytesText = ($metadata | Where-Object { $_ -like 'privatePdfByteCount=*' } | Select-Object -First 1) -replace '^privatePdfByteCount=', ''
        if ($expectedFileName -notmatch '^FotoLapor-[A-Za-z0-9_-]+\.pdf$' -or $expectedHash -notmatch '^[0-9a-f]{64}$') {
            throw 'The saved test output metadata is malformed.'
        }
        $destinationSearch = Save-CommandOutput (Join-Path $evidence 'destination-search.txt') {
            & $adb -s $Serial shell find /storage/emulated/0 -type f -name $expectedFileName
        }
        $destinationRemotePath = ($destinationSearch | ForEach-Object { $_.ToString().Trim() } |
            Where-Object { $_ -match '^/storage/emulated/0/.+\.pdf$' } | Select-Object -First 1)
        if (-not $destinationRemotePath) { throw "DocumentsUI did not create $expectedFileName under shared storage." }
        Save-CommandOutput (Join-Path $evidence 'destination-pdf-pull.txt') {
            & $adb -s $Serial pull $destinationRemotePath (Join-Path $evidence 'destination.pdf')
        } | Out-Null
        $actualHash = (Get-FileHash (Join-Path $evidence 'destination.pdf') -Algorithm SHA256).Hash.ToLowerInvariant()
        $expectedFile = Join-Path $localAppEvidence 'private-pdf-expected.pdf'
        if ($actualHash -ne $expectedHash -or
            (Get-FileHash $expectedFile -Algorithm SHA256).Hash.ToLowerInvariant() -ne $expectedHash -or
            (Get-Item (Join-Path $evidence 'destination.pdf')).Length -ne [long]$expectedBytesText) {
            throw 'The exported SAF destination differs from the verified private PDF.'
        }
        Save-CommandOutput (Join-Path $evidence 'success-screenshot-pull.txt') {
            & $adb -s $Serial pull "$remoteAppEvidence/destination-succeeded.png" (Join-Path $screenshots 'destination-succeeded.png')
        } | Out-Null
        $acceptance = if ($Action -eq 'save-recreate') {
            "Activity recreated while DocumentsUI was open; restored destination copy succeeded; external PDF SHA-256 matches the verified private PDF"
        } else {
            "DocumentsUI saved $expectedFileName; external PDF SHA-256 matches the verified private PDF; grant release, success gating and Android Sharesheet were exercised offline"
        }
    }

    @(
        'result=VERIFIED PASS'
        'story=1.10'
        "action=$Action"
        "photoCount=$PhotoCount"
        "serial=$Serial"
        "api=$api"
        "avd=$avdName"
        "acceptance=$acceptance"
        "adbProcessExitCode=$testExitText"
        'instrumentationResult=OK (1 test)'
        "evidence=$evidence"
    ) | Set-Content -Path (Join-Path $evidence 'summary.txt') -Encoding utf8
    Write-Output (Get-Content (Join-Path $evidence 'summary.txt') -Raw)
}
finally {
    if ($logcatProcess -and -not $logcatProcess.HasExited) {
        Stop-Process -Id $logcatProcess.Id -Force
        $logcatProcess.WaitForExit()
    }
}
