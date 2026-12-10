[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5560',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v2-g02/process-restart/$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.ProjectMigrationDesignInstrumentedTest#rollbackFixtureSurvivesHostOrchestratedProcessRestart'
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

function Invoke-Instrumentation([string]$Phase, [string]$LogPath) {
    $arguments = @(
        '-s', $Serial, 'shell', 'am', 'instrument', '-w', '-r',
        '-e', 'class', $testClass,
        '-e', 'migrationRestartPhase', $Phase,
        '-e', 'migrationRestartToken', $RunToken,
        $runner
    )
    $output = & $AdbPath @arguments 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output $LogPath $output $exitCode
    $text = $output -join "`n"
    if ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)') {
        throw "Instrumentation phase '$Phase' failed (adb exit $exitCode). See $LogPath"
    }
}

try {
    $adbVersion = & $AdbPath version 2>&1
    Save-Output (Join-Path $evidence 'adb-version.txt') $adbVersion $LASTEXITCODE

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
    $deviceInfo = @(
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "ro.kernel.qemu=$emulator"
        "screen=$((& $AdbPath -s $Serial shell wm size) -join ' ')"
    )
    $deviceInfo | Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $emulator -ne '1' -or $avd -ne 'FotoLapor_API36_Overnight') {
        throw 'This process-stop test is restricted to FotoLapor_API36_Overnight, API 36.'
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
    if ($clearExit -ne 0) { throw 'Could not clear emulator logcat before the isolated test.' }

    $prepareAttempted = $true
    Invoke-Instrumentation 'prepare' (Join-Path $evidence 'prepare-instrumentation.txt')

    $stopApp = & $AdbPath -s $Serial shell am force-stop $appPackage 2>&1
    $stopAppExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'force-stop-app.txt') $stopApp $stopAppExit
    if ($stopAppExit -ne 0) { throw 'Could not force-stop the isolated FotoLapor debug app.' }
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
        throw 'At least one FotoLapor/test process remained after explicit force-stop.'
    }

    Invoke-Instrumentation 'verify' (Join-Path $evidence 'verify-instrumentation.txt')
    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture post-test logcat.' }

    @(
        'result=VERIFIED PASS — synthetic Room-v7 rollback fixture across host-forced process stop'
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "fixtureToken=$RunToken"
        'boundary=after injected candidate transaction rollback and database close; not a mid-transaction crash test'
        "appApkSha256=$((Get-Content (Join-Path $evidence 'app-apk-sha256.txt') -Raw).Trim())"
        "testApkSha256=$((Get-Content (Join-Path $evidence 'android-test-apk-sha256.txt') -Raw).Trim())"
        "evidence=$evidence"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    $passed = $true
} catch {
    $_ | Out-String | Set-Content (Join-Path $evidence 'failure.txt') -Encoding utf8
    throw
} finally {
    if ($prepareAttempted -and -not $passed) {
        try {
            Invoke-Instrumentation 'cleanup' (Join-Path $evidence 'failure-cleanup-instrumentation.txt')
        } catch {
            $_ | Out-String | Set-Content (Join-Path $evidence 'failure-cleanup-error.txt') -Encoding utf8
        }
    }
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
