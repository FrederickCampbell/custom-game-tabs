# Validation-first installer for the 2.4 RC15 performance candidate.
param([string]$PluginRoot = 'C:\_Hub\Projects\Gaming\OSRS\RuneLite\Plugins', [switch]$ValidateOnly)
$ErrorActionPreference = 'Stop'
if (Get-Variable PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue) { $PSNativeCommandUseErrorActionPreference = $false }
$expected = '2.4.0-rc15'
$stamp = (Get-Date -Format 'yyyyMMdd-HHmmss-fff') + '-' + ([guid]::NewGuid().ToString('N').Substring(0,8))
$src = $PSScriptRoot
$stage = Join-Path ([IO.Path]::GetTempPath()) "CGT-validation-$stamp"
$promote = Join-Path $PluginRoot "CGT-promote-$stamp"
$archive = Join-Path $PluginRoot '_Archive'
$archived = $false
$installed = $false
function Copy-Tree([string]$From,[string]$To) {
    & robocopy $From $To /E /XJ /XD build .gradle .git /R:2 /W:1 /NFL /NDL /NJH /NJS /NP
    if ($LASTEXITCODE -ge 8) { throw "Copy failed ($LASTEXITCODE): $From" }
}
function Verify-Candidate([string]$Directory) {
    $root = [IO.Path]::GetFullPath($Directory).TrimEnd('\') + '\'
    $metadata = Get-Content -LiteralPath (Join-Path $Directory 'runelite-plugin.properties')
    foreach ($entry in @("version=$expected", 'displayName=Custom Game Tabs', 'plugins=com.freddy.customgametabs.CustomGameTabsPlugin')) {
        if ($metadata -notcontains $entry) { throw "Missing expected metadata: $entry" }
    }
    if ((Get-Content -Raw -LiteralPath (Join-Path $Directory 'settings.gradle')) -notmatch "rootProject\.name\s*=\s*'custom-game-tabs'") { throw 'Unexpected Gradle project identity.' }
    if ((Get-Content -Raw -LiteralPath (Join-Path $Directory 'build.gradle')) -notmatch "version\s*=\s*'2\.4\.0-rc15'") { throw 'Unexpected Gradle project version.' }
    $lines = @(Get-Content -LiteralPath (Join-Path $Directory 'SOURCE-SHA256.txt'))
    if ($lines.Count -lt 20) { throw 'Incomplete candidate manifest.' }
    foreach ($line in $lines) {
        if ($line -notmatch '^([0-9a-fA-F]{64})  (.+)$') { throw 'Malformed source manifest.' }
        $hash = $Matches[1]; $relative = $Matches[2]
        $file = [IO.Path]::GetFullPath((Join-Path $Directory $relative))
        if (!$file.StartsWith($root,[StringComparison]::OrdinalIgnoreCase)) { throw 'Unsafe manifest path.' }
        if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing candidate file: $relative" }
        if ((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash -ne $hash) { throw "Hash mismatch: $relative" }
    }
}
try {
    if (!(Test-Path -LiteralPath $PluginRoot -PathType Container)) { throw "Plugin root not found: $PluginRoot" }
    $projects = @(@('Custom-Game-Tabs','Custom Game Tabs') | ForEach-Object { Join-Path $PluginRoot $_ } | Where-Object { Test-Path -LiteralPath $_ })
    if ($projects.Count -gt 1) { throw 'Both possible project directories exist; resolve ambiguity before installing.' }
    $live = if ($projects.Count -eq 1) { $projects[0] } else { Join-Path $PluginRoot 'Custom-Game-Tabs' }
    $backup = Join-Path $archive ((Split-Path $live -Leaf) + "-backup-$stamp")
    Verify-Candidate $src
    $obsolete = @()
    # Known experimental sources are removed only from staging. The complete live tree is archived.
    $knownObsolete = @{}
    foreach ($line in Get-Content -LiteralPath (Join-Path $src 'OBSOLETE-SHA256.txt')) {
        if ($line -notmatch '^([0-9a-fA-F]{64})  (src/.+)$') { throw 'Malformed obsolete source manifest.' }
        $hash = $Matches[1]; $relative = $Matches[2].Replace('/', '\')
        if (!$knownObsolete.ContainsKey($relative)) { $knownObsolete[$relative] = @() }
        $knownObsolete[$relative] += $hash
    }
    if (Test-Path -LiteralPath $live) {
        if ((Get-Item -LiteralPath $live).Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'Existing project is a junction or symlink; use manual installation.' }
        if (Test-Path -LiteralPath (Join-Path $live '.git') -PathType Leaf) { throw 'Existing Git worktree uses a .git file; use manual installation.' }
        if (Test-Path -LiteralPath (Join-Path $live '.git\index.lock')) { throw 'Existing Git index is locked. Close active Git operations.' }
        # Keep local unrelated files, but reject stale Java sources rather than compiling a hybrid.
        $oldSrc = Join-Path $live 'src'
        if (Test-Path -LiteralPath $oldSrc) {
            foreach ($file in Get-ChildItem -LiteralPath $oldSrc -Recurse -File) {
                $rel = $file.FullName.Substring($live.Length).TrimStart('\')
                if (!(Test-Path -LiteralPath (Join-Path $src $rel) -PathType Leaf)) {
                    if ($knownObsolete.ContainsKey($rel) -and $knownObsolete[$rel] -contains (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash) { $obsolete += $rel }
                    elseif ($file.Extension -eq '.java' -or $knownObsolete.ContainsKey($rel)) { throw "Unrecognized or modified local source: $rel. Review manually; nothing changed." }
                }
            }
        }
        Copy-Tree $live $stage
        foreach ($rel in $obsolete) { Remove-Item -LiteralPath (Join-Path $stage $rel) -Force }
    }
    # Force the candidate files over any same-name old files, regardless of timestamps.
    & robocopy $src $stage /E /XJ /IS /IT /XD build .gradle .git /R:2 /W:1 /NFL /NDL /NJH /NJS /NP
    if ($LASTEXITCODE -ge 8) { throw 'Candidate staging failed.' }
    Verify-Candidate $stage
    Write-Host "Validating $expected in $stage" -ForegroundColor Cyan
    Push-Location $stage
    try {
        & .\gradlew.bat --no-daemon --console=plain clean test build
        if ($LASTEXITCODE -ne 0) { throw "Gradle validation failed ($LASTEXITCODE). Existing source untouched." }
    } finally { Pop-Location }
    Verify-Candidate $stage
    if ($ValidateOnly) { Write-Host "VALIDATION PASSED. No installation performed. Staging: $stage" -ForegroundColor Green; exit 0 }
    Write-Host 'Tests/build passed; preparing validated source.' -ForegroundColor Green
    New-Item -ItemType Directory -Path $archive -Force | Out-Null
    Copy-Tree $stage $promote
    Verify-Candidate $promote
    if (Test-Path -LiteralPath (Join-Path $live '.git') -PathType Container) {
        & robocopy (Join-Path $live '.git') (Join-Path $promote '.git') /E /XJ /R:2 /W:1 /NFL /NDL /NJH /NJS /NP
        if ($LASTEXITCODE -ge 8) { throw 'Could not preserve Git metadata.' }
    }
    if (Test-Path -LiteralPath $live) { Move-Item -LiteralPath $live -Destination $backup; $archived = $true }
    Move-Item -LiteralPath $promote -Destination $live
    $installed = $true
    Write-Host "VALIDATED AND INSTALLED: $expected (validation candidate)" -ForegroundColor Green
    Write-Host "Source: $live"
    if ($archived) { Write-Host "Backup: $backup" }
    Write-Host 'Open Dev Manager > Refresh > Custom Game Tabs > Build / Launch.'
    Write-Host 'No live acceptance implied. Follow docs/RC15_PERFORMANCE_AUDIT.md.'
    exit 0
} catch {
    if ($archived -and !$installed -and !(Test-Path -LiteralPath $live)) {
        try { Move-Item -LiteralPath $backup -Destination $live } catch { Write-Host "Restore failed: manually recover from $backup" -ForegroundColor Red }
    }
    Write-Host "FAILED: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host "Candidate: $src; validation staging: $stage; promotion staging: $promote"
    exit 1
}
