# Vérifie le Chromecast intégré : service mediashell, port 8009, annonce mDNS _googlecast._tcp
. "$PSScriptRoot\tv.ps1"; $ip = $tvIp
"1) paquet mediashell : " + ((& $adb @t shell pm list packages -e com.google.android.apps.mediashell) -join '') + "   (vide = désactivé)"
"   processus : " + ((& $adb @t shell pidof com.google.android.apps.mediashell) -join '')
foreach($p in 8008,8009,8443){
  $c=New-Object Net.Sockets.TcpClient; $ok=$c.ConnectAsync($ip,$p).Wait(2000) -and $c.Connected; $c.Dispose()
  "2) port $p : " + $(if($ok){'OUVERT'}else{'fermé'})
}
# 3) requête mDNS PTR _googlecast._tcp.local (multicast, comme un téléphone)
$name = "_googlecast._tcp.local"
$q = New-Object System.Collections.Generic.List[byte]
$q.AddRange([byte[]](0,0, 0,0, 0,1, 0,0, 0,0, 0,0))
foreach($lbl in $name.Split('.')){ $b=[Text.Encoding]::ASCII.GetBytes($lbl); $q.Add([byte]$b.Length); $q.AddRange($b) }
$q.AddRange([byte[]](0, 0,12, 0,1))
$u = New-Object Net.Sockets.UdpClient
$u.Client.SetSocketOption([Net.Sockets.SocketOptionLevel]::Socket,[Net.Sockets.SocketOptionName]::ReuseAddress,$true)
$u.Client.Bind((New-Object Net.IPEndPoint (([Net.Dns]::GetHostAddresses([Net.Dns]::GetHostName()) | Where-Object { $_.AddressFamily -eq 'InterNetwork' -and $_.ToString().StartsWith($tvIp.Substring(0, $tvIp.LastIndexOf('.'))) } | Select-Object -First 1)),0))
$u.Client.ReceiveTimeout = 2500
[void]$u.Send($q.ToArray(), $q.Count, (New-Object Net.IPEndPoint ([Net.IPAddress]::Parse('224.0.0.251')),5353))
$found=@()
$sw=[Diagnostics.Stopwatch]::StartNew()
while($sw.ElapsedMilliseconds -lt 3000){
  try { $ep=New-Object Net.IPEndPoint ([Net.IPAddress]::Any),0; $r=$u.Receive([ref]$ep)
        $txt=[Text.Encoding]::UTF8.GetString($r); $fn=[regex]::Match($txt,'fn=([^\x00-\x1f]+)').Groups[1].Value
        $md=[regex]::Match($txt,'md=([^\x00-\x1f]+)').Groups[1].Value
        $found += "$($ep.Address)  fn=$fn  md=$md" } catch { break }
}
$u.Close()
"3) appareils Cast annoncés sur le réseau :"; $found | sort -Unique | % { "   $_" }
