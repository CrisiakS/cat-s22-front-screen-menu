$ErrorActionPreference = "Continue"
$toolsDir = "C:\Users\PiotrPC\.gemini\antigravity\scratch\android-build-tools"
$projDir  = "C:\Users\PiotrPC\.gemini\antigravity\scratch\cat-s22-cover-notifier"
$buildDir = "$projDir\build"

$env:JAVA_HOME = "$toolsDir\jdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

$bt = "$toolsDir\sdk\build-tools\30.0.3"
$androidJar = "$toolsDir\sdk\platforms\android-30\android.jar"

if (Test-Path $buildDir) { Remove-Item $buildDir -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$buildDir\gen", "$buildDir\classes", "$buildDir\dex" | Out-Null

& "$bt\aapt2.exe" compile --dir "$projDir\res" -o "$buildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

& "$bt\aapt2.exe" link -I $androidJar --manifest "$projDir\AndroidManifest.xml" "$buildDir\res.zip" -A "$projDir\assets" --java "$buildDir\gen" -o "$buildDir\unsigned.apk" --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

$javaFiles = @(Get-ChildItem "$projDir\src","$buildDir\gen" -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName)
& "$env:JAVA_HOME\bin\javac.exe" --release 8 -encoding UTF-8 -cp $androidJar -d "$buildDir\classes" $javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

& "$env:JAVA_HOME\bin\jar.exe" cf "$buildDir\classes.jar" -C "$buildDir\classes" .
if ($LASTEXITCODE -ne 0) { throw "jar cf classes.jar failed" }
& "$env:JAVA_HOME\bin\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $androidJar --min-api 26 --output "$buildDir\dex" "$buildDir\classes.jar"
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Push-Location "$buildDir\dex"
& "$env:JAVA_HOME\bin\jar.exe" uf "$buildDir\unsigned.apk" "classes.dex"
$jarCode = $LASTEXITCODE
Pop-Location
if ($jarCode -ne 0) { throw "jar uf failed" }

& "$bt\zipalign.exe" -f 4 "$buildDir\unsigned.apk" "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$ks = "$projDir\debug.keystore"
if (-not (Test-Path $ks)) {
  & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $ks -storepass android -alias debugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=CatS22CoverNotifier,O=Local,C=PL"
}

$outApk = "$buildDir\cover-notifier.apk"
& "$env:JAVA_HOME\bin\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $ks --ks-pass pass:android --key-pass pass:android --out $outApk "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }
& "$env:JAVA_HOME\bin\java.exe" -jar "$bt\lib\apksigner.jar" verify $outApk
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }
Write-Output "APK_BUILT: $outApk ($((Get-Item $outApk).Length) bytes)"

adb shell am force-stop com.cats22.covernotifier 2>$null
adb push $outApk /data/local/tmp/c22.apk
adb shell pm install -r /data/local/tmp/c22.apk
adb shell rm -f /data/local/tmp/c22.apk
