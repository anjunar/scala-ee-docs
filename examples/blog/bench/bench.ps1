# The blog on Node.js, the JVM and the native image, measured alike: each server starts pinned to the P-cores
# (logical processors 0 to 15 of the i7-14700KF), the load generator runs on the E-cores (16 to 27), both against the
# same PostgreSQL database. Per run: the time from the process's start to the first answer of /service/health/ready,
# the first request of each kind, then bench/load.mjs's rows, and the server's memory and processor time at the end.
# Every other process above half a processor during a run is logged with it.
#
#   -Order     comma-separated platforms in the order they run (node, jvm, native); a repeated name runs again
#   -Port      the server's port for the runs
#   -Warmup    seconds of warm-up per scenario; -Seconds the length of each measured stretch
#   -AdminEnv  a file with `export BLOG_ADMIN_EMAIL=...` and `export BLOG_ADMIN_PASSWORD=...`; never printed
#
# Build first: `sbt assetsRelease jvmClasspath`, then the native image (bench/native-image.ps1).
param(
  [string] $Order = 'node,jvm,native,native,jvm,node',
  [int] $Port = 8098,
  [int] $Warmup = 8,
  [int] $Seconds = 8,
  [Parameter(Mandatory = $true)] [string] $AdminEnv,
  [string] $Out = (Join-Path $PSScriptRoot '..\target\bench')
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$lock = 'C:\Users\Patrick\IdeaProjects\LOADRUN.lock'
New-Item -ItemType Directory -Force $Out | Out-Null
$foreignLog = Join-Path $Out 'foreign.txt'

foreach ($line in Get-Content $AdminEnv) {
  if ($line -match '^\s*(?:export\s+)?(BLOG_ADMIN_EMAIL|BLOG_ADMIN_PASSWORD)=(.*)$') {
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim().Trim('"').Trim("'"))
  }
}
$env:BLOG_PORT = "$Port"
$env:BLOG_PUBLIC_ORIGIN = "http://127.0.0.1:$Port"
$env:BLOG_COOKIE_SECURE = 'false'
$env:BLOG_DATABASE_POOL = '32'
$env:BLOG_WEB_ROOT = Join-Path $root 'target\app\web'
Remove-Item Env:BLOG_SMTP_HOST -ErrorAction SilentlyContinue

