# The servers' start, measured alone: each platform started -Rounds times in turn, pinned to the P-cores. The time is
# taken from the process's start to the line "Scala EE Blog on ..." in its output (printed once the schema is checked,
# the administrator exists and the port listens), polled every 2 ms; then the first answer of /service/health/ready.
# Polling the port instead would measure Windows: a refused connection on loopback is retried every half second.
param(
  [string] $Platforms = 'node,jvm,native',
  [int] $Rounds = 5,
  [int] $Port = 8098,
  [Parameter(Mandatory = $true)] [string] $AdminEnv,
  [string] $Out = (Join-Path $PSScriptRoot '..\target\bench')
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
$lock = 'C:\Users\Patrick\IdeaProjects\LOADRUN.lock'
New-Item -ItemType Directory -Force $Out | Out-Null
foreach ($line in Get-Content $AdminEnv) {
  if ($line -match '^\s*(?:export\s+)?(BLOG_ADMIN_EMAIL|BLOG_ADMIN_PASSWORD)=(.*)$') {
    [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim().Trim('"').Trim("'"))
  }
}
$env:BLOG_PORT = "$Port"; $env:BLOG_PUBLIC_ORIGIN = "http://127.0.0.1:$Port"; $env:BLOG_COOKIE_SECURE = 'false'
$env:BLOG_DATABASE_POOL = '32'; $env:BLOG_WEB_ROOT = Join-Path $root 'target\app\web'
Remove-Item Env:BLOG_SMTP_HOST -ErrorAction SilentlyContinue
$javaArgs = Join-Path $root 'target\app-jvm\java.args'
$cp = Get-Content (Join-Path $root 'target\app-jvm\classpath.txt') -Raw
Set-Content $javaArgs ("-cp`n`"$($cp.Trim().Replace('\', '\\'))`"`ncom.anjunar.blog.server.ServerMain") -Encoding ascii

function Start-Server([string] $platform, [string] $log) {
  switch ($platform) {
    'node' {
      $env:BLOG_SSR_MODULE = Join-Path $root 'target\app\ssr\main.mjs'
      Start-Process node -ArgumentList '--stack-size=4096', (Join-Path $root 'target\app\server\main.mjs') -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
    'jvm' {
      Remove-Item Env:BLOG_SSR_MODULE -ErrorAction SilentlyContinue
      Start-Process java -ArgumentList "@$javaArgs" -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
    'native' {
      Remove-Item Env:BLOG_SSR_MODULE -ErrorAction SilentlyContinue
      Start-Process (Join-Path $root 'target\app-native\scala-ee-blog.exe') -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError "$log.err"
    }
  }
}

while (Test-Path $lock) { "waiting for $lock"; Start-Sleep 15 }
Set-Content $lock "Blog start times (scala-ee-blog-projekt bench), started $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')"
[System.Diagnostics.Process]::GetCurrentProcess().ProcessorAffinity = [IntPtr]0xFFFF
$client = [System.Net.Http.HttpClient]::new()
$results = @()
try {
  foreach ($round in 1..$Rounds) {
    foreach ($platform in ($Platforms -split ',')) {
      $log = Join-Path $Out "start-$platform-$round.txt"
      $watch = [System.Diagnostics.Stopwatch]::StartNew()
      $server = Start-Server $platform $log
      $null = $server.Handle
      $line = $null
      while ($watch.Elapsed.TotalSeconds -lt 60 -and -not $server.HasExited) {
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'Scala EE Blog on' -SimpleMatch -Quiet)) { $line = $watch.Elapsed.TotalMilliseconds; break }
        Start-Sleep -Milliseconds 2
      }
      if ($null -eq $line) { throw "$platform did not start; see $log" }
      $r = $client.GetAsync("http://127.0.0.1:$Port/service/health/ready").GetAwaiter().GetResult()
      $ready = $watch.Elapsed.TotalMilliseconds
      $server.Refresh()
      $row = [ordered]@{ platform = $platform; round = $round; listeningMs = [math]::Round($line, 1); readyMs = [math]::Round($ready, 1)
        status = [int]$r.StatusCode; cpuMs = [int]$server.TotalProcessorTime.TotalMilliseconds; memoryMB = [math]::Round($server.WorkingSet64 / 1MB, 1) }
      $results += [pscustomobject]$row
      "{0,-7} round {1}: line after {2,7:N1} ms, ready answered after {3,7:N1} ms, CPU {4} ms, {5} MB" -f $platform, $round, $line, $ready, $row.cpuMs, $row.memoryMB
      Stop-Process -Id $server.Id -Force
      $server.WaitForExit()
      Start-Sleep -Milliseconds 500
    }
  }
} finally {
  Remove-Item $lock -ErrorAction SilentlyContinue
}
$results | ConvertTo-Json | Set-Content (Join-Path $Out 'startup.json')
foreach ($p in ($Platforms -split ',')) {
  $xs = @($results | Where-Object platform -eq $p | Sort-Object listeningMs)
  "{0,-7} median {1,7:N1} ms to the line (min {2:N1}, max {3:N1}); CPU median {4} ms" -f $p, $xs[[int][math]::Floor($xs.Count / 2)].listeningMs, $xs[0].listeningMs, $xs[-1].listeningMs, ($xs | Sort-Object cpuMs)[[int][math]::Floor($xs.Count / 2)].cpuMs
}
