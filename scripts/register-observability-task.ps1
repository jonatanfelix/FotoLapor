<#
.SYNOPSIS
Registers or removes the logon task that keeps the advisor stack alive.

.DESCRIPTION
Creates a per-user Scheduled Task (no elevation, run level Limited) that runs
scripts\start-observability.ps1 at logon. The task only starts loopback-bound Node
processes; it does not touch Tailscale, the firewall, or the emulator.

.PARAMETER Remove
Unregisters the task instead of creating it.

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\register-observability-task.ps1

.EXAMPLE
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\register-observability-task.ps1 -Remove
#>
[CmdletBinding()]
param([switch]$Remove)

$ErrorActionPreference = 'Stop'
$taskName = 'FotoLapor observability'
$projectRoot = Split-Path -Parent $PSScriptRoot
$starter = Join-Path $projectRoot 'scripts\start-observability.ps1'

if ($Remove) {
    $existing = Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
    if (-not $existing) {
        Write-Output "TASK_REMOVE_NOOP: '$taskName' is not registered"
        exit 0
    }
    Unregister-ScheduledTask -TaskName $taskName -Confirm:$false
    if (Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue) {
        throw "Task '$taskName' survived removal."
    }
    Write-Output "TASK_REMOVED: $taskName"
    exit 0
}

if (-not (Test-Path -LiteralPath $starter -PathType Leaf)) {
    throw "Starter script not found: $starter"
}

$action = New-ScheduledTaskAction -Execute 'powershell.exe' `
    -Argument "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$starter`"" `
    -WorkingDirectory $projectRoot
$trigger = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -StartWhenAvailable -ExecutionTimeLimit ([TimeSpan]::Zero) -MultipleInstances IgnoreNew
$principal = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited

Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings `
    -Principal $principal -Description 'Keeps the FotoLapor inspector and defect queue running for the advisor stack.' -Force | Out-Null

$task = Get-ScheduledTask -TaskName $taskName
$info = Get-ScheduledTaskInfo -TaskName $taskName
Write-Output "TASK_REGISTERED: $($task.TaskName)"
Write-Output "STATE: $($task.State) | RUNLEVEL: $($task.Principal.RunLevel) | TRIGGER: AtLogOn ($env:USERNAME)"
Write-Output "ACTION: $($task.Actions[0].Execute) $($task.Actions[0].Arguments)"
Write-Output "LAST_RESULT: $($info.LastTaskResult)"
