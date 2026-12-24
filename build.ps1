<#
Builds CablePrint.apk without Gradle. Works in Windows PowerShell and in PowerShell 7 on Linux and macOS.
Needs an Android SDK with platforms;android-35 and build-tools, plus a Java 17 JDK.

  ./build.ps1                                   test build, signed with a throwaway key
  ./build.ps1 -Keystore my.keystore -Alias me   release build (password from CABLEPRINT_KEY_PASS)
  ./build.ps1 -PhoneTest                        also builds PhoneTest.apk, the helper for tests/phone_test.py
#>
param([string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { $env:ANDROID_SDK_ROOT }), [string]$Java = $env:JAVA_HOME, [string]$Keystore, [string]$Alias = 'debug', [switch]$PhoneTest)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot; $o = Join-Path $root 'build'; $exe = if ($env:OS -eq 'Windows_NT') { '.exe' } else { '' }
function Assert-Ok($what) { if ($LASTEXITCODE) { throw "$what failed ($LASTEXITCODE)" } }
if (-not $Sdk -or -not (Test-Path "$Sdk/platforms")) { throw 'Android SDK not found. Set ANDROID_HOME or pass -Sdk.' }
$jar = "$Sdk/platforms/android-35/android.jar"; if (-not (Test-Path $jar)) { throw 'Install platforms;android-35 with sdkmanager.' }
$bt = Get-ChildItem "$Sdk/build-tools" -Directory | Where-Object { Test-Path "$($_.FullName)/aapt2$exe" } | Sort-Object { [version]($_.Name -replace '[^\d.].*$', '') } | Select-Object -Last 1
if (-not $bt) { throw 'Install build-tools with sdkmanager.' }; $bt = $bt.FullName
$jb = if ($Java) { "$Java/bin/" } else { '' }

if (Test-Path $o) { Remove-Item $o -Recurse -Force }
New-Item -ItemType Directory -Force "$o/gen", "$o/classes", "$o/dex" | Out-Null
& "$bt/aapt2$exe" compile --dir "$root/res" -o "$o/res.zip"; Assert-Ok 'aapt2 compile'
& "$bt/aapt2$exe" link -I $jar --manifest "$root/AndroidManifest.xml" --java "$o/gen" -o "$o/base.apk" "$o/res.zip"; Assert-Ok 'aapt2 link'
$src = @(Get-ChildItem "$root/src", "$o/gen" -Recurse -Filter *.java | ForEach-Object FullName)
& "${jb}javac" -nowarn -XDsuppressNotes -encoding UTF-8 -source 11 -target 11 -classpath $jar -d "$o/classes" $src; Assert-Ok 'javac'
$cls = @(Get-ChildItem "$o/classes" -Recurse -Filter *.class | ForEach-Object FullName)
& "${jb}java" -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 29 --lib $jar --output "$o/dex" $cls; Assert-Ok 'd8'
Add-Type -AssemblyName System.IO.Compression; Add-Type -AssemblyName System.IO.Compression.FileSystem
function Add-Code($apk, $dex) {
    $z = [IO.Compression.ZipFile]::Open($apk, 'Update'); [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z, $dex, 'classes.dex'); $z.Dispose()
    & "$bt/zipalign$exe" -f -p 4 $apk "$apk.aligned"; Assert-Ok 'zipalign'
}
Add-Code "$o/base.apk" "$o/dex/classes.dex"
if ($PhoneTest) {
    New-Item -ItemType Directory -Force "$o/ptest", "$o/ptestdex" | Out-Null
    & "$bt/aapt2$exe" link -I $jar --manifest "$root/tests/phone/AndroidManifest.xml" -o "$o/ptest.apk"; Assert-Ok 'aapt2 link for the phone test'
    & "${jb}javac" -nowarn -XDsuppressNotes -encoding UTF-8 -source 11 -target 11 -classpath "$jar$([IO.Path]::PathSeparator)$o/classes" -d "$o/ptest" "$root/tests/phone/OnPhone.java"; Assert-Ok 'javac for the phone test'
    & "${jb}java" -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 29 --lib $jar --classpath "$o/classes" --output "$o/ptestdex" @(Get-ChildItem "$o/ptest" -Recurse -Filter *.class | ForEach-Object FullName); Assert-Ok 'd8 for the phone test'
    Add-Code "$o/ptest.apk" "$o/ptestdex/classes.dex"
}

$pass = $env:CABLEPRINT_KEY_PASS
if (-not $Keystore) {
    $Keystore = "$o/throwaway.keystore"; $Alias = 'debug'; $pass = 'android'
    $ErrorActionPreference = 'Continue'     # keytool writes ordinary messages to the error stream
    & "${jb}keytool" -genkeypair -keystore $Keystore -storepass $pass -keypass $pass -alias $Alias -keyalg RSA -keysize 2048 -validity 10000 -dname CN=CablePrintTest *> "$o/keytool.txt"
    $ErrorActionPreference = 'Stop'; if (-not (Test-Path $Keystore)) { throw 'keytool failed' }
}
$env:CP_PASS = $pass
function Add-Signature($from, $to) { & "${jb}java" -jar "$bt/lib/apksigner.jar" sign --ks $Keystore --ks-key-alias $Alias --ks-pass env:CP_PASS --out $to $from; Assert-Ok 'apksigner' }
try { Add-Signature "$o/base.apk.aligned" "$o/CablePrint.apk"; if ($PhoneTest) { Add-Signature "$o/ptest.apk.aligned" "$o/PhoneTest.apk" } } finally { Remove-Item Env:CP_PASS -ErrorAction SilentlyContinue }
& "${jb}java" -jar "$bt/lib/apksigner.jar" verify "$o/CablePrint.apk"; Assert-Ok 'verify'
"Built build/CablePrint.apk, $([int]((Get-Item "$o/CablePrint.apk").Length / 1KB)) KB, signed with $(Split-Path $Keystore -Leaf)"