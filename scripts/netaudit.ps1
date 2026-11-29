param([int]$Rounds = 6, [int]$Every = 10)
. "$PSScriptRoot\tv.ps1"; $ip = $tvIp
$uids=@{}
& $adb @t shell pm list packages -U | % {
  if($_ -match 'package:(\S+) uid:(\d+)'){ $u=[int]$matches[2]; if($uids.ContainsKey($u)){$uids[$u]+=",$($matches[1])"}else{$uids[$u]=$matches[1]} }
}
function Ip4([string]$h){ (($h -split '(..)' | ? {$_})[3..0] | % { [Convert]::ToInt32($_,16) }) -join '.' }
$seen=@{}
for($r=0;$r -lt $Rounds;$r++){
  $lines = & $adb @t shell "cat /proc/net/tcp /proc/net/tcp6 /proc/net/udp /proc/net/udp6 2>&1"
  if($r -eq 0 -and ($lines -join ' ') -match 'denied|No such'){ "LECTURE REFUSEE: $($lines | select -First 2)"; return }
  foreach($l in $lines){
    if($l -notmatch '^\s*\d+:'){ continue }
    $f = $l.Trim() -split '\s+'
    $rem = $f[2].Split(':'); $uid=[int]$f[7]
    $h=$rem[0]
    if($h.Length -eq 8){ $ip=Ip4 $h } elseif($h.StartsWith('0000000000000000FFFF0000')){ $ip=Ip4 $h.Substring(24) } elseif($h -match '^0+$'){ continue } else { $ip="v6:"+$h }
    if($ip -match '^(0\.0\.0\.0|127\.|192\.168\.|10\.|224\.|239\.)'){ continue }
    $port=[Convert]::ToInt32($rem[1],16)
    if($port -eq 0){ continue }
    $app = if($uids.ContainsKey($uid)){ $uids[$uid] } elseif($uid -eq 0){'root/system'} elseif($uid -eq 1000){'android (system)'} else {"uid $uid"}
    $k="$app|$ip|$port"
    if(-not $seen.ContainsKey($k)){ $seen[$k]=1 }
  }
  if($r -lt $Rounds-1){ Start-Sleep $Every }
}
$seen.Keys | sort | % {
  $p=$_.Split('|'); $n='?'
  if($p[1] -notmatch '^v6'){ try { $n=[Net.Dns]::GetHostEntry($p[1]).HostName } catch {} }
  "{0,-55} {1,-16} :{2,-5} {3}" -f $p[0],$p[1],$p[2],$n
}
