[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5560',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v2-g03/project-report-restart/$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.ProjectReportProcessRestartInstrumentedTest#lastProjectAndActiveReportSurviveTargetProcessRestart'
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
function Invoke-AdbPull([string]$Remote, [string]$Destination, [string]$LogPath) {
    $stdoutPath = "$LogPath.stdout"
    $stderrPath = "$LogPath.stderr"
    $pullProcess = Start-Process -FilePath $AdbPath -ArgumentList @('-s', $Serial, 'pull', $Remote, $Destination) `
        -PassThru -Wait -NoNewWindow -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath
    $pullOutput = @(Get-Content $stdoutPath) + @(Get-Content $stderrPath)
    Save-Output $LogPath $pullOutput $pullProcess.ExitCode
    return $pullProcess.ExitCode
}

function Invoke-Instrumentation([string]$Phase, [string]$LogPath) {
    $output = & $AdbPath -s $Serial shell am instrument -w -r `
        -e class $testClass `
        -e projectReportRestartPhase $Phase `
        -e projectReportRestartToken $RunToken `
        $runner 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output $LogPath $output $exitCode
    $text = $output -join "`n"
    if ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)') {
        throw "Instrumentation phase '$Phase' failed (adb exit $exitCode). See $LogPath"
    }
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $devicesExit = $LASTEXITCODE
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    Save-Output (Join-Path $evidence 'selected-device.txt') $selected $devicesExit
    if ($devicesExit -ne 0 -or $selected.Count -ne 1) {
        throw "Selected emulator serial is not uniquely online: $Serial"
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

    foreach ($artifact in @(@{ Name = 'app'; Path = $appApk }, @{ Name = 'test'; Path = $testApk })) {
        if (-not (Test-Path $artifact.Path)) { throw "Missing $($artifact.Name) APK: $($artifact.Path)" }
        (Get-FileHash $artifact.Path -Algorithm SHA256).Hash.ToLowerInvariant() |
            Set-Content (Join-Path $evidence "$($artifact.Name)-apk-sha256.txt")
        $install = & $AdbPath -s $Serial install -r $artifact.Path 2>&1
        $installExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "install-$($artifact.Name).txt") $install $installExit
        if ($installExit -ne 0 -or ($install -join "`n") -notmatch 'Success') {
            throw "APK install failed for $($artifact.Name); see $evidence/install-$($artifact.Name).txt"
        }
    }

    $clear = & $AdbPath -s $Serial logcat -c 2>&1
    Save-Output (Join-Path $evidence 'logcat-clear.txt') $clear $LASTEXITCODE
    if ($LASTEXITCODE -ne 0) { throw 'Could not clear emulator logcat before the isolated run.' }

    Invoke-Instrumentation 'seed' (Join-Path $evidence 'seed-instrumentation.txt')

    foreach ($package in @($appPackage, $testPackage)) {
        $stop = & $AdbPath -s $Serial shell am force-stop $package 2>&1
        $stopExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "force-stop-$package.txt") $stop $stopExit
        if ($stopExit -ne 0) { throw "Could not stop isolated package $package." }
    }
    Start-Sleep -Seconds 1
    $appPid = (& $AdbPath -s $Serial shell pidof $appPackage 2>&1) -join ' '
    $testPid = (& $AdbPath -s $Serial shell pidof $testPackage 2>&1) -join ' '
    @("appPid=$appPid", "testPid=$testPid") |
        Set-Content (Join-Path $evidence 'process-stop-verification.txt') -Encoding utf8
    if ($appPid -or $testPid) { throw 'A FotoLapor process remained after force-stop.' }

    Invoke-Instrumentation 'verify' (Join-Path $evidence 'verify-instrumentation.txt')

    foreach ($name in @('project-home-after-cold-restart', 'camera-destination-after-cold-restart')) {
        $remote = "/sdcard/Android/data/$appPackage/files/$name-$RunToken.png"
        $pullExit = Invoke-AdbPull $remote (Join-Path $evidence "$name.png") (Join-Path $evidence "$name-pull.txt")
        if ($pullExit -ne 0) { throw "Screenshot pull failed: $remote" }
    }
    $idsRemote = "/sdcard/Android/data/$appPackage/files/project-report-restart-$RunToken/ids.txt"
    $idsPullExit = Invoke-AdbPull $idsRemote (Join-Path $evidence 'project-report-ids.txt') `
        (Join-Path $evidence 'project-report-ids-pull.txt')
    if ($idsPullExit -ne 0) { throw 'Could not retrieve the synthetic Project ID manifest.' }

    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture post-test logcat.' }

    @(
        'result=VERIFIED PASS — isolated last-Project and active-Report state after host-forced target process stop'
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "runToken=$RunToken"
        'scope=synthetic DB/preferences; verified visible last Project, Project-scoped report, active camera destination and nested Back after process restart'
        "appApkSha256=$((Get-Content (Join-Path $evidence 'app-apk-sha256.txt') -Raw).Trim())"
        "testApkSha256=$((Get-Content (Join-Path $evidence 'test-apk-sha256.txt') -Raw).Trim())"
        "evidence=$evidence"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
} catch {
    @('result=FAIL', "error=$($_.Exception.Message)", "evidence=$evidence") |
        Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    throw
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
