[CmdletBinding()]
param(
    [string]$Serial = 'emulator-5560',
    [string]$RunToken = [guid]::NewGuid().ToString('N'),
    [string]$AdbPath = 'C:\Android\Sdk\platform-tools\adb.exe',
    [long]$Seed = 2026102801
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$evidence = Join-Path $projectRoot "test-results/v2-g08/product-pdf-benchmark/$RunToken"
$wrapper = Join-Path $projectRoot 'gradlew.bat'
$appApk = Join-Path $projectRoot 'app/build/outputs/apk/debug/app-debug.apk'
$testApk = Join-Path $projectRoot 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
$appPackage = 'com.fotolapor.poc'
$testPackage = 'com.fotolapor.poc.test'
$runner = "$testPackage/androidx.test.runner.AndroidJUnitRunner"
$testMethod = 'com.fotolapor.poc.report.ProductPdfUniqueBenchmarkInstrumentedTest#runRequestedPhase'
$remoteEvidence = "/sdcard/Android/data/$appPackage/files/v2-g08/$RunToken"
$prepared = $false
$caseFailures = [System.Collections.Generic.List[string]]::new()

if ($RunToken -notmatch '^[0-9a-f]{32}$') { throw 'RunToken must be 32 lowercase hexadecimal characters.' }
if (Test-Path $evidence) { throw "Evidence directory already exists; refusing to overwrite: $evidence" }
if (-not (Test-Path $AdbPath)) { throw "Android SDK adb.exe not found: $AdbPath" }
if (-not (Test-Path $wrapper)) { throw 'Gradle wrapper is missing.' }
$null = New-Item -ItemType Directory -Path $evidence

function Save-Output([string]$Path, [object[]]$Output, [int]$ExitCode) {
    @("exitCode=$ExitCode") + ($Output | ForEach-Object { "$_" }) |
        Set-Content -Path $Path -Encoding utf8
}

function Invoke-Instrument([string]$Phase, [string]$Name, [string[]]$ExtraArgs = @()) {
    $outputPath = Join-Path $evidence $Name
    $instrumentArgs = @('shell', 'am', 'instrument', '-w', '-r', '-e', 'class', $testMethod,
        '-e', 'phase', $Phase, '-e', 'runToken', $RunToken)
    $instrumentArgs += $ExtraArgs
    $instrumentArgs += $runner
    $output = & $AdbPath -s $Serial @instrumentArgs 2>&1
    $exit = $LASTEXITCODE
    Save-Output $outputPath $output $exit
    $text = $output -join "`n"
    if ($exit -ne 0 -or $text -notmatch 'OK \(1 test\)' -or
        $text -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|FATAL EXCEPTION') {
        return $false
    }
    return $true
}

try {
    $devices = & $AdbPath devices -l 2>&1
    $devicesExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'adb-devices.txt') $devices $devicesExit
    $selected = @($devices | Where-Object { "$_" -match "^$([regex]::Escape($Serial))\s+device\b" })
    if ($devicesExit -ne 0 -or $selected.Count -ne 1) { throw "Selected emulator is not uniquely online: $Serial" }

    $api = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
    $avd = (& $AdbPath -s $Serial shell getprop ro.boot.qemu.avd_name).Trim()
    $qemu = (& $AdbPath -s $Serial shell getprop ro.kernel.qemu).Trim()
    $model = (& $AdbPath -s $Serial shell getprop ro.product.model).Trim()
    $deviceInfo = @("serial=$Serial", "api=$api", "avd=$avd", "ro.kernel.qemu=$qemu", "model=$model")
    $deviceInfo | Set-Content (Join-Path $evidence 'device-info.txt') -Encoding utf8
    if ($api -ne '36' -or $qemu -ne '1' -or $avd -ne 'FotoLapor_API36_Overnight') {
        throw 'Benchmark is restricted to FotoLapor_API36_Overnight, API 36; no physical device is used.'
    }

    $buildStdout = Join-Path $evidence 'build-stdout.txt'
    $buildStderr = Join-Path $evidence 'build-stderr.txt'
    $buildProcess = Start-Process -FilePath $env:ComSpec `
        -ArgumentList @('/d', '/c', "`"$wrapper`" :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon --console=plain") `
        -PassThru -Wait -NoNewWindow -RedirectStandardOutput $buildStdout -RedirectStandardError $buildStderr
    $buildExit = $buildProcess.ExitCode
    @("exitCode=$buildExit", '--- stdout ---') + (Get-Content $buildStdout) + @('--- stderr ---') +
        (Get-Content $buildStderr) | Set-Content -Path (Join-Path $evidence 'build.log') -Encoding utf8
    if ($buildExit -ne 0 -or -not (Test-Path $appApk) -or -not (Test-Path $testApk)) {
        throw 'Android app or AndroidTest build failed; inspect build.log.'
    }
    $appHash = (Get-FileHash $appApk -Algorithm SHA256).Hash.ToLowerInvariant()
    $testHash = (Get-FileHash $testApk -Algorithm SHA256).Hash.ToLowerInvariant()
    @("appSha256=$appHash", "appBytes=$((Get-Item $appApk).Length)", "androidTestSha256=$testHash",
        "androidTestBytes=$((Get-Item $testApk).Length)") | Set-Content (Join-Path $evidence 'apk-manifest.txt') -Encoding utf8

    $installApp = & $AdbPath -s $Serial install -r $appApk 2>&1
    $installAppExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'install-app.txt') $installApp $installAppExit
    if ($installAppExit -ne 0 -or ($installApp -join "`n") -notmatch 'Success') { throw 'Debug app install failed.' }
    $installTest = & $AdbPath -s $Serial install -r $testApk 2>&1
    $installTestExit = $LASTEXITCODE
    Save-Output (Join-Path $evidence 'install-android-test.txt') $installTest $installTestExit
    if ($installTestExit -ne 0 -or ($installTest -join "`n") -notmatch 'Success') { throw 'AndroidTest install failed.' }

    $prepareArgs = @('-e', 'seed', "$Seed")
    if (-not (Invoke-Instrument 'prepare' 'fixture-generation-instrumentation.txt' $prepareArgs)) {
        throw 'Unique fixture generation failed; inspect fixture-generation-instrumentation.txt.'
    }
    $prepared = $true

    $counts = @(10, 20, 50, 100, 300)
    $qualities = @('ECONOMY', 'STANDARD', 'HIGH')
    foreach ($count in $counts) {
        foreach ($quality in $qualities) {
            $caseId = "$count-$($quality.ToLowerInvariant())"
            $caseArgs = @('-e', 'count', "$count", '-e', 'quality', $quality, '-e', 'caseId', $caseId)
            $passed = Invoke-Instrument 'run' "instrumentation-$caseId.txt" $caseArgs
            if (-not $passed) {
                $caseFailures.Add($caseId)
            }
        }
    }

    if ($caseFailures.Count -eq 0) {
        if (-not (Invoke-Instrument 'cleanup' 'fixture-cleanup-instrumentation.txt')) {
            throw 'Synthetic fixture cleanup failed; external evidence has been retained.'
        }
        $prepared = $false
    }

