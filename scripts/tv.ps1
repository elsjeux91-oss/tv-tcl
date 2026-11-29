# Trouve la TV sur le réseau local, sans adresse écrite en dur.
# Ordre : variable d'environnement TV (ex. "192.168.x.y:5555"), sinon découverte mDNS d'adb,
# sinon appareil déjà connecté. À inclure dans les autres scripts :  . "$PSScriptRoot\tv.ps1"
$adb = if ($env:ADB) { $env:ADB } else { "adb" }
$tvAddr = $env:TV
if (-not $tvAddr) {
  & $adb start-server | Out-Null
  $svc = & $adb mdns services 2>$null | Select-String '_adb\._tcp\s+(\d+\.\d+\.\d+\.\d+:\d+)' | Select-Object -First 1
  if ($svc) { $tvAddr = $svc.Matches[0].Groups[1].Value }
}
if (-not $tvAddr) {
  $dev = & $adb devices | Select-String '^(\S+:\d+)\s+device$' | Select-Object -First 1
  if ($dev) { $tvAddr = $dev.Matches[0].Groups[1].Value }
}
if (-not $tvAddr) { throw "TV introuvable : active le débogage ADB sur la TV ou définis `$env:TV = 'IP:5555'" }
& $adb connect $tvAddr | Out-Null
$t = "-s", $tvAddr
$tvIp = $tvAddr.Split(':')[0]
