[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5560',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v2-g02/room8-process-restart/$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testMethod = 'com.fotolapor.poc.report.ProjectRoomMigrationInstrumentedTest#registeredV8FixtureSurvivesHostOrchestratedProcessRestart'
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$prepareAttempted = $false
$passed = $false

if ($RunToken -notmatch '^[0-9a-f]{32}$') { throw 'RunToken must be 32 lowercase hexadecimal characters.' }
if (Test-Path $evidence) { throw "Evidence directory already exists; refusing to overwrite: $evidence" }
if (-not (Test-Path $AdbPath)) { throw "Android SDK adb.exe not found: $AdbPath" }
if (-not (Test-Path $wrapper)) { throw "Gradle wrapper not found: $wrapper" }
$null = New-Item -ItemType Directory -Path $evidence

function Save-Output([string]$Path, [object[]]$Output, [int]$ExitCode) {
    @("exitCode=$ExitCode") + ($Output | ForEach-Object { "$_" }) |
        Set-Content -Path $Path -Encoding utf8
}

function Invoke-RestartPhase([string]$Phase, [string]$LogPath) {
    $arguments = @(
        '-s', $Serial, 'shell', 'am', 'instrument', '-w', '-r',
        '-e', 'class', $testMethod,
        '-e', 'room8RestartPhase', $Phase,
        '-e', 'room8RestartToken', $RunToken,
        $runner
    )
    $output = & $AdbPath @arguments 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output $LogPath $output $exitCode
    $text = $output -join "`n"
    if ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)' -or
        $text -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|AbstractMethodError') {
        throw "Instrumentation phase '$Phase' failed (adb exit $exitCode). See $LogPath"
    }
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $devicesExit = $LASTEXITCODE
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    Save-Output (Join-Path $evidence 'selected-device.txt') $selected $devicesExit
    if ($devicesExit -ne 0 -or $selected.Count -ne 1) {
        throw "Selected serial is not uniquely authorized and online: $Serial"
    }

    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
    $avd = (& $AdbPath -s $Serial shell getprop ro.boot.qemu.avd_name).Trim()
    $emulator = (& $AdbPath -s $Serial shell getprop ro.kernel.qemu).Trim()
    @("serial=$Serial", "api=$api", "avd=$avd", "ro.kernel.qemu=$emulator") |
        Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $emulator -ne '1' -or $avd -ne 'FotoLapor_API36_Overnight') {
        throw 'This restart test is restricted to FotoLapor_API36_Overnight, API 36.'
    }

    $buildStdout = Join-Path $evidence 'build-stdout.txt'
    $buildStderr = Join-Path $evidence 'build-stderr.txt'
    $buildArguments = @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain")
    $buildProcess = Start-Process -FilePath $env:ComSpec -ArgumentList $buildArguments -PassThru -Wait -NoNewWindow `
        -RedirectStandardOutput $buildStdout -RedirectStandardError $buildStderr
    $buildExit = $buildProcess.ExitCode
    @("exitCode=$buildExit", '--- stdout ---') + (Get-Content $buildStdout) + @('--- stderr ---') +
        (Get-Content $buildStderr) | Set-Content -Path (Join-Path $evidence 'build.log') -Encoding utf8
    if ($buildExit -ne 0) { throw "Gradle build failed; see $evidence/build.log" }
    if (-not (Test-Path $appApk) -or -not (Test-Path $testApk)) { throw 'Expected APK output is missing.' }
    (Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant() |
        Set-Content (Join-Path $evidence 'app-apk-sha256.txt')
    (Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant() |
        Set-Content (Join-Path $evidence 'android-test-apk-sha256.txt')

    $installApp = & $AdbPath -s $Serial install -r $appApk 2>&1
    $installAppExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'install-app.txt') $installApp $installAppExit
    if ($installAppExit -ne 0 -or ($installApp -join "`n") -notmatch 'Success') {
        throw "Debug app install failed; see $evidence/install-app.txt"
    }
    $installTest = & $AdbPath -s $Serial install -r $testApk 2>&1
    $installTestExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'install-test.txt') $installTest $installTestExit
    if ($installTestExit -ne 0 -or ($installTest -join "`n") -notmatch 'Success') {
        throw "AndroidTest install failed; see $evidence/install-test.txt"
    }

    $clearOutput = & $AdbPath -s $Serial logcat -c 2>&1
    $clearExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat-clear.txt') $clearOutput $clearExit
    if ($clearExit -ne 0) { throw 'Could not clear emulator logcat before isolated fixture test.' }

    $prepareAttempted = $true
    Invoke-RestartPhase 'prepare' (Join-Path $evidence 'prepare-instrumentation.txt')

    $stopApp = & $AdbPath -s $Serial shell am force-stop $appPackage 2>&1
    $stopAppExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'force-stop-app.txt') $stopApp $stopAppExit
    if ($stopAppExit -ne 0) { throw 'Could not force-stop the isolated debug app package.' }
    $stopTest = & $AdbPath -s $Serial shell am force-stop $testPackage 2>&1
    $stopTestExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'force-stop-test-package.txt') $stopTest $stopTestExit
    if ($stopTestExit -ne 0) { throw 'Could not force-stop the isolated AndroidTest package.' }

    Start-Sleep -Seconds 1
    $appPid = (& $AdbPath -s $Serial shell pidof $appPackage 2>&1) -join ' '
    $testPid = (& $AdbPath -s $Serial shell pidof $testPackage 2>&1) -join ' '
    @("appPid=$appPid", "testPid=$testPid") |
        Set-Content (Join-Path $evidence 'process-stop-verification.txt') -Encoding utf8
    if (-not [string]::IsNullOrWhiteSpace($appPid) -or -not [string]::IsNullOrWhiteSpace($testPid)) {
        throw 'A FotoLapor or AndroidTest process remained after host force-stop.'
    }

    Invoke-RestartPhase 'verify' (Join-Path $evidence 'verify-instrumentation.txt')
    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture post-restart logcat.' }
    $logText = $logcat -join "`n"
    if ($logText -match 'FATAL EXCEPTION|Fatal signal|am_crash|Database corruption|disk is full|INSTRUMENTATION_FAILED') {
        throw "Crash/corruption pattern found in logcat; see $evidence/logcat.txt"
    }

    @(
        'result=VERIFIED PASS - registered Room-v8 fixture survived host process stop and reopen'
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "fixtureToken=$RunToken"
        'boundary=successful v7-to-v8 Room migration completed and closed before force-stop; same UUID fixture reopened in second instrumentation process'
        "appApkSha256=$((Get-Content (Join-Path $evidence 'app-apk-sha256.txt') -Raw).Trim())"
        "testApkSha256=$((Get-Content (Join-Path $evidence 'android-test-apk-sha256.txt') -Raw).Trim())"
        "evidence=$evidence"
        'scope=synthetic fixture database and files only; no default DB, real-app activity, user data, physical device, or rollout'
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    $passed = $true
} catch {
    $_ | Out-String | Set-Content (Join-Path $evidence 'failure.txt') -Encoding utf8
    throw
} finally {
    if ($prepareAttempted -and -not $passed) {
        try {
            Invoke-RestartPhase 'cleanup' (Join-Path $evidence 'failure-cleanup-instrumentation.txt')
        } catch {
            $_ | Out-String | Set-Content (Join-Path $evidence 'failure-cleanup-error.txt') -Encoding utf8
        }
    }
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
