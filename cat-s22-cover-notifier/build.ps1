param(
    [switch]$NoInstall
)
$ErrorActionPreference = "Stop"
$projDir  = $PSScriptRoot
$buildDir = "$projDir\build"

# Auto-detect JDK
if (-not $env:JAVA_HOME) {
    $javacCmd = Get-Command javac -ErrorAction SilentlyContinue
    if ($javacCmd) {
        $env:JAVA_HOME = Split-Path (Split-Path $javacCmd.Source -Parent) -Parent
    } else {
        throw "JAVA_HOME is not set and 'javac' was not found on PATH. Install JDK 11 or 17."
    }
}
$javac = Join-Path $env:JAVA_HOME "bin\javac.exe"
$java  = Join-Path $env:JAVA_HOME "bin\java.exe"
$jar   = Join-Path $env:JAVA_HOME "bin\jar.exe"
$keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe"

# Auto-detect Android SDK
$sdkDir = $env:ANDROID_HOME
if (-not $sdkDir) { $sdkDir = $env:ANDROID_SDK_ROOT }
if (-not $sdkDir -and (Test-Path "$env:LOCALAPPDATA\Android\Sdk")) { $sdkDir = "$env:LOCALAPPDATA\Android\Sdk" }
if (-not $sdkDir -or -not (Test-Path $sdkDir)) {
    throw "Android SDK not found. Set ANDROID_HOME to your Android SDK directory (requires platforms/android-30 and build-tools/30.0.3)."
}

$bt = Get-ChildItem "$sdkDir\build-tools" -Directory | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
$androidJar = "$sdkDir\platforms\android-30\android.jar"
if (-not (Test-Path $androidJar)) {
    throw "Missing $androidJar. Install Android SDK Platform 30 (API 30)."
}

if (Test-Path $buildDir) { Remove-Item $buildDir -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$buildDir\gen", "$buildDir\classes", "$buildDir\dex" | Out-Null

Write-Host "[1/6] Compiling resources (aapt2)..."
& "$bt\aapt2.exe" compile --dir "$projDir\res" -o "$buildDir\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] Linking APK & assets..."
& "$bt\aapt2.exe" link -I $androidJar --manifest "$projDir\AndroidManifest.xml" "$buildDir\res.zip" -A "$projDir\assets" --java "$buildDir\gen" -o "$buildDir\unsigned.apk" --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] Compiling Java 8 sources..."
$javaFiles = @(Get-ChildItem "$projDir\src","$buildDir\gen" -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName)
& $javac --release 8 -encoding UTF-8 -cp $androidJar -d "$buildDir\classes" $javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] Converting bytecode to DEX (d8)..."
$classFiles = @(Get-ChildItem "$buildDir\classes" -Filter "*.class" -Recurse | Select-Object -ExpandProperty FullName)
& $java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $androidJar --min-api 26 --output "$buildDir\dex" $classFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] Packaging & zipalign..."
Push-Location "$buildDir\dex"
& $jar uf "$buildDir\unsigned.apk" "classes.dex"
$jarCode = $LASTEXITCODE
Pop-Location
if ($jarCode -ne 0) { throw "jar uf failed" }

& "$bt\zipalign.exe" -f 4 "$buildDir\unsigned.apk" "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "[6/6] Signing APK..."
$ks = "$projDir\debug.keystore"
if (-not (Test-Path $ks)) {
    & $keytool -genkeypair -keystore $ks -storepass android -alias debugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=CatS22FrontScreenMenu,O=Local,C=US"
}

$outApk = "$buildDir\CatS22FrontScreenMenu.apk"
& $java -jar "$bt\lib\apksigner.jar" sign --ks $ks --ks-pass pass:android --key-pass pass:android --out $outApk "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "APK_BUILT: $outApk ($((Get-Item $outApk).Length) bytes)"
if (-not $NoInstall) {
    adb install -r $outApk
}
