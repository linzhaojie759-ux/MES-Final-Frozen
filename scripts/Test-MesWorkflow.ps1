# Run against a disposable database initialized with all three project SQL scripts.
[CmdletBinding()]
param(
    [string]$BaseUrl = 'http://127.0.0.1:8080',
    [switch]$DisposableDatabase,
    [string]$EvidencePath = (Join-Path (Get-Location) 'mes-http-evidence.jsonl')
)

$ErrorActionPreference = 'Stop'
if (!$DisposableDatabase) { throw 'Pass -DisposableDatabase after selecting a disposable development database.' }
$base = $BaseUrl.TrimEnd('/')
if ($base -notmatch '^http://127\.0\.0\.1:[0-9]{1,5}$') {
    throw 'Workflow tests require the loopback URL supplied by Invoke-MesAcceptance.ps1.'
}
if ($env:MES_DB_URL -notmatch '^jdbc:mysql://127\.0\.0\.1:[0-9]{1,5}/(mes_acceptance_[0-9]{14}_[a-f0-9]{8})\?') {
    throw 'Use Invoke-MesAcceptance.ps1 to start MES against a new isolated acceptance schema.'
}
$acceptanceSchema = $Matches[1]
$evidenceDirectory = Split-Path -Parent ([IO.Path]::GetFullPath($EvidencePath))
if ((Split-Path -Leaf $evidenceDirectory) -ne $acceptanceSchema -or
    !(Test-Path -LiteralPath (Join-Path $evidenceDirectory 'initialize.sql') -PathType Leaf)) {
    throw 'Evidence must be written to the initialized acceptance directory for this run.'
}
$run = [guid]::NewGuid().ToString('N').Substring(0, 10)

function Call-Mes {
    param([string]$Verb, [string]$Route, [object]$Body, [int]$Status = 200)
    $options = @{ Method = $Verb; Uri = "$base/api/$Route"; TimeoutSec = 20 }
    if ($null -ne $Body) {
        $options.ContentType = 'application/json'
        $options.Body = $Body | ConvertTo-Json -Depth 8 -Compress
    }
    $content = $null
    try {
        $response = Invoke-WebRequest @options -UseBasicParsing
        $actual = [int]$response.StatusCode
        $content = $response.Content
    } catch {
        if (!$_.Exception.Response) { throw }
        $actual = [int]$_.Exception.Response.StatusCode
        $content = $_.ErrorDetails.Message
        if (!$content -and $_.Exception.Response -is [System.Net.HttpWebResponse]) {
            $reader = [IO.StreamReader]::new($_.Exception.Response.GetResponseStream())
            try { $content = $reader.ReadToEnd() } finally { $reader.Dispose() }
        }
    }
    [ordered]@{ run=$run; method=$Verb; path="/api/$Route"; request=$Body; status=$actual; response=$content } |
        ConvertTo-Json -Depth 12 -Compress | Add-Content -LiteralPath $EvidencePath -Encoding UTF8
    if ($actual -ne $Status) { throw "Expected $Status for $Verb $Route, got ${actual}: $content" }
    if (!$content) { throw "Missing response body for $Verb $Route" }
    $payload = $content | ConvertFrom-Json
    if ($Status -ge 400) {
        Assert-Mes ($payload.success -eq $false) 'Expected a MES error response.'
        Write-Host "$Verb $Route -> $Status $($payload.message)"
        return
    }
    if (!$payload.success) { throw $payload.message }
    Write-Host "$Verb $Route -> $Status"
    return $payload.data
}

function Assert-Mes {
    param([bool]$Condition, [string]$Message)
    if (!$Condition) { throw $Message }
}

