n=0
for p in $(cat /data/local/tmp/micapps-user.txt); do
  pm revoke "$p" android.permission.RECORD_AUDIO >/dev/null 2>&1
  appops set "$p" RECORD_AUDIO ignore >/dev/null 2>&1
  appops set "$p" RECORD_AUDIO_HOTWORD ignore >/dev/null 2>&1
  n=$((n+1))
done
appops set tv.zen.home AUTO_START allow
appops write-settings
echo "micros coupes: $n ; AUTO_START: $(appops get tv.zen.home AUTO_START)"
