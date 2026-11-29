# Build Zen Home without Gradle.  Usage: .\build.ps1 -Tools <folder containing jdk, bt, pf>
param([Parameter(Mandatory)][string]$Tools)
$ErrorActionPreference = 'Continue'
$here = $PSScriptRoot
$java = (Get-ChildItem "$Tools\jdk" -Directory | Select-Object -First 1).FullName + '\bin'
$bt   = (Get-ChildItem "$Tools\bt"  -Directory | Select-Object -First 1).FullName
$jar  = (Get-ChildItem "$Tools\pf" -Recurse -Filter android.jar | Select-Object -First 1).FullName
$out  = "$here\build"
Remove-Item -Recurse -Force $out -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force "$out\classes", "$out\dex", "$out\gen" | Out-Null

# 1. Resources + manifest -> base APK + R.java
& "$bt\aapt2.exe" compile --dir "$here\res" -o "$out\res.zip"
if ($LASTEXITCODE) { throw 'aapt2 compile failed' }
& "$bt\aapt2.exe" link -o "$out\base.apk" -I $jar --manifest "$here\AndroidManifest.xml" `
    --min-sdk-version 28 --target-sdk-version 34 --java "$out\gen" "$out\res.zip"
if ($LASTEXITCODE) { throw 'aapt2 link failed' }

# 2. Java -> .class -> classes.dex
$src = @((Get-ChildItem "$here\src" -Recurse -Filter *.java).FullName) + @((Get-ChildItem "$out\gen" -Recurse -Filter *.java).FullName)
& "$java\javac.exe" --release 8 -nowarn -encoding UTF-8 -classpath $jar -d "$out\classes" $src
if ($LASTEXITCODE) { throw 'javac failed' }
$env:JAVA_HOME = Split-Path $java
$env:PATH = "$java;$env:PATH"
# toutes les classes dans un .jar (évite une ligne de commande trop longue sous Windows)
& "$java\jar.exe" cf "$out\classes.jar" -C "$out\classes" .
& "$bt\d8.bat" --release --min-api 28 --lib $jar --output "$out\dex" "$out\classes.jar"
if ($LASTEXITCODE) { throw 'd8 failed' }

# 3. Add classes.dex, align, sign
Copy-Item "$out\base.apk" "$out\unsigned.apk"
Push-Location "$out\dex"; & "$java\jar.exe" uf "$out\unsigned.apk" classes.dex; Pop-Location
& "$bt\zipalign.exe" -f -p 4 "$out\unsigned.apk" "$out\aligned.apk"
# Clé de signature : hors dépôt git (voir .gitignore). Mot de passe dans la variable ZEN_KS_PASS.
$ks = if ($env:ZEN_KEYSTORE) { $env:ZEN_KEYSTORE } else { "$here\zen.keystore" }
$pw = $env:ZEN_KS_PASS
if (-not $pw) { throw "Définis d'abord `$env:ZEN_KS_PASS (mot de passe de la clé de signature)" }
if (-not (Test-Path $ks)) {
  & "$java\keytool.exe" -genkeypair -keystore $ks -storepass $pw -keypass $pw -alias zen `
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Zen Home" | Out-Null
}
& "$bt\apksigner.bat" sign --ks $ks --ks-pass "pass:$pw" --key-pass "pass:$pw" --out "$here\ZenHome.apk" "$out\aligned.apk"
if ($LASTEXITCODE) { throw 'apksigner failed' }
Write-Host "OK -> $here\ZenHome.apk"
