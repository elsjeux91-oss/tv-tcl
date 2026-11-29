# Installe les outils de compilation de Zen Home sur un nouveau PC (Windows), dans tv-tcl\.tools
# (dossier ignoré par git). Sources officielles uniquement : Adoptium (JDK 17) et dl.google.com.
# Usage : powershell -File setup-tools.ps1      puis      .\build.ps1 -Tools ..\.tools
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$tools = Join-Path (Split-Path $PSScriptRoot) '.tools'
New-Item -ItemType Directory -Force $tools | Out-Null
$items = @{
  'jdk' = 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse'
  'bt'  = 'https://dl.google.com/android/repository/build-tools_r34-windows.zip'
  'pf'  = 'https://dl.google.com/android/repository/platform-34-ext7_r03.zip'
  'pt'  = 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip'
}
foreach ($k in $items.Keys) {
  if (Test-Path "$tools\$k") { Write-Host "$k déjà présent"; continue }
  Write-Host "Téléchargement $k..."
  Invoke-WebRequest $items[$k] -OutFile "$tools\$k.zip" -UseBasicParsing
  Expand-Archive "$tools\$k.zip" "$tools\$k" -Force
  Remove-Item "$tools\$k.zip"
}
Write-Host "OK. adb : $tools\pt\platform-tools\adb.exe"
Write-Host "Compiler : .\build.ps1 -Tools `"$tools`""
