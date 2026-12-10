<#
.SYNOPSIS
Turns queued defect reports into one OMP turn, optionally in a named existing session.

.DESCRIPTION
Reads the defect queue, writes the findings to .omp\defects-latest.md, and invokes
OMP once. Two modes:

  default        new session in the project root
  -Resume <id>   appends one turn to that existing session (by id prefix, name, or path)

Resuming mutates the target session, so the session file is copied to
.omp\session-backups before the turn runs. OMP appends to a session file; it does not
rewrite it, but compaction during a long turn can, which is what the backup covers.

Nothing here runs unattended: this is the dispatch step a human issues.

.PARAMETER Resume
Session id prefix, session file name, or full path to resume.

.PARAMETER SessionDir
Session storage root. Default %USERPROFILE%\.omp\agent\sessions.

.PARAMETER Model
Optional model override passed to OMP.

.PARAMETER Extra
Extra instruction appended to the prompt (for example a scope limit).

.PARAMETER DryRun
Resolve everything, print the plan and the prompt, run nothing.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\dispatch-defects.ps1 -DryRun -Resume 01a16c44

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\dispatch-defects.ps1
#>
[CmdletBinding()]
param(
    [string]$Resume,
    [string]$SessionDir,
    [string]$Cwd,
    [string]$HostName = 'fotolapor-ws.taile1e97b.ts.net',
    [string]$Model,
    [string]$PromptFile,
    [string]$Extra,
    [switch]$DryRun
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if ([string]::IsNullOrWhiteSpace($Cwd)) { $Cwd = $projectRoot }
if ([string]::IsNullOrWhiteSpace($SessionDir)) {
    $SessionDir = Join-Path $env:USERPROFILE '.omp\agent\sessions'
}
if ([string]::IsNullOrWhiteSpace($PromptFile)) {
    $PromptFile = Join-Path $projectRoot 'scripts\prompts\omp-epic-dispatch.md'
}

function Get-Token([string]$Name) {
    $path = Join-Path $projectRoot ".omp\$Name"
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing credential file: .omp\$Name" }
    return (Get-Content -LiteralPath $path -Raw).Trim()
}

$queueToken = Get-Token 'queue-token'
try {
    $headers = @{ authorization = "Bearer $queueToken" }
    $markdown = (Invoke-WebRequest "https://${HostName}:8443/tickets?format=md" -Headers $headers -TimeoutSec 25 -UseBasicParsing).Content
} catch {
    throw "Could not read the defect queue: $($_.Exception.Message)"
}

if ([string]::IsNullOrWhiteSpace($markdown) -or $markdown -match '^_No defect reports filed\._$') {
    Write-Output 'DISPATCH_NOOP: the defect queue is empty'
    exit 0
}

$ticketPath = Join-Path $projectRoot '.omp\defects-latest.md'
[IO.File]::WriteAllText($ticketPath, $markdown, [Text.UTF8Encoding]::new($false))

if (Test-Path -LiteralPath $PromptFile -PathType Leaf) {
    # Read as UTF-8 explicitly: PowerShell 5.1 decodes a BOM-less file as ANSI and
    # would send mojibake to the agent.
    $instruction = [IO.File]::ReadAllText($PromptFile, [Text.UTF8Encoding]::new($false)).Trim()
} else {
    $instruction = @(
        'Fix only the defects listed in the attached report.',
        'Do not expand scope: no refactors, dependency changes, or unrelated cleanup.',
        'If a reported defect is not reproducible or the evidence is insufficient, say so instead of guessing.',
        'Run the focused tests that cover each change and report the exact command and result.',
        'Do not commit, push, uninstall, or clear app data.',
        'Report per defect as fixed, not reproducible, or needs more information, with evidence.'
    ) -join ' '
}
if (-not [string]::IsNullOrWhiteSpace($Extra)) { $instruction = "$instruction $Extra" }

$sessionPath = $null
if (-not [string]::IsNullOrWhiteSpace($Resume)) {
    if (Test-Path -LiteralPath $Resume -PathType Leaf) {
        $sessionPath = (Resolve-Path -LiteralPath $Resume).Path
    } else {
        $matches = @(Get-ChildItem -LiteralPath $SessionDir -Recurse -Filter "*.jsonl" -ErrorAction SilentlyContinue |
                Where-Object { $_.Name -like "*$Resume*" })
        if ($matches.Count -eq 0) { throw "No session file matches '$Resume' under $SessionDir" }
        if ($matches.Count -gt 1) {
            $listing = ($matches | ForEach-Object { $_.FullName }) -join '; '
            throw "Session selector '$Resume' matched $($matches.Count) files: $listing"
        }
        $sessionPath = $matches[0].FullName
    }
    $sizeMb = [math]::Round((Get-Item -LiteralPath $sessionPath).Length / 1MB, 1)
    Write-Output "SESSION: $sessionPath ($sizeMb MB)"
}

$dispatchPath = Join-Path $projectRoot '.omp\dispatch-latest.md'
$combined = $instruction + [Environment]::NewLine + [Environment]::NewLine + '---' + [Environment]::NewLine + [Environment]::NewLine + '## Attached defect report' + [Environment]::NewLine + [Environment]::NewLine + $markdown
[IO.File]::WriteAllText($dispatchPath, $combined, [Text.UTF8Encoding]::new($false))

if ($DryRun) {
    Write-Output "TICKETS: $ticketPath"
    Write-Output "PROMPT:  $PromptFile"
    Write-Output "MODE: $(if ($sessionPath) { "resume $sessionPath" } else { 'new session' })"
    Write-Output "CWD: $Cwd"
    Write-Output '--- prompt ---'
    Write-Output "DISPATCH FILE: $dispatchPath"
    Write-Output "  bytes: $((Get-Item -LiteralPath $dispatchPath).Length)"
    Write-Output ("  " + (($instruction -split "`n")[0]))
    Write-Output '--- end ---'
    Write-Output 'DISPATCH_DRYRUN'
    exit 0
}

if ($sessionPath) {
    $backupDir = Join-Path $projectRoot '.omp\session-backups'
    if (-not (Test-Path -LiteralPath $backupDir -PathType Container)) {
        New-Item -ItemType Directory -Path $backupDir -Force | Out-Null
    }
    $backupPath = Join-Path $backupDir ("{0}-{1}.jsonl" -f [IO.Path]::GetFileNameWithoutExtension($sessionPath), [DateTime]::UtcNow.ToString('yyyyMMdd-HHmmssZ'))
    Copy-Item -LiteralPath $sessionPath -Destination $backupPath
    Write-Output "BACKUP: $backupPath"
}

$ompArgs = @('-p', '--cwd', $Cwd)
if (-not [string]::IsNullOrWhiteSpace($Model)) { $ompArgs += @('--model', $Model) }
if ($sessionPath) { $ompArgs += @('-r', $sessionPath) }
# Everything goes through one @file argument. Passing the instruction as its own
# argument let PowerShell/omp split it on spaces, which turned words into separate
# user messages; a single file reference has no such failure mode.
$ompArgs += "@$dispatchPath"

Write-Output "DISPATCH: omp $($ompArgs -join ' ')"
& omp @ompArgs
$exitCode = $LASTEXITCODE
if ($exitCode -ne 0) {
    Write-Output "DISPATCH_FAIL: omp exited $exitCode"
    exit $exitCode
}
Write-Output 'DISPATCH_PASS'
