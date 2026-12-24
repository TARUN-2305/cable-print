# Checks the scanner, printer, PDF and straightening code on a computer. No phone or printer needed.
param([string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }), [string]$Java = $env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot; $o = Join-Path $root 'build/tests'; $jb = if ($Java) { "$Java/bin/" } else { '' }; $jar = "$Sdk/platforms/android-35/android.jar"
New-Item -ItemType Directory -Force $o | Out-Null
$src = @('Jbig', 'Xqx', 'Tone', 'Auto', 'Http', 'Ledm', 'Jpeg', 'Startup' | ForEach-Object { "$root/src/home/cableprint/$_.java" }) + @(Get-ChildItem "$PSScriptRoot/java" -Recurse -Filter *.java | ForEach-Object FullName)
& "${jb}javac" -nowarn -XDsuppressNotes -encoding UTF-8 -cp $jar -d $o $src; if ($LASTEXITCODE) { throw 'javac failed' }
& "${jb}java" '-Djava.awt.headless=true' -cp $o home.cableprint.AllTests "$PSScriptRoot/data" $o
exit $LASTEXITCODE