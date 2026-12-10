[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5554',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe',
    [ValidateSet(
        'everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9',
        'injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable'
    )]
    [string]$TestMethod = 'everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidenceName = if ($TestMethod -eq 'everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9') {
    'room-v7-v9-chain'
} else {
    'room-v8-v9-rollback'
}
$evidence = Join-Path $projectRoot "test-results/v3/$evidenceName-$RunToken"
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.ProjectRoomMigrationInstrumentedTest'
$testFilter = "$testClass#$TestMethod"
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'

if ($RunToken -notmatch '^[0-9a-f]{32}$') { throw 'RunToken must be 32 lowercase hexadecimal characters.' }
if (Test-Path $evidence) { throw "Evidence directory exists; refusing to overwrite: $evidence" }
if (-not (Test-Path $AdbPath)) { throw "adb.exe not found: $AdbPath" }
if (-not (Test-Path $wrapper)) { throw 'Gradle wrapper not found.' }
$null = New-Item -ItemType Directory -Path $evidence

function Save-CommandOutput([string]$Path, [object[]]$Output, [int]$ExitCode) {
    @("exitCode=$ExitCode") + ($Output | ForEach-Object { "$_" }) |
        Set-Content -Path $Path -Encoding utf8
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $devicesExit = $LASTEXITCODE
    Save-CommandOutput (Join-Path $evidence 'adb-devices.txt') $devices $devicesExit
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    if ($devicesExit -ne 0 -or $selected.Count -ne 1) { throw "Selected serial not uniquely online: $Serial" }

    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
    $avd = (& $AdbPath -s $Serial shell getprop ro.boot.qemu.avd_name).Trim()
    $qemu = (& $AdbPath -s $Serial shell getprop ro.kernel.qemu).Trim()
    @("serial=$Serial", "api=$api", "avd=$avd", "ro.kernel.qemu=$qemu") |
        Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $avd -ne 'FotoLapor_API36' -or $qemu -ne '1') {
        throw 'Restricted to the verified FotoLapor_API36 API36 emulator; no physical device is accepted.'
    }

    $buildStdout = Join-Path $evidence 'build-stdout.txt'
    $buildStderr = Join-Path $evidence 'build-stderr.txt'
    $buildArgs = @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain")
    $build = Start-Process -FilePath $env:ComSpec -ArgumentList $buildArgs -WorkingDirectory $projectRoot -PassThru -Wait -NoNewWindow `
        -RedirectStandardOutput $buildStdout -RedirectStandardError $buildStderr
    @("exitCode=$($build.ExitCode)", '--- stdout ---') + (Get-Content $buildStdout) + @('--- stderr ---') +
        (Get-Content $buildStderr) | Set-Content (Join-Path $evidence 'build.log') -Encoding utf8
    if ($build.ExitCode -ne 0) { throw "Gradle build failed; see $evidence/build.log" }
    if (-not (Test-Path $appApk) -or -not (Test-Path $testApk)) { throw 'Expected debug APK output is missing.' }
    (Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant() | Set-Content (Join-Path $evidence 'app-apk-sha256.txt')
    (Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant() | Set-Content (Join-Path $evidence 'android-test-apk-sha256.txt')

    $appInstall = & $AdbPath -s $Serial install -r $appApk 2>&1
    $appInstallExit = $LASTEXITCODE
    Save-CommandOutput (Join-Path $evidence 'install-app.txt') $appInstall $appInstallExit
    if ($appInstallExit -ne 0 -or ($appInstall -join "`n") -notmatch 'Success') { throw 'Debug APK install failed.' }
    $testInstall = & $AdbPath -s $Serial install -r $testApk 2>&1
    $testInstallExit = $LASTEXITCODE
    Save-CommandOutput (Join-Path $evidence 'install-test.txt') $testInstall $testInstallExit
    if ($testInstallExit -ne 0 -or ($testInstall -join "`n") -notmatch 'Success') { throw 'AndroidTest APK install failed.' }

    $instrumentation = & $AdbPath -s $Serial shell am instrument -w -r -e class $testFilter $runner 2>&1
    $instrumentationExit = $LASTEXITCODE
    Save-CommandOutput (Join-Path $evidence 'instrumentation.txt') $instrumentation $instrumentationExit
    $instrumentationText = $instrumentation -join "`n"
    $passed = $instrumentationExit -eq 0 -and $instrumentationText -match 'OK \(1 test\)' -and
        $instrumentationText -notmatch 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed'

    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-CommandOutput (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Unable to capture device logcat.' }
    $fatal = @($logcat | Where-Object {
        "$_" -match 'FATAL EXCEPTION|Fatal signal|Process .*com\.fotolapor\.poc.*died\.'
    })
    if ($fatal.Count -eq 0) {
        'No matches for FATAL EXCEPTION|Fatal signal|Process .*com\.fotolapor\.poc.*died.' |
            Set-Content (Join-Path $evidence 'fatal-app-log-matches.txt') -Encoding utf8
    } else {
        $fatal | Set-Content (Join-Path $evidence 'fatal-app-log-matches.txt') -Encoding utf8
    }

    @(
        "status=$(if ($passed) { 'VERIFIED PASS' } else { 'FAIL' })",
        "serial=$Serial", 'api=36', "avd=$avd", "test=$testFilter",
        "instrumentationExitCode=$instrumentationExit", "fatalAppLogMatch=$($fatal.Count -gt 0)",
        'fixtureScope=MigrationTestHelper UUID-named disposable databases only',
        'defaultDatabaseTouched=false',
        "command=scripts/test-v3-room-v7-v9-chain.ps1 -Serial $Serial -RunToken $RunToken -TestMethod $TestMethod"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    if (-not $passed) { throw "Focused migration chain test failed; see $evidence/instrumentation.txt" }
    Get-Content (Join-Path $evidence 'summary.txt') -Raw
} catch {
    @("status=FAIL", "error=$($_.Exception.Message)", "evidence=$evidence") |
        Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    throw
}
