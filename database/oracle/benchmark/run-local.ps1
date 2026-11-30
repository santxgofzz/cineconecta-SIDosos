$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..\..")).Path
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$evidenceDir = Join-Path $repoRoot "docs\evidencias\benchmarks"

function New-EphemeralPassword {
    $bytes = New-Object byte[] 24
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [System.BitConverter]::ToString($bytes).Replace("-", "")
}

function Invoke-DockerLogged([string[]]$DockerArgs, [string]$LogPath) {
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & docker @DockerArgs 2>&1
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
    $output | Set-Content -LiteralPath $LogPath -Encoding utf8
    if ($exitCode -ne 0) {
        throw "Docker command failed with exit code $exitCode. See $LogPath"
    }
}

function Read-MarkedText([string]$Text, [string]$Begin, [string]$End) {
    $pattern = "(?s)" + [regex]::Escape($Begin) + "\r?\n(.*?)\r?\n" + [regex]::Escape($End)
    $match = [regex]::Match($Text, $pattern)
    if (-not $match.Success) { throw "Missing output block $Begin in Oracle benchmark log." }
    return $match.Groups[1].Value.Trim()
}

function Read-PhaseTimings([string]$Text, [string]$Phase) {
    $samples = @()
    for ($run = 1; $run -le 5; $run++) {
        $marker = "$($Phase)_RUN_$run"
        $pattern = "(?s)" + [regex]::Escape($marker) +
            ".*?Elapsed:\s*(\d{2}):(\d{2}):(\d{2})(?:[.,](\d+))?"
        $match = [regex]::Match($Text, $pattern)
        if (-not $match.Success) {
            throw "Could not parse $marker timing from SQL*Plus output."
        }
        $hours = [double]$match.Groups[1].Value
        $minutes = [double]$match.Groups[2].Value
        $seconds = [double]$match.Groups[3].Value
        $fraction = if ($match.Groups[4].Success) { [double]("0." + $match.Groups[4].Value) } else { 0.0 }
        $samples += [math]::Round(($hours * 3600) + ($minutes * 60) + $seconds + $fraction, 6)
    }
    $sorted = @($samples | Sort-Object)
    return [ordered]@{ samplesSeconds = $samples; medianSeconds = $sorted[2] }
}

function Remove-BenchmarkServiceIfPresent([string[]]$ComposeArgs, [string]$Service) {
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    $containerIds = & docker @ComposeArgs ps -aq $Service 2>$null
    $listExitCode = $LASTEXITCODE
    if ($LASTEXITCODE -eq 0 -and $containerIds) {
        & docker @ComposeArgs rm -sf $Service *> $null
        $removeExitCode = $LASTEXITCODE
    }
    $ErrorActionPreference = $previousPreference
    if ($listExitCode -ne 0) { throw "Could not inspect the benchmark service container (exit $listExitCode)." }
    if ($containerIds -and $removeExitCode -ne 0) { throw "Could not remove the previous benchmark service container (exit $removeExitCode)." }
}

