[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5554',
    [string]$RunId = [guid]::NewGuid().ToString(),
    [int]$TimeoutSeconds = 120
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$adbCommand = Get-Command adb.exe -ErrorAction Stop
$adb = $adbCommand.Source
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$evidence = Join-Path $projectRoot ("test-results/gate-2/pdf-p02-crash-retry/{0}-{1}" -f (Get-Date -Format 'yyyyMMdd-HHmmss'), $RunId)
$null = New-Item -ItemType Directory -Path $evidence -Force

if ($RunId -notmatch '^[0-9a-fA-F-]{36}$') { throw 'RunId must be a UUID.' }
if (-not (Test-Path $wrapper)) { throw "Gradle wrapper not found: $wrapper" }

function Save-CommandOutput([string]$Path, [scriptblock]$Command) {
    $output = & $Command 2>&1
    $exitCode = $LASTEXITCODE
    $output | Set-Content -Path $Path -Encoding utf8
    if ($exitCode -ne 0) { throw "Command failed with exit code $exitCode. Evidence: $Path" }
    return $output
}

$deviceList = Save-CommandOutput (Join-Path $evidence 'adb-devices.txt') { & $adb devices -l }
$deviceListText = $deviceList -join "`n"
if ($deviceListText -notmatch "(?m)^$([regex]::Escape($Serial))\s+device\b") {
    throw "Selected ADB serial is not authorized and online: $Serial"
}
$api = (& $adb -s $Serial shell getprop ro.build.version.sdk).Trim()
$avdName = (& $adb -s $Serial shell getprop ro.boot.qemu.avd_name).Trim()
$airplaneMode = (& $adb -s $Serial shell settings get global airplane_mode_on).Trim()
$emulatorFlag = (& $adb -s $Serial shell getprop ro.kernel.qemu).Trim()
@(
    "serial=$Serial"
    "avd=$avdName"
    "api=$api"
    "airplaneMode=$airplaneMode"
    "ro.kernel.qemu=$emulatorFlag"
) | Set-Content -Path (Join-Path $evidence 'device-info.txt') -Encoding utf8
if ($api -ne '36' -or $avdName -ne 'FotoLapor_API36' -or $emulatorFlag -ne '1') {
    throw 'P02 intentional process-death test is restricted to the named API 36 emulator.'
}

$buildLog = Join-Path $evidence 'build.log'
$buildStdout = Join-Path $evidence 'build-stdout.txt'
$buildStderr = Join-Path $evidence 'build-stderr.txt'
$buildArguments = @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain")
$buildProcess = Start-Process -FilePath $env:ComSpec -ArgumentList $buildArguments -PassThru -Wait -NoNewWindow `
    -RedirectStandardOutput $buildStdout -RedirectStandardError $buildStderr
$buildExit = $buildProcess.ExitCode
@("exitCode=$buildExit", '--- stdout ---') + (Get-Content $buildStdout) + @('--- stderr ---') +
    (Get-Content $buildStderr) | Set-Content -Path $buildLog -Encoding utf8
if ($buildExit -ne 0) { throw "Gradle build failed with exit code $buildExit. Evidence: $buildLog" }
if (-not (Test-Path $appApk) -or -not (Test-Path $testApk)) { throw 'Expected APK output is missing.' }
((Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant()) | Set-Content (Join-Path $evidence 'app-apk-sha256.txt')
((Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant()) | Set-Content (Join-Path $evidence 'android-test-apk-sha256.txt')

Save-CommandOutput (Join-Path $evidence 'install-app.txt') { & $adb -s $Serial install -r $appApk } | Out-Null
Save-CommandOutput (Join-Path $evidence 'install-test.txt') { & $adb -s $Serial install -r $testApk } | Out-Null
Save-CommandOutput (Join-Path $evidence 'logcat-clear.txt') { & $adb -s $Serial logcat -c } | Out-Null

$crashStdout = Join-Path $evidence 'crash-phase-instrumentation.txt'
$crashStderr = Join-Path $evidence 'crash-phase-stderr.txt'
$logcatPath = Join-Path $evidence 'p02-logcat.txt'
$logcatError = Join-Path $evidence 'p02-logcat-stderr.txt'
$logcatProcess = Start-Process -FilePath $adb -ArgumentList @('-s', $Serial, 'logcat', '-v', 'brief', '-s', 'FotoLaporP02:I') `
    -PassThru -NoNewWindow -RedirectStandardOutput $logcatPath -RedirectStandardError $logcatError
$crashArguments = @(
    '-s', $Serial, 'shell', 'am', 'instrument', '-w', '-r',
    '-e', 'class', 'com.fotolapor.poc.pdf.Gate2ExportRecoveryInstrumentedTest#holdsRealPdfRenderUntilHostKillsProcess',
    '-e', 'p02RunId', $RunId,
    'com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner'
)
$crashProcess = Start-Process -FilePath $adb -ArgumentList $crashArguments -PassThru -NoNewWindow `
    -RedirectStandardOutput $crashStdout -RedirectStandardError $crashStderr

$marker = "P02_RENDERING_READY run=$RunId"
$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$markerSeen = $false
while ((Get-Date) -lt $deadline) {
    if (Test-Path $logcatPath) {
        $currentLog = Get-Content $logcatPath -Raw -ErrorAction SilentlyContinue
        if ($currentLog -and $currentLog.Contains($marker)) { $markerSeen = $true; break }
    }
    if ($crashProcess.HasExited) { break }
    Start-Sleep -Milliseconds 500
}
if (-not $markerSeen) {
    if (-not $crashProcess.HasExited) { Stop-Process -Id $crashProcess.Id -Force }
    if (-not $logcatProcess.HasExited) { Stop-Process -Id $logcatProcess.Id -Force }
    throw "The real PDF renderer did not reach the kill point within $TimeoutSeconds seconds. See $crashStdout and $logcatPath"
}

Save-CommandOutput (Join-Path $evidence 'force-stop-app.txt') { & $adb -s $Serial shell am force-stop com.fotolapor.poc } | Out-Null
if (-not $crashProcess.WaitForExit(20000)) {
    Save-CommandOutput (Join-Path $evidence 'force-stop-test-runner.txt') { & $adb -s $Serial shell am force-stop com.fotolapor.poc.test } | Out-Null
    if (-not $crashProcess.WaitForExit(10000)) { Stop-Process -Id $crashProcess.Id -Force }
}
$appPidOutput = & $adb -s $Serial shell pidof com.fotolapor.poc
$appPid = if ($null -eq $appPidOutput) { '' } else { ($appPidOutput -join '').Trim() }
if ($appPid) { throw "FotoLapor process remained after force-stop: $appPid" }
if (-not $logcatProcess.HasExited) { Stop-Process -Id $logcatProcess.Id -Force }
$crashState = Save-CommandOutput (Join-Path $evidence 'crash-job-directory.txt') {
    & $adb -s $Serial shell run-as com.fotolapor.poc ls "files/gate2-p02/exports/$RunId"
}
$crashStateText = $crashState -join "`n"
if ($crashStateText -notmatch 'fotolapor-.*\.pdf\.tmp' -or $crashStateText -match 'output\.pdf') {
    throw "The app did not leave the expected in-render temporary state after process death. Evidence: $evidence"
}

$recoveryLog = Join-Path $evidence 'recovery-retry-instrumentation.txt'
$recoveryOutput = & $adb -s $Serial shell am instrument -w -r `
    -e class 'com.fotolapor.poc.pdf.Gate2ExportRecoveryInstrumentedTest#recoversAfterProcessDeathAndRetriesFromTheSameSnapshot' `
    -e p02RunId $RunId com.fotolapor.poc.test/androidx.test.runner.AndroidJUnitRunner 2>&1
$recoveryExit = $LASTEXITCODE
$recoveryOutput | Set-Content -Path $recoveryLog -Encoding utf8
if ($recoveryExit -ne 0 -or ($recoveryOutput -join "`n") -notmatch 'OK \(1 test\)') {
    throw "Recovery/retry instrumentation failed with exit code $recoveryExit. Evidence: $recoveryLog"
}

$remoteEvidence = "/sdcard/Android/data/com.fotolapor.poc/files/gate2-p02/$RunId"
$localEvidence = Join-Path $evidence 'device-output'
$pullStdout = Join-Path $evidence 'adb-pull-stdout.txt'
$pullStderr = Join-Path $evidence 'adb-pull-stderr.txt'
$pullProcess = Start-Process -FilePath $adb -ArgumentList @('-s', $Serial, 'pull', $remoteEvidence, $localEvidence) `
    -PassThru -Wait -NoNewWindow -RedirectStandardOutput $pullStdout -RedirectStandardError $pullStderr
$pullExit = $pullProcess.ExitCode
$pullRecord = @("exitCode=$pullExit")
if (Test-Path $pullStdout) { $pullRecord += Get-Content $pullStdout }
if (Test-Path $pullStderr) { $pullRecord += Get-Content $pullStderr }
$pullRecord | Set-Content -Path (Join-Path $evidence 'adb-pull.txt') -Encoding utf8
if ($pullExit -ne 0) { throw "Could not retrieve verified device evidence: $remoteEvidence" }
$resultPath = Join-Path $localEvidence 'result.json'
$pdfPath = Join-Path $localEvidence 'retry-output.pdf'
if (-not (Test-Path $resultPath) -or -not (Test-Path $pdfPath)) { throw 'Device recovery evidence is incomplete.' }
$result = Get-Content $resultPath -Raw | ConvertFrom-Json
$localPdfHash = (Get-FileHash $pdfPath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($result.status -ne 'SUCCEEDED' -or $result.recoveredFrom -ne 'FAILED' -or
    $result.attemptCount -ne 2 -or $result.outputSha256 -ne $localPdfHash -or
    $result.sourceHashesUnchanged -ne $true) {
    throw 'Retrieved result does not prove a same-snapshot retry with unchanged sources.'
}

@(
    "result=VERIFIED PASS"
    "runId=$RunId"
    "serial=$Serial"
    "api=$api"
    "avd=$avdName"
    "snapshotSha256=$($result.snapshotSha256)"
    "reportRevision=$($result.reportRevision)"
    "photos=$($result.photoCount)"
    "pages=$($result.pageCount)"
    "pdfBytes=$($result.outputBytes)"
    "pdfSha256=$localPdfHash"
    "durationMs=$($result.durationMs)"
    "evidence=$evidence"
) | Set-Content -Path (Join-Path $evidence 'summary.txt') -Encoding utf8
Write-Output (Get-Content (Join-Path $evidence 'summary.txt') -Raw)
