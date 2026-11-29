# ui.ps1 -List            : liste les textes visibles à l'écran
# ui.ps1 -Tap "Système"   : touche l'élément dont le texte correspond (regex)
param([switch]$List, [string]$Tap)
. "$PSScriptRoot\tv.ps1"; $ip = $tvIp
& $adb @t shell uiautomator dump /sdcard/ui.xml | Out-Null
$xml = [xml](& $adb @t shell cat /sdcard/ui.xml)
$nodes = $xml.SelectNodes('//node') | ? { $_.text -or $_.'content-desc' }
if ($List) { $nodes | % { "{0}  [{1}]  {2}" -f ($_.text + $_.'content-desc'), $_.bounds, $(if($_.checked -eq 'true'){'(coché)'}) } }
if ($Tap) {
  $n = $nodes | ? { ($_.text + $_.'content-desc') -match $Tap } | select -First 1
  if (-not $n) { "INTROUVABLE: $Tap"; exit 1 }
  if ($n.bounds -match '\[(\d+),(\d+)\]\[(\d+),(\d+)\]') {
    $x=([int]$matches[1]+[int]$matches[3])/2; $y=([int]$matches[2]+[int]$matches[4])/2
    & $adb @t shell input tap $x $y; "tap '$($n.text)' @ $x,$y"
  }
}
