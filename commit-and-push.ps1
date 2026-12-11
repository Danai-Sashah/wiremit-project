# Commits the project in logical steps and pushes it, using whatever git account
# is configured / logged in on this machine.
#
# Usage (Windows PowerShell), from the project folder:
#   powershell -ExecutionPolicy Bypass -File .\commit-and-push.ps1
#   powershell -ExecutionPolicy Bypass -File .\commit-and-push.ps1 https://github.com/<you>/<repo>.git
param([string]$RemoteUrl = "")

$ErrorActionPreference = "Stop"
Set-Location -Path $PSScriptRoot

function Die($msg) { Write-Host "ERROR: $msg" -ForegroundColor Red; exit 1 }
function Git { & git @args; if ($LASTEXITCODE -ne 0) { Die "git $args failed" } }

& git rev-parse --is-inside-work-tree *> $null
if ($LASTEXITCODE -ne 0) { Die "This folder is not a git repository." }

# ---- 1. Who will the commits be from? ----
$name = (& git config user.name)
$email = (& git config user.email)
if (-not $name -or -not $email) {
  Die "No git identity set. Run:`n  git config --global user.name  `"Your Full Name`"`n  git config --global user.email `"you@example.com`""
}
Write-Host "Commits will be made as: $name <$email>"
$answer = Read-Host "Continue? [y/N]"
if ($answer -notmatch '^[yY]') { Write-Host "Stopped. Nothing was changed."; exit 1 }

# ---- 2. Remote ----
if ($RemoteUrl) {
  & git remote get-url origin *> $null
  if ($LASTEXITCODE -eq 0) { Git remote set-url origin $RemoteUrl } else { Git remote add origin $RemoteUrl }
}
& git remote get-url origin *> $null
if ($LASTEXITCODE -ne 0) { Die "No 'origin' remote. Run: .\commit-and-push.ps1 https://github.com/<you>/<repo>.git" }
Write-Host "Pushing to: $(& git remote get-url origin)"

# ---- 3. Keep local-only files out of git (.git/info/exclude is never pushed) ----
$exclude = ".git/info/exclude"
if (-not (Test-Path $exclude)) { New-Item -ItemType File -Path $exclude -Force | Out-Null }
$existing = Get-Content $exclude -ErrorAction SilentlyContinue
foreach ($p in @("commit-and-push.sh", "commit-and-push.ps1", ".claude/")) {
  if ($existing -notcontains $p) { Add-Content -Path $exclude -Value $p }
}
& git rm -r -q --cached --ignore-unmatch .claude commit-and-push.sh commit-and-push.ps1 *> $null

# ---- 4. Commit in logical steps ----
Git reset -q   # unstage everything (your files are not touched), then stage group by group

function Commit-Group([string]$msg, [string[]]$paths) {
  foreach ($p in $paths) {
    if (& git status --porcelain -- $p) { Git add -A -- $p }
  }
  & git diff --cached --quiet
  if ($LASTEXITCODE -ne 0) {
    Git commit -q -m $msg
    Write-Host "  committed: $msg"
  }
}

Write-Host "Creating commits..."
Commit-Group "Move the API into a backend/ folder" @(
  ".gitignore", ".gitattributes", ".mvn", "mvnw", "mvnw.cmd", "pom.xml",
  "backend/.gitattributes", "backend/.mvn", "backend/mvnw", "backend/mvnw.cmd", "backend/pom.xml")

Commit-Group "Task 1: database schema, sample data and queries" @("db", "docker", "src/main/resources")

Commit-Group "Task 2: fix the fee calculation and add unit tests" @(
  "backend/src/main/java/com/wiremit/transfers/service/FeeCalculator.java",
  "backend/src/test/java/com/wiremit/transfers/service",
  "src/main/java/service/FeeCalculator.java", "src/test/java/com/wiremit/transfers/service")

Commit-Group "Task 3: transfers API with validation, error handling, Swagger docs and tests" @("backend/src", "src")

Commit-Group "Task 4: Dockerfile, docker-compose, env config and CI pipeline" @(
  "backend/Dockerfile", "backend/.dockerignore", "Dockerfile", "docker-compose.yml", ".env.example", ".github", "scripts")

Commit-Group "Web page to create, view and cancel transfers" @("frontend")

Commit-Group "README: how to run, test, design decisions and next steps" @("README.md")

Git add -A
& git diff --cached --quiet
if ($LASTEXITCODE -ne 0) { Git commit -q -m "Tidy up"; Write-Host "  committed: Tidy up" }

# ---- 5. Safety check: nothing private was committed ----
$bad = & git ls-files | Where-Object { $_ -match '(^|/)\.env$|^docs/|^\.claude/|^commit-and-push\.(sh|ps1)$' }
if ($bad) { Die "A private file is tracked: $bad. Not pushing." }

# ---- 6. Push ----
$branch = (& git rev-parse --abbrev-ref HEAD)
Write-Host "Pushing branch '$branch'..."
Git push -u origin $branch

Write-Host ""
Write-Host "Done. Recent commits:"
& git log --oneline -n 10
