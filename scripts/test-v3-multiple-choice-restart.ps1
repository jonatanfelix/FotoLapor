[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5554',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v3/schema9-restart-$RunToken"
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testClass = 'com.fotolapor.poc.report.MultipleChoiceTemplateRestartInstrumentedTest#pinnedMultipleChoiceRevisionsAndReportValuesSurviveTargetProcessRestart'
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

function Invoke-Instrumentation([string]$Phase, [string]$LogPath) {
    $output = & $AdbPath -s $Serial shell am instrument -w -r `
        -e class $testClass `
        -e multipleChoiceRestartPhase $Phase `
        -e multipleChoiceRestartToken $RunToken `
        $runner 2>&1
    $exitCode = $LASTEXITCODE
    Save-Output $LogPath $output $exitCode
    $text = $output -join "`n"
    if ($exitCode -ne 0 -or $text -notmatch 'OK \(1 test\)' -or $text -match 'FAILURES!!!') {
        throw "Instrumentation phase '$Phase' failed (adb exit $exitCode). See $LogPath"
    }
}

function Pull-Evidence([string]$Name) {
    $remote = "/sdcard/Android/data/$appPackage/files/v3-multiple-choice-restart-$RunToken/$Name"
    $destination = Join-Path $evidence $Name
    $stdoutPath = Join-Path $evidence "$Name-pull.stdout"
    $stderrPath = Join-Path $evidence "$Name-pull.stderr"
    $process = Start-Process -FilePath $AdbPath -ArgumentList @('-s', $Serial, 'pull', $remote, $destination) `
        -PassThru -Wait -NoNewWindow -RedirectStandardOutput $stdoutPath -RedirectStandardError $stderrPath
    $output = @(Get-Content $stdoutPath) + @(Get-Content $stderrPath)
    Save-Output (Join-Path $evidence "$Name-pull.txt") $output $process.ExitCode
    if ($process.ExitCode -ne 0 -or -not (Test-Path $destination)) {
        throw "Could not preserve emulator evidence $Name."
    }
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $devicesExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'adb-devices.txt') $devices $devicesExit
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    if ($devicesExit -ne 0 -or $selected.Count -ne 1 -or $Serial -notmatch '^emulator-\d+$') {
        throw "Selected emulator serial is not uniquely online or is not an emulator: $Serial"
    }

    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
    $emulator = (& $AdbPath -s $Serial shell getprop ro.kernel.qemu).Trim()
    @("serial=$Serial", "api=$api", "ro.kernel.qemu=$emulator") |
        Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $emulator -ne '1') { throw 'Test is restricted to an Android Emulator API 36 device.' }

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
    $clearExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat-clear.txt') $clear $clearExit
    if ($clearExit -ne 0) { throw 'Could not clear emulator logcat before the isolated run.' }

    Invoke-Instrumentation 'seed' (Join-Path $evidence 'seed-instrumentation.txt')
    Pull-Evidence 'fixture.txt'

    foreach ($package in @($appPackage, $testPackage)) {
        $stop = & $AdbPath -s $Serial shell am force-stop $package 2>&1
        $stopExit = $LASTEXITCODE
        Save-Output (Join-Path $evidence "force-stop-$package.txt") $stop $stopExit
        if ($stopExit -ne 0) { throw "Could not stop isolated package $package." }
    }
    Start-Sleep -Seconds 1
    $appPid = (& $AdbPath -s $Serial shell pidof $appPackage 2>&1) -join ' '
    $testPid = (& $AdbPath -s $Serial shell pidof $testPackage 2>&1) -join ' '
    @("appPid=$appPid", "testPid=$testPid") | Set-Content (Join-Path $evidence 'process-stop-verification.txt') -Encoding utf8
    if ($appPid -or $testPid) { throw 'A FotoLapor process remained after force-stop.' }

    Invoke-Instrumentation 'verify' (Join-Path $evidence 'verify-instrumentation.txt')
    Pull-Evidence 'report-a-revision-1-after-restart.png'
    Pull-Evidence 'report-b-revision-2-after-restart.png'

    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime 2>&1
    $logcatExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'logcat.txt') $logcat $logcatExit
    if ($logcatExit -ne 0) { throw 'Could not capture post-test logcat.' }

    $fatal = Select-String -Path (Join-Path $evidence 'logcat.txt') -Pattern 'FATAL EXCEPTION|Fatal signal|Process .*com\.fotolapor\.poc.*died' -Quiet
    @(
        'result=VERIFIED PASS — isolated schema-9 multiple-choice template revisions and report values survived host-forced target-process stop/reopen'
        "serial=$Serial"
        "api=$api"
        "runToken=$RunToken"
        'fixture=synthetic Project, one custom template identity, immutable revisions 1 and 2, two Reports with distinct selected option IDs'
        'cleanup=verified fixture database/preferences/template files removed by test; evidence screenshots and logs retained'
        "fatalAppLogMatch=$fatal"
        "evidence=$evidence"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
} catch {
    @('result=FAIL', "error=$($_.Exception.Message)", "evidence=$evidence", 'synthetic-fixture-cleanup=not run automatically after failure') |
        Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8
    throw
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
