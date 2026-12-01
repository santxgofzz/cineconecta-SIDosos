param(
    [Parameter(Mandatory)]
    [ValidateSet('Backend', 'Frontend')]
    [string]$Service
)

$ErrorActionPreference = 'Stop'
$port = if ($Service -eq 'Backend') { 8080 } else { 5174 }
$listeners = @(Get-NetTCPConnection -State Listen | Where-Object LocalPort -eq $port)
$processIds = @($listeners | Select-Object -ExpandProperty OwningProcess -Unique)

if ($processIds.Count -eq 0) {
    Write-Host "$Service ya esta detenido."
    exit 0
}

$nodeModulesPath = Join-Path $PSScriptRoot 'frontend\node_modules'
$viteCommand = [regex]::Escape($nodeModulesPath) +
    '[\\/](?:\.bin[\\/]+\.\.[\\/]+)?vite[\\/]bin[\\/]vite\.js\b'
$backendPath = Join-Path $PSScriptRoot 'target'
$processesToStop = foreach ($processId in $processIds) {
    $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId=$processId"
    $commandLine = [string]$processInfo.CommandLine

    if ($Service -eq 'Frontend') {
        $isCineConecta = $processInfo.Name -eq 'node.exe' -and
            $commandLine -match $viteCommand
    } else {
        $isMavenLaunch = $commandLine.Contains('co.edu.icesi.cineconecta.CineConectaApplication') -and
            $commandLine.IndexOf($backendPath, [StringComparison]::OrdinalIgnoreCase) -ge 0
        $isJarLaunch = $commandLine -match '\s-jar\s+"?(?:\.\\)?target[\\/]cineconecta-0\.0\.1-SNAPSHOT\.jar"?(?:\s|$)'
        $isCineConecta = $processInfo.Name -eq 'java.exe' -and ($isMavenLaunch -or $isJarLaunch)
    }

    if (-not $isCineConecta) {
        throw "No se pudo identificar el proceso $processId del puerto $port como $Service de CineConecta."
    }

    Get-Process -Id $processId
}

Stop-Process -InputObject $processesToStop
Write-Host "$Service detenido (puerto $port)."
