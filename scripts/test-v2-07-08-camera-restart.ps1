[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5554',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v3/camera-report-restart-$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.CameraMultiReportRestartInstrumentedTest#rapidCameraCapturesStayWithTheirReportAcrossSwitchAndProcessRestart'
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$remoteEvidence = "/sdcard/Android/data/$appPackage/files/test-evidence/camera-sequence-$RunToken"

if ($RunToken -notmatch '^[0-9a-f]{32}$') { throw 'RunToken must be 32 lowercase hexadecimal characters.' }
if (Test-Path $evidence) { throw "Evidence directory already exists; refusing to overwrite: $evidence" }
if (-not (Test-Path $AdbPath)) { throw "Android SDK adb.exe not found: $AdbPath" }
if (-not (Test-Path $wrapper)) { throw "Gradle wrapper not found: $wrapper" }
$null = New-Item -ItemType Directory -Path $evidence
$fixtureMayExist = $false

function Save-Output([string]$Path, [object[]]$Output, [int]$ExitCode) {
    @("exitCode=$ExitCode") + ($Output | ForEach-Object { "$_" }) |
        Set-Content -Path $Path -Encoding utf8
}
function Get-CameraPermissionState {
    $dump = & $AdbPath -s $Serial shell dumpsys package $appPackage 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'camera-permission-dumpsys.txt') $dump $exitCode
    if ($exitCode -ne 0) { throw 'Could not inspect emulator CAMERA permission state.' }
    $line = $dump | Where-Object { "$_" -match '^\s*android\.permission\.CAMERA:\s+granted=(true|false)' } | Select-Object -First 1
    if ("$line" -match 'granted=(true|false)') {
        return $(if ($Matches[1] -eq 'true') { 'granted' } else { 'denied' })
    }
    throw 'CAMERA permission state was not present in dumpsys package output.'
}

function Restore-CameraPermission([bool]$WasGranted) {
    if ($WasGranted) { return }
    foreach ($package in @($appPackage, $testPackage)) {
        $stop = & $AdbPath -s $Serial shell am force-stop $package 2>&1
        $stopExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "permission-restore-force-stop-$package.txt") $stop $stopExit
        if ($stopExit -ne 0) { throw "Could not stop $package before restoring CAMERA permission." }
    }
    $revoke = & $AdbPath -s $Serial shell pm revoke $appPackage android.permission.CAMERA 2>&1
    $revokeExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'camera-permission-revoke.txt') $revoke $revokeExit
    $state = Get-CameraPermissionState
    @("restored=denied", "observed=$state") | Set-Content (Join-Path $evidence 'camera-permission-after.txt') -Encoding utf8
    if ($revokeExit -ne 0 -or $state -ne 'denied') { throw 'Could not restore the emulator app CAMERA permission to its original denied state.' }
}

function Initialize-CameraPermission {
    $state = Get-CameraPermissionState
    $state | Set-Content (Join-Path $evidence 'camera-permission-before.txt') -Encoding utf8
    $script:cameraPermissionWasGranted = $state -eq 'granted'
    if (-not $script:cameraPermissionWasGranted) {
        $grant = & $AdbPath -s $Serial shell pm grant $appPackage android.permission.CAMERA 2>&1
        $grantExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence 'camera-permission-grant.txt') $grant $grantExit
        $grantedState = Get-CameraPermissionState
        if ($grantExit -ne 0 -or $grantedState -ne 'granted') { throw 'Could not grant CAMERA to the FotoLapor debug app on the emulator.' }
    }
}

function Restore-OriginalCameraPermission {
    if ($null -ne $script:cameraPermissionWasGranted) {
        Restore-CameraPermission ([bool]$script:cameraPermissionWasGranted)
        $script:cameraPermissionWasGranted = $null
    }
}

 $script:cameraPermissionWasGranted = $null

function Invoke-Instrumentation([string]$Phase, [string]$LogPath, [switch]$AllowExpectedFailure) {
    $output = & $AdbPath -s $Serial shell am instrument -w -r `
        -e class $testClass `
        -e cameraSequencePhase $Phase `
        -e cameraSequenceToken $RunToken `
        $runner 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output $LogPath $output $exitCode
    $text = $output -join "`n"
    if ($AllowExpectedFailure) { return ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)' -or $text -match 'FAILURES!!!') }
    if ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)' -or $text -match 'FAILURES!!!') {
        throw "Instrumentation phase '$Phase' failed (adb exit $exitCode). See $LogPath"
    }
}

