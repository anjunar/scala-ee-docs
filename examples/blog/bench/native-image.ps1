# The JVM server as a GraalVM native image: target/app-native/scala-ee-blog.exe. Needs `sbt jvmClasspath` first and
# GraalVM's native-image (its JDK on PATH, or -GraalHome). The build takes about a minute and up to 7 GB of memory.
# While IdeaProjects\LOADRUN.lock exists (a load run on the P-cores), it builds on the E-cores only.
param(
  [string] $GraalHome = 'D:\Development\graalvm-25.3.4.1+1.1',
  [string[]] $Extra = @()
)
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..')
if (Test-Path 'C:\Users\Patrick\IdeaProjects\LOADRUN.lock') {
  [System.Diagnostics.Process]::GetCurrentProcess().ProcessorAffinity = [IntPtr]0xFFF0000
}
$out = Join-Path $root 'target\app-native'
New-Item -ItemType Directory -Force $out | Out-Null
$cp = (Get-Content (Join-Path $root 'target\app-jvm\classpath.txt') -Raw).Trim()
$lines = @('-J-Xmx7g', '-cp', "`"$($cp.Replace('\', '\\'))`"", 'com.anjunar.blog.server.ServerMain', '-o', "`"$($out.Replace('\', '\\'))\\scala-ee-blog`"") + $Extra
Set-Content (Join-Path $out 'native-image.args') ($lines -join "`n") -Encoding ascii
$watch = [System.Diagnostics.Stopwatch]::StartNew()
& (Join-Path $GraalHome 'bin\native-image.cmd') "@$(Join-Path $out 'native-image.args')" *> (Join-Path $out 'build.txt')
$code = $LASTEXITCODE
"exit $code after $([int]$watch.Elapsed.TotalSeconds) s" | Tee-Object -Append (Join-Path $out 'build.txt')
exit $code
