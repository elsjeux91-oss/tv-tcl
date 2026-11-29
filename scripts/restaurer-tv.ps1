# Réactive les applis désactivées sur la TV TCL 65C61K 
# Usage : clic droit > Exécuter avec PowerShell (adb.exe doit être dans le PATH ou à côté)
. "$PSScriptRoot\tv.ps1"; $tv = $tvAddr
adb connect $tv
$apps = @(
  'com.tcl.messagebox',
  'com.tcl.tv.tclhome_passive',
  'com.tcl.waterfall.overseas',
  'android.autoinstalls.config.google.gtvpai',
  'com.tcl.interactive',
  'com.tcl.esticker',
  'com.tcl.exhibit',
  'com.google.android.feedback',
  'com.android.tv.feedbackconsent',
  'com.tcl.partnercustomizer',
  'com.tcl.channelplus',
  'com.google.android.apps.tv.dreamx',
  'com.google.android.apps.tv.launcherx',
  'com.google.android.tungsten.setupwraith'
)
foreach ($a in $apps) { adb -s $tv shell pm enable $a }
# Remet l'accueil Google TV et retire Zen Home
adb -s $tv shell cmd package set-home-activity --user 0 com.google.android.apps.tv.launcherx/.home.HomeActivity
adb -s $tv uninstall tv.zen.home
# NeoX : retire l'exemption d'économie d'énergie
adb -s $tv shell dumpsys deviceidle whitelist -com.iptv.neox2
adb -s $tv shell cmd appops set com.iptv.neox2 RUN_ANY_IN_BACKGROUND default
# LED micros remise par défaut (le témoin d'alimentation se remet dans
# Paramètres > Système > Paramètres avancés > Témoin d'alimentation)
adb -s $tv shell settings put system tcl_sys_lights_farfiled_voice_led_enabled 1
# Micros : redonne l'accès aux applis (blocage RECORD_AUDIO) et réactive la couche vocale TCL
adb -s $tv shell pm enable com.tcl.eva
$micApps = adb -s $tv shell pm list packages | ForEach-Object { $_ -replace 'package:','' }
foreach ($p in $micApps) {
  adb -s $tv shell "appops set $p RECORD_AUDIO default; appops set $p RECORD_AUDIO_HOTWORD default" 2>$null
}
# Retire SmartTube (client YouTube sans pub) ; l'appli YouTube officielle est toujours là
adb -s $tv uninstall org.smarttube.stable
# Remet l'écran de veille d'origine (Ambient)
adb -s $tv shell settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop
