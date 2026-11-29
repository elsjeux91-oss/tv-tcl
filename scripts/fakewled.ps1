# Faux WLED : écoute le port UDP 21324, décode les paquets DNRGB et dessine les LEDs reçues
param([int]$Seconds = 12, [string]$Png)
Add-Type -AssemblyName System.Drawing
$u = New-Object Net.Sockets.UdpClient 21324
$u.Client.ReceiveTimeout = 1500
$sw = [Diagnostics.Stopwatch]::StartNew(); $n = 0; $last = $null; $from = $null
while ($sw.Elapsed.TotalSeconds -lt $Seconds) {
  try { $ep = New-Object Net.IPEndPoint ([Net.IPAddress]::Any), 0; $d = $u.Receive([ref]$ep); $n++; $last = $d; $from = $ep } catch { }
}
$u.Close()
"paquets reçus : $n en $Seconds s  (~{0:N1}/s)  depuis $from" -f ($n / $Seconds)
if ($last) {
  $leds = ($last.Length - 4) / 3
  "protocole=$($last[0]) (4=DNRGB) timeout=$($last[1])s debut=$($last[2]*256+$last[3]) LEDs=$leds"
  if ($Png) {
    $b = New-Object Drawing.Bitmap ([int]($leds * 6)), 40
    $g = [Drawing.Graphics]::FromImage($b)
    for ($i = 0; $i -lt $leds; $i++) {
      $c = [Drawing.Color]::FromArgb($last[4+$i*3], $last[5+$i*3], $last[6+$i*3])
      $g.FillRectangle((New-Object Drawing.SolidBrush $c), $i * 6, 0, 6, 40)
    }
    $g.Dispose(); $b.Save($Png); $b.Dispose()
  }
}
