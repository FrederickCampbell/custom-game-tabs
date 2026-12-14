# External diagnostics only. No game input or plugin configuration is modified.
param(
    [Parameter(Mandatory=$true)][int]$ClientPid,
    [Parameter(Mandatory=$true)][ValidatePattern('^[A-Za-z0-9_-]+$')][string]$Label,
    [ValidateRange(30,3600)][int]$Seconds=120,
    [string]$OutputDirectory=(Join-Path $HOME 'Documents\CGT-Performance'),
    [string]$Jcmd='jcmd.exe'
)
$ErrorActionPreference='Stop'
if (Get-Variable PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue) { $PSNativeCommandUseErrorActionPreference=$false }
$null=Get-Command $Jcmd -ErrorAction Stop
$dir=Join-Path $OutputDirectory ($Label+'-'+(Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Path $dir -Force | Out-Null
function Invoke-JcmdChecked {
    $result=& $Jcmd @args 2>&1
    if ($LASTEXITCODE -ne 0) { throw "jcmd failed: $result" }
    $result
}
$process=Get-Process -Id $ClientPid -ErrorAction Stop
Invoke-JcmdChecked $ClientPid VM.version | Set-Content (Join-Path $dir 'java-version.txt')
Invoke-JcmdChecked $ClientPid GC.heap_info | Set-Content (Join-Path $dir 'heap-before.txt')
$name='CGT'+[guid]::NewGuid().ToString('N')
$recording=Join-Path $dir 'client.jfr'
$started=$false
try {
    Invoke-JcmdChecked $ClientPid JFR.start "name=$name" settings=profile | Set-Content (Join-Path $dir 'jfr-start.txt')
    $started=$true
    $cpuStart=(Get-Process -Id $ClientPid).TotalProcessorTime.TotalSeconds
    $timer=[Diagnostics.Stopwatch]::StartNew()
    $samples=New-Object 'System.Collections.Generic.List[object]'
    while ($timer.Elapsed.TotalSeconds -lt $Seconds) {
        $p=Get-Process -Id $ClientPid -ErrorAction Stop
        $samples.Add([pscustomobject]@{elapsed_s=$timer.Elapsed.TotalSeconds;cpu_s=$p.TotalProcessorTime.TotalSeconds-$cpuStart;working_set_bytes=$p.WorkingSet64;private_bytes=$p.PrivateMemorySize64})
        Start-Sleep -Seconds 1
    }
    $samples | Export-Csv -NoTypeInformation (Join-Path $dir 'process-samples.csv')
} finally {
    if ($started) { Invoke-JcmdChecked $ClientPid JFR.stop "name=$name" "filename=`"$recording`"" | Set-Content (Join-Path $dir 'jfr-stop.txt') }
}
Invoke-JcmdChecked $ClientPid GC.heap_info | Set-Content (Join-Path $dir 'heap-after.txt')
Write-Host "Capture saved: $dir"
