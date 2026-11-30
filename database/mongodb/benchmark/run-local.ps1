$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..\..")).Path
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$evidenceDir = Join-Path $repoRoot "docs\evidencias\benchmarks"
$measureLog = Join-Path $evidenceDir "mongodb-$stamp.log"
$prepareLog = Join-Path $evidenceDir "mongodb-prepare-$stamp.log"
$boundaryLog = Join-Path $evidenceDir "mongodb-boundary-$stamp.log"
$plansFile = Join-Path $evidenceDir "mongodb-plans-$stamp.json"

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

function Read-MarkedJson([string]$Text, [string]$Begin, [string]$End) {
    $pattern = "(?s)" + [regex]::Escape($Begin) + "\r?\n(.*?)\r?\n" + [regex]::Escape($End)
    $match = [regex]::Match($Text, $pattern)
    if (-not $match.Success) { throw "Missing JSON block $Begin in benchmark log." }
    return ($match.Groups[1].Value | ConvertFrom-Json)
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

    $compose = @("compose", "--profile", "benchmarks")
    Remove-BenchmarkServiceIfPresent $compose "mongodb-benchmark"
    Invoke-DockerLogged ($compose + @("up", "-d", "--force-recreate", "mongodb-benchmark")) (Join-Path $evidenceDir "mongodb-start-$stamp.log")

    $deadline = (Get-Date).AddMinutes(3)
    $containerId = ""
    do {
        $containerId = (& docker @compose ps -q mongodb-benchmark).Trim()
        if ($containerId) {
            $health = (& docker inspect --format '{{.State.Health.Status}}' $containerId 2>$null).Trim()
            if ($health -eq "healthy") { break }
        }
        Start-Sleep -Seconds 5
    } while ((Get-Date) -lt $deadline)
    if (-not $containerId -or $health -ne "healthy") {
        throw "Isolated MongoDB benchmark service did not become healthy."
    }

    Invoke-DockerLogged ($compose + @("exec", "-T", "mongodb-benchmark", "mongosh", "--quiet", "mongodb://127.0.0.1:27017/cineconecta_benchmark", "--file", "/benchmark/01_prepare_volume.js")) $prepareLog
    Invoke-DockerLogged ($compose + @("exec", "-T", "mongodb-benchmark", "mongosh", "--quiet", "mongodb://127.0.0.1:27017/cineconecta_benchmark", "--file", "/benchmark/02_measure_before_after.js")) $measureLog
    Invoke-DockerLogged ($compose + @("exec", "-T", "mongodb-benchmark", "mongosh", "--quiet", "mongodb://127.0.0.1:27017/cineconecta_benchmark", "--file", "/benchmark/03_verify_report_date_boundaries.js")) $boundaryLog

    $raw = Get-Content -LiteralPath $measureLog -Raw -Encoding utf8
    $boundaryRaw = Get-Content -LiteralPath $boundaryLog -Raw -Encoding utf8
    $boundaryVerification = Read-MarkedJson $boundaryRaw "REPORT_DATE_BOUNDARY_JSON_BEGIN" "REPORT_DATE_BOUNDARY_JSON_END"
    $beforeMeasurement = Read-MarkedJson $raw "MEASUREMENT_JSON_BEGIN_BEFORE" "MEASUREMENT_JSON_END_BEFORE"
    $afterMeasurement = Read-MarkedJson $raw "MEASUREMENT_JSON_BEGIN_AFTER" "MEASUREMENT_JSON_END_AFTER"
    $comparison = Read-MarkedJson $raw "METRICS_COMPARISON_JSON_BEGIN" "METRICS_COMPARISON_JSON_END"
    $evidence = [ordered]@{
        benchmark = "MongoDB consumption aggregation"
        runAt = (Get-Date).ToString("o")
        serverImage = "mongo:8.0"
        dockerEnvironment = (& docker info --format '{{.ServerVersion}}|{{.NCPU}}|{{.MemTotal}}|{{.OSType}}|{{.Architecture}}').Trim()
        database = "cineconecta_benchmark"
        volumeLog = [System.IO.Path]::GetFileName($prepareLog)
        fullOutputLog = [System.IO.Path]::GetFileName($measureLog)
        dateBoundaryLog = [System.IO.Path]::GetFileName($boundaryLog)
        reportDateBoundaryVerification = $boundaryVerification
        beforeExplain = Read-MarkedJson $raw "EXPLAIN_JSON_BEGIN_BEFORE" "EXPLAIN_JSON_END_BEFORE"
        beforeMeasurement = $beforeMeasurement
        afterExplain = Read-MarkedJson $raw "EXPLAIN_JSON_BEGIN_AFTER" "EXPLAIN_JSON_END_AFTER"
        afterMeasurement = $afterMeasurement
        resultEquivalence = Read-MarkedJson $raw "RESULT_EQUIVALENCE_JSON_BEGIN" "RESULT_EQUIVALENCE_JSON_END"
        comparison = $comparison
    }
    $evidence | ConvertTo-Json -Depth 100 | Set-Content -LiteralPath $plansFile -Encoding utf8
    if (-not $evidence.resultEquivalence.equivalent) {
        throw "MongoDB results differ before/after. Evidence: $plansFile"
    }
    if (-not $evidence.reportDateBoundaryVerification.equivalent) {
        throw "MongoDB report date boundary fixture failed. Evidence: $boundaryLog"
    }

    Write-Output "MongoDB benchmark complete. Evidence: $plansFile"
} finally {
    Remove-BenchmarkServiceIfPresent @("compose", "--profile", "benchmarks") "mongodb-benchmark"
    Pop-Location
}
