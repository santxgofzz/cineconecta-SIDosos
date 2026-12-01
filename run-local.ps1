param(
    [ValidateSet('Backend', 'Frontend')]
    [string]$Service = 'Backend'
)

$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$exitCode = 0

$port = 8080
$probePath = '/api/auth/csrf'
if ($Service -eq 'Frontend') {
    $port = 5174
    $probePath = '/'
}

# Reuse a running service only when its local response matches what we expect.
try {
    $response = Invoke-WebRequest -Uri "http://127.0.0.1:$port$probePath" `
        -UseBasicParsing -TimeoutSec 2
} catch {
    $response = $null
}

if ($null -ne $response -and $response.StatusCode -eq 200) {
    if ($Service -eq 'Frontend') {
        $alreadyRunning = $response.Content -match '<title>\s*CineConecta\b' -and
            $response.Content.Contains('src="/@vite/client"')
    } else {
        try {
            $csrf = $response.Content | ConvertFrom-Json
            $alreadyRunning = $csrf.headerName -eq 'X-CSRF-TOKEN' -and [bool]$csrf.token
        } catch {
            $alreadyRunning = $false
        }
    }

    if ($alreadyRunning) {
        Write-Host "$Service ya esta corriendo en http://127.0.0.1:$port/"
        exit 0
    }
}

Push-Location -LiteralPath $projectRoot
try {
    if ($Service -eq 'Frontend') {
        npm.cmd --prefix frontend run dev -- --host 127.0.0.1 --port 5174 --strictPort
    } else {
        $envFile = Join-Path $projectRoot '.env'
        if (-not (Test-Path -LiteralPath $envFile -PathType Leaf)) {
            throw 'Falta .env en la raiz del repositorio. Usa .env.example y configura Oracle y MongoDB Atlas.'
        }

        Get-Content -LiteralPath $envFile | ForEach-Object {
            if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
                $name = $matches[1]
                $value = $matches[2].Trim()
                if ($value -match '^("|'')(.*)\1$') {
                    $value = $matches[2]
                }
                [Environment]::SetEnvironmentVariable($name, $value, 'Process')
            }
        }

        foreach ($name in 'ORACLE_JDBC_URL', 'ORACLE_USERNAME', 'ORACLE_PASSWORD', 'MONGO_URI') {
            if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
                throw "Falta configurar $name en .env."
            }
        }

        $env:SPRING_PROFILES_ACTIVE = 'shared'
        $env:SERVER_PORT = '8080'
        mvn.cmd spring-boot:run
    }
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

exit $exitCode
