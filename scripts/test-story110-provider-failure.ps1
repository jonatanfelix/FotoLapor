[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5554',
    [ValidateSet('provider-failure', 'immediate-copy')][string]$Scenario = 'provider-failure'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if ($Serial -notmatch '^emulator-\d+$') { throw 'This test runner only accepts an Android Emulator serial.' }

$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$adb = (Get-Command adb.exe -ErrorAction Stop).Source
    $evidence = Join-Path $root ("test-results/story-1-10/api36/{0}-{1}" -f $Scenario, (Get-Date -Format 'yyyyMMdd-HHmmss'))
$screenshots = Join-Path $evidence 'screenshots'
$null = New-Item -ItemType Directory -Path $screenshots -Force
$wrapper = Join-Path $root 'gradlew.bat'
$appApk = Join-Path $root 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $root 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$logcatProcess = $null

function Invoke-RecordedAdb([string]$Path, [string[]]$Arguments, [switch]$AllowTestFailure) {
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $result = & $adb -s $Serial @Arguments 2>&1
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousPreference
    }
    @($result | ForEach-Object { $_.ToString() }) | Set-Content -Path $Path -Encoding utf8
    if (-not $AllowTestFailure -and $exitCode -ne 0) { throw "ADB command failed ($exitCode): $Path" }
    return ,@($result | ForEach-Object { $_.ToString() })
}

try {
    $deviceState = Invoke-RecordedAdb (Join-Path $evidence 'adb-device-state.txt') @('get-state')
    if (($deviceState -join "`n").Trim() -ne 'device') { throw "Emulator is not online: $Serial" }
    $api = ((& $adb -s $Serial shell getprop ro.build.version.sdk) -join '').Trim()
    $avd = ((& $adb -s $Serial shell getprop ro.boot.qemu.avd_name) -join '').Trim()
    $emulator = ((& $adb -s $Serial shell getprop ro.kernel.qemu) -join '').Trim()
    $airplane = ((& $adb -s $Serial shell settings get global airplane_mode_on) -join '').Trim()
    @("serial=$Serial", "api=$api", "avd=$avd", "emulator=$emulator", "airplaneMode=$airplane") |
        Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $avd -ne 'FotoLapor_API36' -or $emulator -ne '1' -or $airplane -ne '1') {
        throw 'Expected API36 FotoLapor_API36 emulator with airplane mode already enabled; device settings were not changed.'
    }

    $buildOut = Join-Path $evidence 'build-stdout.txt'
    $buildErr = Join-Path $evidence 'build-stderr.txt'
    $build = Start-Process -FilePath $env:ComSpec `
        -ArgumentList @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain") `
        -PassThru -Wait -NoNewWindow -RedirectStandardOutput $buildOut -RedirectStandardError $buildErr
    @("exitCode=$($build.ExitCode)", '--- stdout ---') + (Get-Content $buildOut) + @('--- stderr ---') +
        (Get-Content $buildErr) | Set-Content (Join-Path $evidence 'build.log') -Encoding utf8
    if ($build.ExitCode -ne 0) { throw "Gradle build failed; see $evidence/build.log" }

    Invoke-RecordedAdb (Join-Path $evidence 'install-app.txt') @('install', '-r', $appApk) | Out-Null
    Invoke-RecordedAdb (Join-Path $evidence 'install-test.txt') @('install', '-r', $testApk) | Out-Null
    Invoke-RecordedAdb (Join-Path $evidence 'logcat-clear.txt') @('logcat', '-c') | Out-Null
    $logcatProcess = Start-Process -FilePath $adb -ArgumentList @('-s', $Serial, 'logcat', '-v', 'threadtime') `
        -PassThru -NoNewWindow -RedirectStandardOutput (Join-Path $evidence 'logcat.txt') `
        -RedirectStandardError (Join-Path $evidence 'logcat-stderr.txt')

    $testMethod = if ($Scenario -eq 'provider-failure') {
        'failedDestinationProviderKeepsVerifiedPdfAndHidesShare'
    } else {
        'missingPersistableGrantCopiesImmediatelyWithoutDeferredWork'
    }
    $testOutput = Invoke-RecordedAdb (Join-Path $evidence 'instrumentation.txt') @(
        'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
        "com.fotolapor.poc.report.ProductPdfExportUiRecoveryInstrumentedTest#$testMethod",
        'com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner'
    ) -AllowTestFailure
    $testText = $testOutput -join "`n"
    if ($logcatProcess -and -not $logcatProcess.HasExited) {
        Stop-Process -Id $logcatProcess.Id -Force
        $logcatProcess.WaitForExit()
        $logcatProcess = $null
    }
    $runnerPassed = $testText -match 'OK \(1 test\)' -and $testText -notmatch 'FAILURES!!!|INSTRUMENTATION_FAILED'
    if (-not $runnerPassed) { throw "$Scenario instrumentation did not pass; see $evidence/instrumentation.txt" }

    $remoteEvidence = '/sdcard/Android/data/com.fotolapor.poc/files/story-1-10'
    if ($Scenario -eq 'provider-failure') {
        Invoke-RecordedAdb (Join-Path $evidence 'screenshot-pull.txt') @(
            'pull', "$remoteEvidence/provider-failure-no-share.png", (Join-Path $screenshots 'provider-failure-no-share.png')
        ) | Out-Null
        Invoke-RecordedAdb (Join-Path $evidence 'result-pull.txt') @(
            'pull', "$remoteEvidence/provider-failure-results.md", (Join-Path $evidence 'provider-failure-results.md')
        ) | Out-Null
        $acceptance = 'missing content provider caused DESTINATION_PERMISSION_REQUIRED; private PDF preserved; retry action enabled; share unavailable'
    } else {
        Invoke-RecordedAdb (Join-Path $evidence 'result-pull.txt') @(
            'pull', "$remoteEvidence/immediate-copy-results.md", (Join-Path $evidence 'immediate-copy-results.md')
        ) | Out-Null
        Invoke-RecordedAdb (Join-Path $evidence 'pdf-pull.txt') @(
            'pull', "$remoteEvidence/immediate-provider-copy.pdf", (Join-Path $evidence 'immediate-provider-copy.pdf')
        ) | Out-Null
        $acceptance = 'provider returned write without persistable grant; IMMEDIATE copy succeeded; no deferred work or persisted permission remained; PDF hash matched'
    }
    @(
        'result=VERIFIED PASS'
        'story=1.10'
        "scenario=$Scenario"
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "acceptance=$acceptance"
        'instrumentationResult=OK (1 test)'
        "evidence=$evidence"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    Get-Content (Join-Path $evidence 'summary.txt')
}
finally {
    if ($logcatProcess -and -not $logcatProcess.HasExited) {
        Stop-Process -Id $logcatProcess.Id -Force
        $logcatProcess.WaitForExit()
    }
}
