# Starts the whole local development setup with one command: database container, backend and frontend.
# Usage (from any folder):  .\scripts\dev.ps1            start everything
#                           .\scripts\dev.ps1 -SkipDatabase   do not touch the Docker database
# The backend and the frontend each open in their own window. Close a window to stop that part.
# Secrets are read from the git-ignored ".env" file in the project root and are never printed.

param(
    [switch]$SkipDatabase
)

$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$environmentFilePath = Join-Path $projectRoot '.env'
$backendFolderPath = Join-Path $projectRoot 'backend'
$frontendFolderPath = Join-Path $projectRoot 'frontend'
$requiredVariableNames = @('CRM_DB_URL', 'CRM_DB_RUNTIME_PASSWORD', 'CRM_DB_MIGRATOR_PASSWORD', 'CRM_JWT_SECRET')

# Reads every NAME=value line of the .env file into this process's environment so the child windows inherit it.
function Import-EnvironmentFile {
    param([string]$FilePath)

    if (-not (Test-Path $FilePath)) {
        throw "Missing $FilePath. Copy .env.example to .env and fill in the values."
    }
    foreach ($line in Get-Content $FilePath) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
            $variableName = $Matches[1]
            $variableValue = $Matches[2].Trim().Trim('"').Trim("'")
            Set-Item -Path "env:$variableName" -Value $variableValue
        }
    }
}

# Stops with a clear message when a variable the backend cannot start without is empty. Prints names only.
function Assert-RequiredVariables {
    param([string[]]$VariableNames)

    $missingNames = $VariableNames | Where-Object { [string]::IsNullOrWhiteSpace((Get-Item "env:$_" -ErrorAction SilentlyContinue).Value) }
    if ($missingNames) {
        throw "These variables are empty in .env: $($missingNames -join ', ')"
    }
}

# Starts the PostgreSQL container from docker-compose.yml (does nothing if it is already running) and waits until it is healthy.
function Start-Database {
    param([string]$ComposeFolderPath)

    Push-Location $ComposeFolderPath
    try {
        docker compose up -d postgres
        if ($LASTEXITCODE -ne 0) {
            throw 'docker compose failed. Is Docker Desktop running?'
        }
        for ($attempt = 1; $attempt -le 30; $attempt++) {
            $healthStatus = docker inspect --format '{{.State.Health.Status}}' "$(docker compose ps -q postgres)"
            if ($healthStatus -eq 'healthy') {
                return
            }
            Start-Sleep -Seconds 2
        }
        throw 'The database container did not become healthy in 60 seconds.'
    }
    finally {
        Pop-Location
    }
}

# Opens a new PowerShell window in the given folder that runs one command. The window keeps the current environment.
function Start-InNewWindow {
    param([string]$WindowTitle, [string]$FolderPath, [string]$CommandText)

    $windowCommand = "`$Host.UI.RawUI.WindowTitle = '$WindowTitle'; $CommandText"
    Start-Process powershell -WorkingDirectory $FolderPath -ArgumentList '-NoExit', '-Command', $windowCommand
}

Import-EnvironmentFile -FilePath $environmentFilePath
Assert-RequiredVariables -VariableNames $requiredVariableNames

if (-not $SkipDatabase) {
    Write-Host 'Starting the database...'
    Start-Database -ComposeFolderPath $projectRoot
}

Write-Host 'Starting the backend (http://localhost:8080) and the frontend (http://localhost:5173)...'
Start-InNewWindow -WindowTitle 'CRM backend' -FolderPath $backendFolderPath -CommandText 'mvn spring-boot:run'
Start-InNewWindow -WindowTitle 'CRM frontend' -FolderPath $frontendFolderPath -CommandText 'npm run dev'

Write-Host 'Done. Open http://localhost:5173 once the backend window shows "Started".'
