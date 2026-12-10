[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5560',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v2-g02/wal-copy/$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.ProjectMigrationDesignInstrumentedTest#checkpointedClosedWalV7CopyReopensAndPreservesRows'
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'

if ($RunToken -notmatch '^[0-9a-f]{32}$') { throw 'RunToken must be 32 lowercase hexadecimal characters.' }
if (Test-Path $evidence) { throw "Evidence directory already exists; refusing to overwrite: $evidence" }
if (-not (Test-Path $AdbPath)) { throw "Android SDK adb.exe not found: $AdbPath" }
if (-not (Test-Path $wrapper)) { throw "Gradle wrapper not found: $wrapper" }
$null = New-Item -ItemType Directory -Path $evidence

function Save-Output([string]$Path, [object[]]$Output, [int]$ExitCode) {
    @("exitCode=$ExitCode") + ($Output | ForEach-Object { "$_" }) |
        Set-Content -Path $Path -Encoding utf8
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
        throw 'This WAL fixture test is restricted to FotoLapor_API36_Overnight, API 36.'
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
    $appHash = (Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant()
    $testHash = (Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant()
    $appHash | Set-Content (Join-Path $evidence 'app-apk-sha256.txt')
    $testHash | Set-Content (Join-Path $evidence 'android-test-apk-sha256.txt')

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

    $testOutput = & $AdbPath -s $Serial shell am instrument -w -r -e class $testClass $runner 2>&1
    $testExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'instrumentation.txt') $testOutput $testExit
    $testText = $testOutput -join "`n"
    if ($testExit -ne 0 -or $testText -notmatch 'OK \(1 test\)' -or
        $testText -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed') {
        throw "Focused WAL checkpoint/copy/reopen instrumentation failed; see $evidence/instrumentation.txt"
    }

    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture emulator logcat.' }

    @(
        'result=VERIFIED PASS — disposable Room-v7 WAL checkpoint/close/copy/quick_check/Room reopen fixture'
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "testClass=$testClass"
        "appApkSha256=$appHash"
        "testApkSha256=$testHash"
        "evidence=$evidence"
        'scope=synthetic UUID fixture only; no production migration, user database, or restore policy tested'
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
} catch {
    $_ | Out-String | Set-Content (Join-Path $evidence 'failure.txt') -Encoding utf8
    throw
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