$now = Get-Date
$day = $now.Date.AddDays(1)
$freeAt = $day.AddHours(8).ToString('yyyy-MM-ddTHH:mm:ss')
$due = $day.AddDays(4).AddHours(17).ToString('yyyy-MM-ddTHH:mm:ss')
$order = Call-Mes POST 'production-orders' @{orderNo="SMOKE-PO-$run"; productCode='SMOKE-BAG'; quantity=11; dueTime=$due}
$wo = Call-Mes POST "production-orders/$($order.id)/work-orders" @{
    workOrderNo="SMOKE-WO-$run"; quantity=10; priority=80; materialReady=1
}
$blocked = Call-Mes POST "production-orders/$($order.id)/work-orders" @{
    workOrderNo="SMOKE-NOMAT-$run"; quantity=1; priority=80; materialReady=0
}
$null = Call-Mes POST 'schedule-tasks' @{strategyType='PRIORITY_EDD_SPT'; workOrderIds=@($blocked.workOrderId)} 400
$types = @("SMOKE-CUT-$run", "SMOKE-SEW-$run")
foreach ($type in $types) {
    $null = Call-Mes POST 'equipment' @{
        equipmentCode=$type; equipmentName=$type; equipmentType=$type; status='AVAILABLE'; availableFrom=$freeAt
    }
}
$op1 = Call-Mes POST 'operations' @{
    workOrderId=$wo.workOrderId; operationCode='CUT'; operationName='Cut'; sequenceNo=1
    requiredEquipmentType=$types[0]; standardMinutes=10
}
$op2 = Call-Mes POST 'operations' @{
    workOrderId=$wo.workOrderId; operationCode='SEW'; operationName='Sew'; sequenceNo=2
    predecessorOperationId=$op1.id; requiredEquipmentType=$types[1]; standardMinutes=10
}
$null = Call-Mes POST 'operations' @{
    workOrderId=$wo.workOrderId; operationCode='PACK'; operationName='Pack'; sequenceNo=3
    predecessorOperationId=$op2.id; requiredEquipmentType="UNAVAILABLE-$run"; standardMinutes=10
}
$schedule = Call-Mes POST 'schedule-tasks' @{strategyType='PRIORITY_EDD_SPT'; workOrderIds=@($wo.workOrderId)}
$plan = Call-Mes POST "schedule-tasks/$($schedule.id)/execute"
Assert-Mes ($plan.taskId -eq $schedule.id -and $plan.totalOperations -eq 3 -and
    $plan.scheduledOperations -eq 2 -and $plan.unscheduledOperations -eq 1) 'Unexpected schedule task or operation totals.'
$exceptions = Call-Mes GET "schedule-results/$($schedule.id)?detailStatus=UNSCHEDULED"
Assert-Mes ($exceptions.details.Count -eq 1 -and $exceptions.details[0].conflictReason -eq 'NO_MATCHING_AVAILABLE_EQUIPMENT') 'Expected one equipment exception.'
$replayedPlan = Call-Mes POST "schedule-tasks/$($schedule.id)/execute"
Assert-Mes ($plan.resultId -gt 0 -and $replayedPlan.resultId -eq $plan.resultId) 'Replayed schedule returned a different result.'
$tasks = @(Call-Mes GET "production-tasks?status=RELEASED&workOrderId=$($wo.workOrderId)")
Assert-Mes ($tasks.Count -eq 2) 'Replaying schedule changed the task count.'
foreach ($task in $tasks) {
    Assert-Mes ($task.plannedStart -and $task.plannedEnd -and $task.status -eq 'RELEASED' -and
        $task.workOrderId -eq $wo.workOrderId) 'Unexpected released task, timestamp or work order.'
}
$tasks = @($tasks | Sort-Object -Property @{ Expression = { [datetime]$_.plannedStart }; Ascending = $true }, @{ Expression = { [long]$_.id }; Ascending = $true })
Assert-Mes ($tasks[0].operationId -eq $op1.id -and $tasks[1].operationId -eq $op2.id) 'Task order does not follow CUT then SEW.'
Assert-Mes (([datetime]$tasks[1].plannedStart) -ge ([datetime]$tasks[0].plannedEnd)) 'Precedence violated.'

$employee = Call-Mes POST 'employees' @{employeeNo="SMOKE-EMP-$run"; employeeName='Workflow Smoke Test'}
$shift = Call-Mes POST "employees/$($employee.employeeId)/shifts" @{
    shiftId=1; businessDate=$day.ToString('yyyy-MM-dd')
}
$null = Call-Mes POST "production-tasks/$($tasks[1].id)/claim" @{employeeShiftId=$shift.id} 400

