# Reboot la TV et mesure : boot_completed, et affichage de l'accueil (secondes depuis le démarrage du noyau)
. "$PSScriptRoot\tv.ps1"; $ip = $tvIp
& $adb @t reboot
$sw=[Diagnostics.Stopwatch]::StartNew()
Start-Sleep 20
for($i=0;$i -lt 60;$i++){ & $adb connect $tvAddr | Out-Null $adb connect $tvAddr | Out-Null; if((& $adb @t shell getprop sys.boot_completed 2>$null) -eq '1'){break}; Start-Sleep 2 }
"adb voit boot_completed apres ~{0:N0} s (mur, depuis la commande reboot)" -f $sw.Elapsed.TotalSeconds
Start-Sleep 15
$ev = & $adb @t logcat -b events -d | Select-String 'boot_progress_(start|system_run|ams_ready|enable_screen)|sf_stop_bootanim|wm_activity_launch_time|wm_boot_animation_done'
$ev | % { $_.Line -replace '^\S+\s+(\S+).*?(boot_progress_\w+|sf_stop_bootanim|wm_boot_animation_done|wm_activity_launch_time)\W+(.*)$','$1 $2 $3' } | select -First 14
"--- accueil affiche :"
& $adb @t logcat -d | Select-String 'Displayed (tv.zen.home|com.google.android.apps.tv.launcherx)' | select -First 2 | % Line
"--- uptime au moment de la mesure / date :"
& $adb @t shell "cat /proc/uptime; date +%H:%M:%S.%N"
