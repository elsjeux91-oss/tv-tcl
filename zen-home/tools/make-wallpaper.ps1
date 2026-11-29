# Prépare le fond d'écran 1920x1080 + le calque « premier plan » (montagne détourée du ciel)
# Usage : .\make-wallpaper.ps1 -Src photo.jpg -Out <dossier res\drawable-nodpi> [-Preview dossier]
param([Parameter(Mandatory)][string]$Src, [Parameter(Mandatory)][string]$Out, [string]$Preview,
      [int]$CropW = 1100, [int]$CropH = 560, [int]$Threshold = 34)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @"
using System; using System.Drawing; using System.Drawing.Imaging; using System.Runtime.InteropServices;
public static class Seg {
  // Renvoie, pour chaque colonne, la ligne où le ciel s'arrête (premier contour net depuis le haut)
  public static int[] Skyline(Bitmap b, int maxY, int thr) {
    int W = b.Width, H = b.Height;
    var d = b.LockBits(new Rectangle(0,0,W,H), ImageLockMode.ReadOnly, PixelFormat.Format24bppRgb);
    byte[] px = new byte[d.Stride*H]; Marshal.Copy(d.Scan0, px, 0, px.Length); b.UnlockBits(d);
    float[] L = new float[W*H];
    for (int y=0;y<H;y++) for (int x=0;x<W;x++){ int i=y*d.Stride+x*3; L[y*W+x]=0.114f*px[i]+0.587f*px[i+1]+0.299f*px[i+2]; }
    // flou 5x5 (adoucit nuages et bruit)
    float[] B = new float[W*H];
    for (int y=2;y<H-2;y++) for (int x=2;x<W-2;x++){ float s=0; for(int j=-2;j<=2;j++) for(int k=-2;k<=2;k++) s+=L[(y+j)*W+x+k]; B[y*W+x]=s/25f; }
    int[] sky = new int[W];
    for (int x=0;x<W;x++){
      int xx=Math.Min(Math.Max(x,3),W-4); sky[x]=maxY;
      for (int y=6;y<maxY;y++){
        float gx = B[y*W+xx+2]-B[y*W+xx-2], gy = B[(y+2)*W+xx]-B[(y-2)*W+xx];
        if (Math.Sqrt(gx*gx+gy*gy) > thr) { sky[x]=y; break; }
      }
    }
    // médiane sur 3 colonnes : enlève les points isolés sans raboter les cimes des sapins
    int[] m = (int[])sky.Clone();
    for (int x=1;x<W-1;x++){ int a=sky[x-1],c=sky[x],e=sky[x+1]; m[x]=Math.Max(Math.Min(a,c),Math.Min(Math.Max(a,c),e)); }
    m[0]=m[1]; m[W-1]=m[W-2];
    // ouverture morphologique (min puis max, fenêtre 17) : supprime les pics étroits vers le bas
    // (neige confondue avec le ciel) sans raboter les sommets
    int r = 8; int[] e1 = new int[W], o = new int[W];
    for (int x=0;x<W;x++){ int v=int.MaxValue; for(int k=-r;k<=r;k++){ int q=Math.Min(Math.Max(x+k,0),W-1); v=Math.Min(v,m[q]); } e1[x]=v; }
    for (int x=0;x<W;x++){ int v=int.MinValue; for(int k=-r;k<=r;k++){ int q=Math.Min(Math.Max(x+k,0),W-1); v=Math.Max(v,e1[q]); } o[x]=v; }
    return o;
  }
  // Calque : pixels de la photo sous la ligne d'horizon, bord adouci sur 3 px
  public static Bitmap Foreground(Bitmap b, int[] sky, int cw, int ch) {
    var fg = new Bitmap(cw, ch, PixelFormat.Format32bppArgb);
    for (int x=0;x<cw;x++) for (int y=0;y<ch;y++){
      float a = (y - sky[x] + 1.5f) / 3f; if (a<=0) continue; if (a>1) a=1;
      Color c = b.GetPixel(x,y); fg.SetPixel(x,y, Color.FromArgb((int)(a*255), c));
    }
    return fg;
  }
}
"@

$img = [Drawing.Image]::FromFile((Resolve-Path $Src).Path)
$b = New-Object Drawing.Bitmap 1920,1080,([Drawing.Imaging.PixelFormat]::Format24bppRgb)
$g = [Drawing.Graphics]::FromImage($b)
$g.InterpolationMode = 'HighQualityBicubic'
$g.DrawImage($img, 0, 0, 1920, 1080)
# assombrissement intégré à la photo (lisibilité) : léger en haut, plus fort en bas sous les tuiles
$top = New-Object Drawing.Drawing2D.LinearGradientBrush((New-Object Drawing.Point 0,0),(New-Object Drawing.Point 0,560),([Drawing.Color]::FromArgb(70,0,0,0)),([Drawing.Color]::FromArgb(0,0,0,0)))
$g.FillRectangle($top, 0, 0, 1920, 560)
$bot = New-Object Drawing.Drawing2D.LinearGradientBrush((New-Object Drawing.Point 0,560),(New-Object Drawing.Point 0,1081),([Drawing.Color]::FromArgb(0,0,0,0)),([Drawing.Color]::FromArgb(200,0,0,0)))
$g.FillRectangle($bot, 0, 560, 1920, 520)
$g.Dispose(); $img.Dispose()

$sky = [Seg]::Skyline($b, $CropH, $Threshold)
# Retouche manuelle (photo du lac Sunburst) : face gauche du sommet enneigé, peu contrastée avec le ciel.
# Droite du pied (x=488, y=332) à la cime (x=576, y=262) ; on garde la valeur la plus haute.
for ($x = 488; $x -le 576; $x++) {
  $y = [int](332 + (262 - 332) * ($x - 488) / (576 - 488))
  if ($y -lt $sky[$x]) { $sky[$x] = $y }
}
for ($x = 0; $x -le 4; $x++) { $sky[$x] = $sky[5] }
$fg = [Seg]::Foreground($b, $sky, $CropW, $CropH)

$enc = [Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | ? { $_.MimeType -eq 'image/jpeg' }
$p = New-Object Drawing.Imaging.EncoderParameters(1)
$p.Param[0] = New-Object Drawing.Imaging.EncoderParameter -ArgumentList ([Drawing.Imaging.Encoder]::Quality), ([long]88)
$b.Save("$Out\wallpaper.jpg", $enc, $p)
$fg.Save("$Out\foreground.png", [Drawing.Imaging.ImageFormat]::Png)

if ($Preview) {
  # aperçu : horizon détecté en rouge
  $pv = $b.Clone(); $pg = [Drawing.Graphics]::FromImage($pv)
  $pen = New-Object Drawing.Pen ([Drawing.Color]::Red), 3
  for ($x=1; $x -lt $CropW; $x++) { $pg.DrawLine($pen, $x-1, $sky[$x-1], $x, $sky[$x]) }
  $pg.Dispose(); $pv.Save("$Preview\skyline.png"); $pv.Dispose()
}
$b.Dispose(); $fg.Dispose()
"OK  wallpaper.jpg + foreground.png ({0}x{1})" -f $CropW, $CropH
