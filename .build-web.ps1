param(
    [switch]$Serve,
    [switch]$Deploy,
    [int]$Port = 8089,
    [string]$ProjectName = "the-unseen"
)

Clear-Host
$ErrorActionPreference = "Stop"

$WebsiteDir = Join-Path $PSScriptRoot "website"
if (-not (Test-Path (Join-Path $WebsiteDir "index.html"))) {
    throw "website/index.html not found in $WebsiteDir"
}

Write-Host "========================================" -ForegroundColor DarkCyan
Write-Host "  The Unseen — Website Check & Preview" -ForegroundColor Cyan
Write-Host "========================================" -ForegroundColor DarkCyan

# 1. Syntax-check JS modules
$node = Get-Command node -ErrorAction SilentlyContinue
if ($node) {
    $jsFiles = Get-ChildItem -Path (Join-Path $WebsiteDir "js") -Filter "*.js"
    Write-Host "`n[1/2] Syntax-checking $($jsFiles.Count) JavaScript file(s)..." -ForegroundColor Cyan
    foreach ($f in $jsFiles) {
        & $node.Source --check $f.FullName
        if ($LASTEXITCODE -ne 0) { throw "JavaScript syntax error in $($f.FullName)" }
    }
    Write-Host "All JS files passed syntax validation!" -ForegroundColor Green
}

# 2. Validate JSON data
$jsonFiles = Get-ChildItem -Path (Join-Path $WebsiteDir "data") -Filter "*.json" -ErrorAction SilentlyContinue
foreach ($jf in $jsonFiles) {
    $null = Get-Content $jf.FullName -Raw | ConvertFrom-Json
    Write-Host "Validated JSON: $($jf.Name)" -ForegroundColor Green
}

if ($Deploy) {
    Write-Host "`nDeploying website/ via Cloudflare Workers/Pages ($ProjectName)..." -ForegroundColor Cyan
    & wrangler deploy
    if ($LASTEXITCODE -ne 0) { throw "Cloudflare deploy failed." }
    exit 0
}

if ($Serve) {
    Write-Host "`nServing local preview at http://localhost:$Port (Ctrl+C to stop)..." -ForegroundColor Cyan
    $py = Get-Command python -ErrorAction SilentlyContinue
    if ($py) {
        & $py.Source -m http.server $Port --directory $WebsiteDir
    } else {
        & npx.cmd -y serve $WebsiteDir -l $Port
    }
}
