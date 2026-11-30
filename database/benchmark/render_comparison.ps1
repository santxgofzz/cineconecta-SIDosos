$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$evidenceDir = Join-Path $repoRoot "docs\evidencias\benchmarks"
$oracleFile = Get-ChildItem -LiteralPath $evidenceDir -Filter "oracle-results-*.json" |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
$mongoFile = Get-ChildItem -LiteralPath $evidenceDir -Filter "mongodb-plans-*.json" |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $oracleFile -or -not $mongoFile) {
    throw "Run the isolated Oracle and MongoDB benchmark scripts before rendering a comparison."
}

$oracle = Get-Content -LiteralPath $oracleFile.FullName -Raw -Encoding utf8 | ConvertFrom-Json
$mongo = Get-Content -LiteralPath $mongoFile.FullName -Raw -Encoding utf8 | ConvertFrom-Json
if ($oracle.resultComparison -ne "passed; both MINUS counts are zero" -or
    -not $mongo.resultEquivalence.equivalent) {
    throw "A benchmark did not verify before/after result equivalence."
}

function Escape-Svg([string]$Value) {
    return [System.Security.SecurityElement]::Escape($Value)
}

function New-Panel([string]$Title, [string]$Unit, [double]$Before, [double]$After,
                   [int]$X, [int]$Y, [int]$Width = 400, [int]$Height = 190) {
    $max = [math]::Max([math]::Max($Before, $After), 1)
    $trackWidth = $Width - 125
    $beforeWidth = [math]::Round($trackWidth * $Before / $max)
    $afterWidth = [math]::Round($trackWidth * $After / $max)
    $beforeLabel = Escape-Svg ("{0:N2} {1}" -f $Before, $Unit)
    $afterLabel = Escape-Svg ("{0:N2} {1}" -f $After, $Unit)
    $titleLabel = Escape-Svg $Title
    return @"
<g transform="translate($X $Y)">
  <rect width="$Width" height="$Height" rx="12" fill="#202630" stroke="#45505f"/>
  <text x="18" y="30" fill="#f1f3f6" font-size="16" font-weight="700">$titleLabel</text>
  <text x="18" y="78" fill="#c5ccd5" font-size="13">Antes</text>
  <rect x="82" y="60" width="$trackWidth" height="24" rx="5" fill="#303744"/>
  <rect x="82" y="60" width="$beforeWidth" height="24" rx="5" fill="#82b8e5"/>
  <text x="82" y="101" fill="#c5ccd5" font-size="12">$beforeLabel</text>
  <text x="18" y="143" fill="#c5ccd5" font-size="13">Optimizado</text>
  <rect x="82" y="125" width="$trackWidth" height="24" rx="5" fill="#303744"/>
  <rect x="82" y="125" width="$afterWidth" height="24" rx="5" fill="#e4aa5a"/>
  <text x="82" y="168" fill="#c5ccd5" font-size="12">$afterLabel</text>
</g>
"@
}

$oraclePanel = @{
    Title = "Oracle - mediana de consulta"; Unit = "ms"
    Before = [double]$oracle.beforeTiming.medianSeconds * 1000
    After = [double]$oracle.afterTiming.medianSeconds * 1000
    X = 32; Y = 68
}
$mongoMedianPanel = @{
    Title = "MongoDB - mediana caliente"; Unit = "ms"
    Before = [double]$mongo.comparison.warmMedianBeforeMs
    After = [double]$mongo.comparison.warmMedianAfterMs
    X = 468; Y = 68
}
$mongoExplainPanel = @{
    Title = "MongoDB - explain executionTimeMillis"; Unit = "ms"
    Before = [double]$mongo.beforeMeasurement.executionTimeMillis
    After = [double]$mongo.afterMeasurement.executionTimeMillis
    X = 32; Y = 284
}
$mongoDocsPanel = @{
    Title = "MongoDB - documentos examinados"; Unit = "docs"
    Before = [double]$mongo.beforeMeasurement.totalDocsExamined
    After = [double]$mongo.afterMeasurement.totalDocsExamined
    X = 468; Y = 284
}
$panels = @(
    (New-Panel @oraclePanel),
    (New-Panel @mongoMedianPanel),
    (New-Panel @mongoExplainPanel),
    (New-Panel @mongoDocsPanel)
) -join [Environment]::NewLine

$oracleRun = Escape-Svg $oracle.runAt
$mongoRun = Escape-Svg $mongo.runAt
$svg = @"
<svg xmlns="http://www.w3.org/2000/svg" width="900" height="520" viewBox="0 0 900 520" role="img" aria-labelledby="title desc">
  <title id="title">Comparación antes y después de optimizar Oracle y MongoDB</title>
  <desc id="desc">Cuatro comparaciones con medidas leídas de los resultados reproducibles locales. Cada panel tiene su propia escala.</desc>
  <rect width="900" height="520" fill="#15191f"/>
  <text x="32" y="36" fill="#f1f3f6" font-size="21" font-weight="700">Benchmarks reproducibles — antes y después</text>
  $panels
  <text x="32" y="500" fill="#aeb7c3" font-size="12">Escala independiente por panel. Oracle: $oracleRun · MongoDB: $mongoRun</text>
</svg>
"@
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$output = Join-Path $evidenceDir "comparacion-oracle-mongodb-$stamp.svg"
[System.IO.File]::WriteAllText($output, $svg, [System.Text.UTF8Encoding]::new($false))
Write-Output "Comparison chart saved to $output"