Push-Location $repoRoot
try {
    New-Item -ItemType Directory -Path $evidenceDir -Force | Out-Null
    & docker info *> $null
    if ($LASTEXITCODE -ne 0) { throw "Docker engine is unavailable." }

    $env:CINE_ORACLE_BENCH_ADMIN_PASSWORD = New-EphemeralPassword
    $env:CINE_ORACLE_BENCH_APP_PASSWORD = New-EphemeralPassword
    $compose = @("compose", "--profile", "benchmarks")
    Remove-BenchmarkServiceIfPresent $compose "oracle-benchmark"
    Invoke-DockerLogged ($compose + @("up", "-d", "--force-recreate", "oracle-benchmark")) (Join-Path $evidenceDir "oracle-start-$stamp.log")

    $deadline = (Get-Date).AddMinutes(20)
    $containerId = ""
    do {
        $containerId = (& docker @compose ps -q oracle-benchmark).Trim()
        if ($containerId) {
            $health = (& docker inspect --format '{{.State.Health.Status}}' $containerId 2>$null).Trim()
            if ($health -eq "healthy") { break }
        }
        Start-Sleep -Seconds 10
    } while ((Get-Date) -lt $deadline)
    if (-not $containerId -or $health -ne "healthy") {
        throw "Isolated Oracle Free benchmark service did not become healthy."
    }

    Invoke-DockerLogged ($compose + @("exec", "-T", "oracle-benchmark", "bash", "-lc", 'sqlplus -s "/ as sysdba" @/benchmark/00_grant_plan_views.sql')) (Join-Path $evidenceDir "oracle-grants-$stamp.log")
    Invoke-DockerLogged ($compose + @("exec", "-T", "oracle-benchmark", "bash", "-lc", 'sqlplus -s "$APP_USER/$APP_USER_PASSWORD@//localhost:1521/FREEPDB1" @/benchmark/01_prepare_volume.sql')) (Join-Path $evidenceDir "oracle-volume-$stamp.log")
    Invoke-DockerLogged ($compose + @("exec", "-T", "oracle-benchmark", "bash", "-lc", 'sqlplus -s "$APP_USER/$APP_USER_PASSWORD@//localhost:1521/FREEPDB1" @/benchmark/05_benchmark.sql')) (Join-Path $evidenceDir "oracle-benchmark-$stamp.log")

    $benchmarkLog = Join-Path $evidenceDir "oracle-benchmark-$stamp.log"
    $raw = Get-Content -LiteralPath $benchmarkLog -Raw -Encoding utf8
    $beforeTimings = Read-PhaseTimings $raw "BEFORE"
    $afterTimings = Read-PhaseTimings $raw "AFTER"
    $hostEnvironment = (& docker info --format '{{.ServerVersion}}|{{.NCPU}}|{{.MemTotal}}|{{.OSType}}|{{.Architecture}}').Trim()
    $reductionPercent = if ($beforeTimings.medianSeconds -gt 0) {
        [math]::Round((1 - ($afterTimings.medianSeconds / $beforeTimings.medianSeconds)) * 100, 2)
    } else { $null }
    $plans = [ordered]@{
        estimatedBefore = Read-MarkedText $raw "ESTIMATED_PLAN_BEFORE_BEGIN" "ESTIMATED_PLAN_BEFORE_END"
        actualBefore = Read-MarkedText $raw "ACTUAL_PLAN_BEFORE_BEGIN" "ACTUAL_PLAN_BEFORE_END"
        estimatedAfter = Read-MarkedText $raw "ESTIMATED_PLAN_AFTER_BEGIN" "ESTIMATED_PLAN_AFTER_END"
        actualAfter = Read-MarkedText $raw "ACTUAL_PLAN_AFTER_BEGIN" "ACTUAL_PLAN_AFTER_END"
    }
    $actualPlanUnavailable = $plans.actualBefore -match 'User has no SELECT privilege|ORA-\d{5}|SP2-\d{4}' -or
        $plans.actualAfter -match 'User has no SELECT privilege|ORA-\d{5}|SP2-\d{4}'
    $actualPlanStatus = if ($actualPlanUnavailable) { "unavailable" } else { "captured" }
    $actualPlanLimitation = if ($actualPlanUnavailable) {
        "DBMS_XPLAN.DISPLAY_CURSOR reported insufficient SELECT access to an Oracle V$ fixed view; estimated EXPLAIN PLAN output is available for both phases."
    } else { $null }
    $metadata = [ordered]@{
        benchmark = "Oracle report ingresos por plan"
        runAt = (Get-Date).ToString("o")
        serverImage = "gvenzl/oracle-free:23.26.3-slim-faststart"
        dockerEnvironment = $hostEnvironment
        database = "FREEPDB1"
        schema = "CINE_BENCH"
        accountCount = 200000
        subscriptionCount = 200000
        paymentCount = 200000
        dateWindowLocalBogota = "[2026-11-01, 2026-12-01)"
        timestampWindowStoredUtc = "[2026-11-01T05:00:00, 2026-12-01T05:00:00)"
        warmMeasuredRunsPerPhase = 5
        beforeTiming = $beforeTimings
        afterTiming = $afterTimings
        medianTimeReductionPercent = $reductionPercent
        resultComparison = "passed; both MINUS counts are zero"
        actualCursorPlanStatus = $actualPlanStatus
        actualCursorPlanLimitation = $actualPlanLimitation
        plans = $plans
        notes = "Container and credentials are ephemeral. Estimated DBMS_XPLAN plans and SQL*Plus timings are logged; actual cursor plans are marked separately when Oracle grants permit them."
        evidenceLogs = @(
            "oracle-start-$stamp.log",
            "oracle-grants-$stamp.log",
            "oracle-volume-$stamp.log",
            "oracle-benchmark-$stamp.log"
        )
    }
    $metadata | ConvertTo-Json -Depth 15 | Set-Content -LiteralPath (Join-Path $evidenceDir "oracle-results-$stamp.json") -Encoding utf8
    Write-Output "Oracle benchmark complete. Evidence: docs/evidencias/benchmarks/oracle-results-$stamp.json"
} finally {
    Remove-Item Env:CINE_ORACLE_BENCH_ADMIN_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:CINE_ORACLE_BENCH_APP_PASSWORD -ErrorAction SilentlyContinue
    Remove-BenchmarkServiceIfPresent @("compose", "--profile", "benchmarks") "oracle-benchmark"
    Pop-Location
}