function Pull-Evidence([string]$LogPath) {
    $destination = Join-Path $evidence 'device-output'
    $null = New-Item -ItemType Directory -Path $destination -Force
    $stdoutPath = "$LogPath.stdout"
    $stderrPath = "$LogPath.stderr"
    $pull = Start-Process -FilePath $AdbPath `
        -ArgumentList @('-s', $Serial, 'pull', $remoteEvidence, $destination) `
        -PassThru -Wait -NoNewWindow `
        -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath
    $output = @(Get-Content $stdoutPath -ErrorAction SilentlyContinue) + @(Get-Content $stderrPath -ErrorAction SilentlyContinue)
    Save-Output $LogPath $output $pull.ExitCode
    if ($pull.ExitCode -ne 0) { throw "Could not pull synthetic camera evidence; see $LogPath" }
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $deviceExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'adb-devices.txt') $devices $deviceExit
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    if ($deviceExit -ne 0 -or $selected.Count -ne 1) { throw "Selected emulator is not uniquely online: $Serial" }
    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
    $qemu = (& $AdbPath -s $Serial shell getprop ro.kernel.qemu).Trim()
    @("serial=$Serial", "api=$api", "ro.kernel.qemu=$qemu") | Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $qemu -ne '1') { throw 'This test requires the authorized Android API36 emulator.' }

    $buildOut = Join-Path $evidence 'build-stdout.txt'
    $buildErr = Join-Path $evidence 'build-stderr.txt'
    $buildArgs = @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain")
    $build = Start-Process -FilePath $env:ComSpec -ArgumentList $buildArgs -PassThru -Wait -NoNewWindow `
        -RedirectStandardOutput $buildOut -RedirectStandardError $buildErr
    @("exitCode=$($build.ExitCode)", '--- stdout ---') + @(Get-Content $buildOut) + @('--- stderr ---') + @(Get-Content $buildErr) |
        Set-Content (Join-Path $evidence 'build.log') -Encoding utf8
    if ($build.ExitCode -ne 0) { throw "Gradle build failed; see $evidence/build.log" }

    foreach ($apk in @(@{ Name = 'app'; Path = $appApk }, @{ Name = 'test'; Path = $testApk })) {
        if (-not (Test-Path $apk.Path)) { throw "Missing $($apk.Name) APK: $($apk.Path)" }
        (Get-FileHash $apk.Path -Algorithm SHA256).Hash.ToLowerInvariant() |
            Set-Content (Join-Path $evidence "$($apk.Name)-apk-sha256.txt")
        $install = & $AdbPath -s $Serial install -r $apk.Path 2>&1
        $installExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "install-$($apk.Name).txt") $install $installExit
        if ($installExit -ne 0 -or ($install -join "`n") -notmatch 'Success') { throw "APK update install failed for $($apk.Name)." }
    }

    Initialize-CameraPermission


    $clear = & $AdbPath -s $Serial logcat -c 2>&1
    $clearExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat-clear.txt') $clear $clearExit
    if ($clearExit -ne 0) { throw 'Could not clear emulator logcat before the isolated test.' }

    $fixtureMayExist = $true
    Invoke-Instrumentation 'capture' (Join-Path $evidence 'capture-instrumentation.txt')
    foreach ($package in @($appPackage, $testPackage)) {
        $stop = & $AdbPath -s $Serial shell am force-stop $package 2>&1
        $stopExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "force-stop-$package.txt") $stop $stopExit
        if ($stopExit -ne 0) { throw "Could not stop $package." }
    }
    Start-Sleep -Seconds 1
    $appPid = (& $AdbPath -s $Serial shell pidof $appPackage 2>&1) -join ' '
    $testPid = (& $AdbPath -s $Serial shell pidof $testPackage 2>&1) -join ' '
    @("appPid=$appPid", "testPid=$testPid") | Set-Content (Join-Path $evidence 'process-stop-verification.txt') -Encoding utf8
    if ($appPid -or $testPid) { throw 'A FotoLapor process remained after force-stop.' }

    Invoke-Instrumentation 'verify' (Join-Path $evidence 'verify-instrumentation.txt')
    Pull-Evidence (Join-Path $evidence 'evidence-pull.txt')
    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture final logcat.' }
    $fatal = Select-String -Path (Join-Path $evidence 'logcat.txt') -Pattern 'FATAL EXCEPTION|Fatal signal|Process .*com\.fotolapor\.poc.*died' -Quiet
    Restore-OriginalCameraPermission

    @(
        'result=VERIFIED PASS — isolated CameraX photos stayed bound to their Report across switching and target-process restart'
        "serial=$Serial"
        "api=$api"
        "runToken=$RunToken"
        'fixture=two synthetic Reports; CameraX emulator captures only'
        'cleanup=instrumentation success path removed only this token-scoped DB, active key, photos, derivatives and template store'
        "fatalAppLogMatch=$fatal"
        "appApkSha256=$((Get-Content (Join-Path $evidence 'app-apk-sha256.txt') -Raw).Trim())"
        "testApkSha256=$((Get-Content (Join-Path $evidence 'test-apk-sha256.txt') -Raw).Trim())"
        "evidence=$evidence"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
} catch {
    @('result=FAIL', "error=$($_.Exception.Message)", "evidence=$evidence") |
        Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    if ($fixtureMayExist) {
        try {
            Pull-Evidence (Join-Path $evidence 'failure-evidence-pull.txt')
        } catch { $_ | Out-String | Set-Content (Join-Path $evidence 'failure-pull-error.txt') }
        try {
            Invoke-Instrumentation 'cleanup' (Join-Path $evidence 'scoped-cleanup-instrumentation.txt')
        } catch { $_ | Out-String | Set-Content (Join-Path $evidence 'scoped-cleanup-error.txt') }
    }
    try { Restore-OriginalCameraPermission }
    catch { $_ | Out-String | Set-Content (Join-Path $evidence 'camera-permission-restore-error.txt') }
    throw
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