$pullDirectory = Join-Path $evidence 'device-artifacts'
$pullStdout = Join-Path $evidence 'artifact-pull-stdout.txt'
$pullStderr = Join-Path $evidence 'artifact-pull-stderr.txt'
$pullProcess = Start-Process -FilePath $AdbPath `
    -ArgumentList @('-s', $Serial, 'pull', $remoteEvidence, $pullDirectory) `
    -Wait -PassThru -NoNewWindow `
    -RedirectStandardOutput $pullStdout -RedirectStandardError $pullStderr
$pullExit = $pullProcess.ExitCode
@("exitCode=$pullExit", '--- stdout ---') + (Get-Content $pullStdout) + @('--- stderr ---') +
    (Get-Content $pullStderr) | Set-Content (Join-Path $evidence 'artifact-pull.txt') -Encoding utf8
if ($pullExit -ne 0) { throw 'Could not retrieve app-specific synthetic benchmark evidence.' }

    $logcat = & $AdbPath -s $Serial logcat -d -v threadtime -s 'AndroidRuntime:E' 'ActivityManager:W' 'SQLiteLog:W' 'PdfDocument:W' '*:S' 2>&1
    Save-Output (Join-Path $evidence 'logcat-filtered.txt') $logcat $LASTEXITCODE

    $status = if ($caseFailures.Count -eq 0) { 'PASS' } else { 'FAIL' }
    @(
        "status=$status"
        "serial=$Serial"
        "api=$api"
        "avd=$avd"
        "seed=$Seed"
        "casesExpected=15"
        "casesFailed=$($caseFailures.Count)"
        "failedCases=$($caseFailures -join ',')"
        "fixtureCount=300"
        "fixtureStatePreservedOnFailure=$prepared"
        "remoteEvidence=$remoteEvidence"
        "localEvidence=$evidence"
        "scope=synthetic unique JPEGs; ProductPdfExporter; isolated fixture DBs; no physical device or personal media"
        "share=internal FileProvider URI/read payload verified for 20-photo Standard case; chooser not launched"
        "lowStorage=not simulated by filling emulator storage"
    ) | Set-Content (Join-Path $evidence 'summary.txt') -Encoding utf8

    if ($caseFailures.Count -gt 0) { throw "Benchmark cases failed: $($caseFailures -join ', '). See $evidence." }
} catch {
    $_ | Out-String | Set-Content -Path (Join-Path $evidence 'failure.txt') -Encoding utf8
    if ($prepared) {
        "Synthetic fixtures remain under app-private files/v2-g08/$RunToken for diagnosis; no cleanup was attempted." |
            Set-Content (Join-Path $evidence 'fixture-state.txt') -Encoding utf8
    }
    throw
}

Get-Content (Join-Path $evidence 'summary.txt') -Raw