$javaArgs = Join-Path $root 'target\app-jvm\java.args'
$cp = Get-Content (Join-Path $root 'target\app-jvm\classpath.txt') -Raw
Set-Content $javaArgs ("-cp`n`"$($cp.Trim().Replace('\', '\\'))`"`ncom.anjunar.blog.server.ServerMain") -Encoding ascii

function Get-Tree([int[]] $roots) {
  $all = Get-CimInstance Win32_Process -Property ProcessId, ParentProcessId
  $tree = [System.Collections.Generic.HashSet[int]]::new()
  foreach ($r in $roots) { [void]$tree.Add($r) }
  do {
    $added = $false
    foreach ($p in $all) { if ($tree.Contains([int]$p.ParentProcessId) -and $tree.Add([int]$p.ProcessId)) { $added = $true } }
  } while ($added)
  ,$tree # one set, not its elements
}
function Get-Foreign([int[]] $roots) {
  $tree = Get-Tree $roots
  Get-CimInstance Win32_PerfFormattedData_PerfProc_Process -Property Name, IDProcess, PercentProcessorTime |
    Where-Object { $_.Name -ne '_Total' -and $_.Name -ne 'Idle' -and $_.PercentProcessorTime -gt 50 -and -not $tree.Contains([int]$_.IDProcess) } |
    Sort-Object PercentProcessorTime -Descending
}
function Format-Foreign($list) { ($list | ForEach-Object { "$($_.Name)($($_.IDProcess)) $($_.PercentProcessorTime)%" }) -join ', ' }

function Start-Server([string] $platform, [string] $log) {
  switch ($platform) {
    'node' {
      $env:BLOG_SSR_MODULE = Join-Path $root 'target\app\ssr\main.mjs'
      Start-Process node -ArgumentList '--stack-size=4096', (Join-Path $root 'target\app\server\main.mjs') -NoNewWindow -PassThru `
        -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
    'jvm' {
      Remove-Item Env:BLOG_SSR_MODULE -ErrorAction SilentlyContinue
      Start-Process java -ArgumentList "@$javaArgs" -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
    'native' {
      Remove-Item Env:BLOG_SSR_MODULE -ErrorAction SilentlyContinue
      Start-Process (Join-Path $root 'target\app-native\scala-ee-blog.exe') -NoNewWindow -PassThru `
        -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
  }
}

while (Test-Path $lock) { "waiting for $lock"; Start-Sleep 15 }
Set-Content $lock "Blog on all platforms (scala-ee-blog-projekt bench), started $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
$self = [System.Diagnostics.Process]::GetCurrentProcess()
$client = [System.Net.Http.HttpClient]::new()
$client.Timeout = [TimeSpan]::FromSeconds(2)
$index = 0
try {
  foreach ($platform in ($Order -split ',')) {
    $index++
    $name = "$index-$platform"
    # Quiet: three samples in a row, 3 s apart, with no other process above two processors and all below three.
    $quiet = 0; $waited = 0
    while ($quiet -lt 3 -and $waited -lt 600) {
      $f = @(Get-Foreign @($PID))
      $sum = ($f | Measure-Object PercentProcessorTime -Sum).Sum
      if (($f | Where-Object { $_.PercentProcessorTime -gt 200 }) -or $sum -gt 300) { $quiet = 0; "$(Get-Date -Format HH:mm:ss) waiting before $name`: $(Format-Foreign $f)" | Add-Content $foreignLog }
      else { $quiet++ }
      Start-Sleep 3; $waited += 3
    }
    "== $name $(Get-Date -Format HH:mm:ss)" | Tee-Object -Append $foreignLog
    $self.ProcessorAffinity = [IntPtr]0xFFFF
    $watch = [System.Diagnostics.Stopwatch]::StartNew()
    $server = Start-Server $platform (Join-Path $Out "$name.server.txt")
    $null = $server.Handle
    $ready = $null
    while ($watch.Elapsed.TotalSeconds -lt 120 -and -not $server.HasExited) {
      try {
        $r = $client.GetAsync("http://127.0.0.1:$Port/service/health/ready").GetAwaiter().GetResult()
        if ([int]$r.StatusCode -eq 200) { $ready = $watch.Elapsed.TotalMilliseconds; break }
      } catch { }
      Start-Sleep -Milliseconds 10
    }
    if ($null -eq $ready) { throw "$name did not become ready; see $Out\$name.server.txt" }
    "   ready after $([int]$ready) ms"
    $server.Refresh()
    $startMemory = $server.WorkingSet64
    $startCpu = $server.TotalProcessorTime.TotalMilliseconds
    $self.ProcessorAffinity = [IntPtr]0xFFF0000
    $json = Join-Path $Out "$name.json"
    $load = Start-Process node -ArgumentList (Join-Path $PSScriptRoot 'load.mjs'), "http://127.0.0.1:$Port", $json, $Warmup, $Seconds `
      -NoNewWindow -PassThru -RedirectStandardOutput (Join-Path $Out "$name.load.txt") -RedirectStandardError (Join-Path $Out "$name.load.err")
    $null = $load.Handle
    while (-not $load.HasExited) {
      Start-Sleep 5
      $f = @(Get-Foreign @($PID, $server.Id, $load.Id))
      if ($f.Count -gt 0) { "$(Get-Date -Format HH:mm:ss) $name`: $(Format-Foreign $f)" | Add-Content $foreignLog }
    }
    $load.WaitForExit()
    $server.Refresh()
    $summary = [ordered]@{
      platform = $platform; readyMs = $ready; memoryAfterStartMB = [math]::Round($startMemory / 1MB, 1)
      memoryAfterLoadMB = [math]::Round($server.WorkingSet64 / 1MB, 1); peakMemoryMB = [math]::Round($server.PeakWorkingSet64 / 1MB, 1)
      startCpuMs = [int]$startCpu; totalCpuMs = [int]$server.TotalProcessorTime.TotalMilliseconds; loadExit = $load.ExitCode
    }
    $summary | ConvertTo-Json | Set-Content (Join-Path $Out "$name.server.json")
    Get-Content (Join-Path $Out "$name.load.txt")
    "   memory $($summary.memoryAfterStartMB) MB after start, $($summary.memoryAfterLoadMB) MB after load, peak $($summary.peakMemoryMB) MB; CPU $($summary.totalCpuMs) ms"
    Stop-Process -Id $server.Id -Force
    $server.WaitForExit()
    $self.ProcessorAffinity = [IntPtr]0xFFFF
  }
} finally {
  Remove-Item $lock -ErrorAction SilentlyContinue
}
