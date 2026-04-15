$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$frontend = Join-Path $root "frontend-react"
$spring = Join-Path $root "backend-spring"
$fastapi = Join-Path $root "backend-fastapi"
$venvDir = Join-Path $fastapi ".venv"
$venvPython = Join-Path $fastapi ".venv\Scripts\python.exe"
$frontendNodeModules = Join-Path $frontend "node_modules"

function Start-ServiceWindow {
    param (
        [string]$Title,
        [string]$WorkingDirectory,
        [string]$Command
    )

    # Each service gets its own shell window so logs stay readable and independent.
    Start-Process powershell -ArgumentList @(
        "-NoExit",
        "-Command",
        "Set-Location '$WorkingDirectory'; `$Host.UI.RawUI.WindowTitle = '$Title'; $Command"
    )
}

if (-not (Test-Path -LiteralPath $venvDir)) {
    Write-Host "Creating FastAPI venv..." -ForegroundColor Yellow
    Push-Location $fastapi
    try {
        # Bootstrap the FastAPI virtual environment on first run.
        python -m venv .venv
    } finally {
        Pop-Location
    }
}

if (-not (Test-Path -LiteralPath $venvPython)) {
    Write-Host "FastAPI python executable not found in .venv." -ForegroundColor Red
    exit 1
}

Write-Host "Installing FastAPI requirements..." -ForegroundColor Yellow
Push-Location $fastapi
try {
    # Install Python dependencies every run to keep the demo environment self-healing.
    & $venvPython -m pip install -r requirements.txt | Out-Host
} finally {
    Pop-Location
}

if (-not (Test-Path -LiteralPath $frontendNodeModules)) {
    Write-Host "Installing frontend dependencies..." -ForegroundColor Yellow
    Push-Location $frontend
    try {
        # Frontend dependencies are only installed when node_modules is missing.
        npm install | Out-Host
    } finally {
        Pop-Location
    }
}

Write-Host "Starting FastAPI on :8000"
Start-ServiceWindow -Title "backend-fastapi" -WorkingDirectory $fastapi -Command "& '$venvPython' run.py"

Write-Host "Starting Spring Boot on :8080"
Start-ServiceWindow -Title "backend-spring" -WorkingDirectory $spring -Command ".\gradlew.bat bootRun"

Write-Host "Starting React on :5173"
Start-ServiceWindow -Title "frontend-react" -WorkingDirectory $frontend -Command "npm run dev"

Write-Host ""
Write-Host "Started:" -ForegroundColor Green
Write-Host "  FastAPI      http://localhost:8000"
Write-Host "  Spring Boot  http://localhost:8080"
Write-Host "  React        http://localhost:5173"
