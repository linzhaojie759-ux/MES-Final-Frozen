# Run from a normal Windows PowerShell terminal. Creates an isolated schema per run.
[CmdletBinding()]
param(
    [string]$MySqlExe = 'mysql.exe',
    [string]$MySqlUser = 'root',
    [ValidateRange(1,65535)][int]$MySqlPort = 3306,
    [ValidateRange(1,65535)][int]$HttpPort = 18080,
    [string]$JarPath
)
$ErrorActionPreference = 'Stop'
$base = Split-Path $PSScriptRoot -Parent

# Parse both scripts before touching MySQL or creating an acceptance schema.
foreach ($scriptPath in @($PSCommandPath, (Join-Path $PSScriptRoot 'Test-MesWorkflow.ps1'))) {
    $parseTokens = $null
    $parseErrors = $null
    [System.Management.Automation.Language.Parser]::ParseFile($scriptPath, [ref]$parseTokens, [ref]$parseErrors) | Out-Null
    if ($parseErrors.Count -gt 0) {
        $messages = ($parseErrors | ForEach-Object { $_.Message }) -join '; '
        throw "PowerShell syntax check failed for $scriptPath : $messages"
    }
}

if ([string]::IsNullOrWhiteSpace($JarPath)) {
    $JarPath = Join-Path $base 'target/mes-experiment3-1.0.0.jar'
    if (!(Test-Path -LiteralPath $JarPath -PathType Leaf)) {
        $JarPath = Join-Path $base 'bin/mes-experiment3-1.0.0.jar'
    }
}
$jar = (Resolve-Path -LiteralPath $JarPath).Path
$schema = 'mes_acceptance_' + (Get-Date -Format 'yyyyMMddHHmmss') + '_' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$evidence = New-Item -ItemType Directory -Path (Join-Path (Get-Location) $schema)
$mysql = (Get-Command $MySqlExe -ErrorAction Stop).Source
$java = (Get-Command java.exe -ErrorAction Stop).Source
$secret = Read-Host "MySQL password for $MySqlUser" -AsSecureString
$plain = [System.Net.NetworkCredential]::new('', $secret).Password
$mysqlArgs = @('--no-defaults', '--protocol=TCP', '--host=127.0.0.1', "--port=$MySqlPort",
    "--user=$MySqlUser", '--connect-timeout=5', '--default-character-set=utf8mb4')
$environmentNames = @('MYSQL_PWD','MES_DB_URL','MES_DB_USERNAME','MES_DB_PASSWORD')
$previous = @{}
foreach ($name in $environmentNames) {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}
$process = $null
try {
    $env:MYSQL_PWD = $plain
    & $mysql @mysqlArgs '--execute=SELECT VERSION() AS mysql_version, @@port AS mysql_port;'
    if ($LASTEXITCODE -ne 0) { throw 'MySQL TCP connection or authentication failed.' }
    $encoding = [Text.UTF8Encoding]::new($false)
    $bootstrap = Join-Path $evidence.FullName 'initialize.sql'
    $parts = foreach ($name in 'mes_experiment3_new_database.sql','mes_phase2_foundation.sql','mes_phase3_execution.sql') {
        [IO.File]::ReadAllText((Join-Path $base "sql/$name"), $encoding).Replace('mes_experiment3_new', $schema)
    }
    [IO.File]::WriteAllText($bootstrap, ($parts -join [Environment]::NewLine), $encoding)
    $bootstrap = $bootstrap.Replace('\','/')
    & $mysql @mysqlArgs "--execute=source $bootstrap"
    if ($LASTEXITCODE -ne 0) { throw "Database initialization failed. Schema: $schema" }
    $env:MES_DB_URL = "jdbc:mysql://127.0.0.1:${MySqlPort}/${schema}?serverTimezone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true"
    $env:MES_DB_USERNAME = $MySqlUser
    $env:MES_DB_PASSWORD = $plain
    $env:MYSQL_PWD = $previous['MYSQL_PWD']
    $stdout = Join-Path $evidence.FullName 'spring-boot.stdout.log'
    $stderr = Join-Path $evidence.FullName 'spring-boot.stderr.log'
    $process = Start-Process -FilePath $java -ArgumentList @('-jar', ('"' + $jar + '"'),
        '--server.address=127.0.0.1', "--server.port=$HttpPort") -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    $url = "http://127.0.0.1:$HttpPort"
    $ready = $false
    for ($attempt = 0; $attempt -lt 40; $attempt++) {
        $process.Refresh()
        if ($process.HasExited) { throw "Spring Boot exited. Inspect $stdout and $stderr" }
        try {
            $probe = Invoke-WebRequest -Uri "$url/api/production-tasks" -UseBasicParsing -TimeoutSec 2
            if ((Get-Content -LiteralPath $stdout -Raw) -match 'Started MesApplication' -and $probe.StatusCode -eq 200) {
                $ready = $true
                break
            }
        } catch { Start-Sleep -Milliseconds 500 }
    }
    if (!$ready) { throw "Spring Boot or JDBC did not become ready. Inspect $stdout and $stderr" }
    $http = Join-Path $evidence.FullName 'mes-http-evidence.jsonl'
    & (Join-Path $PSScriptRoot 'Test-MesWorkflow.ps1') -BaseUrl $url -DisposableDatabase -EvidencePath $http
    $query = @'
SELECT w.work_order_no, st.id AS schedule_task_id, d.id AS detail_id, t.id AS production_task_id,
       t.status AS task_status, r.id AS report_id, r.status AS report_status, es.employee_id, es.shift_id,
       p.id AS payroll_id, p.pay_type_snapshot, p.basis_value, p.amount
FROM mes_payroll_detail p
JOIN mes_work_report r ON r.id=p.work_report_id
JOIN mes_employee_shift es ON es.id=r.employee_shift_id
JOIN mes_production_task t ON t.id=r.production_task_id
JOIN mes_schedule_result_detail d ON d.id=t.schedule_detail_id
JOIN mes_schedule_result sr ON sr.id=d.result_id
JOIN mes_schedule_task st ON st.id=sr.task_id
JOIN mes_work_order w ON w.id=d.work_order_id
JOIN mes_production_order po ON po.id=w.production_order_id
ORDER BY p.id;
'@
    $env:MYSQL_PWD = $plain
    $rows = & $mysql @mysqlArgs "--database=$schema" "--execute=$query"
    if ($LASTEXITCODE -ne 0) { throw 'Database linkage query failed.' }
    $rows | Set-Content -Encoding UTF8 (Join-Path $evidence.FullName 'database-links.tsv')
    if (@($rows).Count -ne 3 -or $rows[1] -notmatch '\t20\.00$' -or $rows[2] -notmatch '\t15\.00$') {
        throw 'Database linkage or payroll verification failed.'
    }
    Write-Host "PASS. HTTP and MySQL evidence: $($evidence.FullName)"
} finally {
    if ($process -and !$process.HasExited) { Stop-Process -Id $process.Id }
    foreach ($name in $environmentNames) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
}