$other = Call-Mes POST 'employees' @{employeeNo="SMOKE-OTHER-$run"; employeeName='Second Test Employee'}
$otherShift = Call-Mes POST "employees/$($other.employeeId)/shifts" @{
    shiftId=1; businessDate=$day.ToString('yyyy-MM-dd')
}
$earned = @()
for ($i = 0; $i -lt 2; $i++) {
    $task = $tasks[$i]
    $claimed = Call-Mes POST "production-tasks/$($task.id)/claim" @{employeeShiftId=$shift.id}
    Assert-Mes ($claimed.id -eq $task.id -and $claimed.claimedShiftId -eq $shift.id -and
        $claimed.status -eq 'IN_PROGRESS') 'Claim did not bind the expected task and employee shift.'
    $sameClaim = Call-Mes POST "production-tasks/$($task.id)/claim" @{employeeShiftId=$shift.id}
    Assert-Mes ($sameClaim.id -eq $task.id) 'Repeated claim did not preserve its ID.'
    $null = Call-Mes POST "production-tasks/$($task.id)/claim" @{employeeShiftId=$otherShift.id} 400
    $reportBody = @{
        productionTaskId=$task.id; employeeShiftId=$shift.id; submissionKey="$run-$i"
        completedQuantity=10; qualifiedQuantity=8; rejectedQuantity=2; durationMinutes=10
        workedAt=([datetime]$task.plannedStart).ToString('yyyy-MM-ddTHH:mm:ss')
    }
    $badQuantity = $reportBody.Clone()
    $badQuantity.qualifiedQuantity = 11
    $null = Call-Mes POST 'work-reports' $badQuantity 400
    $badHours = $reportBody.Clone()
    $badHours.durationMinutes = 0
    $null = Call-Mes POST 'work-reports' $badHours 400
    $report = Call-Mes POST 'work-reports' $reportBody
    # Same idempotency key with changed business data must be rejected as a key conflict.
    $sameKeyChanged = $reportBody.Clone()
    $sameKeyChanged.qualifiedQuantity = 7
    $sameKeyChanged.rejectedQuantity = 3
    $null = Call-Mes POST 'work-reports' $sameKeyChanged 400
    # A different key cannot bypass the employee's overlapping-work-time guard.
    $rekeyed = $reportBody.Clone()
    $rekeyed.submissionKey += '-changed'
    $null = Call-Mes POST 'work-reports' $rekeyed 400
    $again = Call-Mes POST 'work-reports' $reportBody
    Assert-Mes ($report.id -eq $again.id) 'Report retry did not preserve its ID.'
    $null = Call-Mes POST 'payroll/calculate' @{workReportId=$report.id} 400
    $null = Call-Mes PATCH "work-reports/$($report.id)/exception" @{reason='Smoke test marker'}
    $null = Call-Mes POST "work-reports/$($report.id)/review" @{approve=$true} 400
    $pending = @(Call-Mes GET "work-reports?productionTaskId=$($task.id)&status=SUBMITTED")
    Assert-Mes ($pending.Count -eq 1 -and $pending[0].id -eq $report.id -and
        $pending[0].status -eq 'SUBMITTED') 'Missing wage rule must roll back approval.'
    $type = @('PIECE', 'TIME')[$i]
    $rate = @(2.5, 90)[$i]
    $null = Call-Mes POST 'payroll-rules' @{
        operationId=$task.operationId; employeeId=$employee.employeeId; payType=$type
        effectiveFrom=$day.ToString('yyyy-MM-ddTHH:mm:ss'); unitRate=$rate
    }
    $approved = Call-Mes POST "work-reports/$($report.id)/review" @{approve=$true}
    $approvedAgain = Call-Mes POST "work-reports/$($report.id)/review" @{approve=$true}
    Assert-Mes ($approved.id -eq $report.id -and $approved.status -eq 'APPROVED' -and
        $approvedAgain.id -eq $report.id -and $approvedAgain.status -eq 'APPROVED') 'Review or repeated review returned an unexpected report.'
    $complete = Call-Mes GET "production-tasks/$($task.id)"
    Assert-Mes ($complete.status -eq 'COMPLETED') 'Approved report did not complete the task.'
    $automatic = @(Call-Mes GET "payroll/details?employeeId=$($employee.employeeId)" |
        Where-Object workReportId -eq $report.id)
    Assert-Mes ($automatic.Count -eq 1) 'Approval must create exactly one wage detail before manual calculation.'
    $pay = Call-Mes POST 'payroll/calculate' @{workReportId=$report.id}
    $basis = @(8, 10)[$i]
    $amount = @(20, 15)[$i]
    Assert-Mes ($pay.id -eq $automatic[0].id -and $pay.payType -eq $type -and
        $pay.basisValue -eq $basis -and [decimal]$pay.unitRate -eq [decimal]$rate -and
        [decimal]$pay.amount -eq $amount) 'Incorrect wage mapping, rate, basis, amount or retry ID.'
    $repeat = Call-Mes POST 'payroll/calculate' @{workReportId=$report.id}
    Assert-Mes ($pay.id -eq $repeat.id -and $pay.workReportId -eq $report.id) 'Payroll result cannot be traced or replayed.'
    $earned += [decimal]$pay.amount
}
$filters = "employeeId=$($employee.employeeId)&shiftId=1&from=$($day.ToString('yyyy-MM-dd'))&to=$($day.AddDays(1).ToString('yyyy-MM-dd'))"
$reports = @(Call-Mes GET "work-reports?employeeId=$($employee.employeeId)&status=APPROVED")
Assert-Mes ($reports.Count -eq 2) 'Approved reports were not returned.'
$details = @(Call-Mes GET "payroll/details?$filters")
$summary = @(Call-Mes GET "payroll/summary?$filters")
Assert-Mes ($details.Count -eq 2 -and $earned[0] -eq 20 -and $earned[1] -eq 15 -and
    $summary.Count -eq 1 -and [decimal]$summary[0].totalAmount -eq 35) 'Payroll detail and summary did not balance.'
Write-Host "PASS: order=$($order.id), workOrder=$($wo.workOrderId), payrollTotal=35.00"
