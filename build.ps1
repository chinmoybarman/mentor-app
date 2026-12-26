# Builds Mentor.apk without Gradle. Needs JDK 17+ and an Android SDK.
param(
    [Parameter(Mandatory)][string]$Jdk,
    [Parameter(Mandatory)][string]$Sdk
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$bt = (Get-ChildItem "$Sdk\build-tools" | Sort-Object Name | Select-Object -Last 1).FullName
$jar = "$Sdk\platforms\android-34\android.jar"
$env:JAVA_HOME = $Jdk
$env:Path = "$Jdk\bin;$env:Path"

function Invoke-Step($exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "$exe failed" }
}

if (Test-Path build) { Remove-Item -Recurse -Force build }
New-Item -ItemType Directory -Force build\gen, build\classes, build\dex | Out-Null

Invoke-Step "$bt\aapt2.exe" compile --dir res -o build\res.zip
Invoke-Step "$bt\aapt2.exe" link -o build\base.apk -I $jar --manifest AndroidManifest.xml --java build\gen build\res.zip
$sources = @(Get-ChildItem src, build\gen -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-Step "$Jdk\bin\javac.exe" -encoding UTF-8 -source 11 -target 11 -classpath $jar -d build\classes @sources
Invoke-Step "$Jdk\bin\jar.exe" cf build\classes.jar -C build\classes .
Invoke-Step "$bt\d8.bat" --release --min-api 29 --lib $jar --output build\dex build\classes.jar
Invoke-Step "$Jdk\bin\jar.exe" uf build\base.apk -C build\dex classes.dex
Invoke-Step "$bt\zipalign.exe" -f 4 build\base.apk build\aligned.apk

# Local debug key, for sideloading to your own phone only.
if (-not (Test-Path debug.keystore)) {
    Invoke-Step "$Jdk\bin\keytool.exe" -genkeypair -keystore debug.keystore -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Debug"
}
Invoke-Step "$bt\apksigner.bat" sign --ks debug.keystore --ks-pass pass:android --out Mentor.apk build\aligned.apk
Invoke-Step "$bt\apksigner.bat" verify Mentor.apk
"Built $PSScriptRoot\Mentor.apk"
