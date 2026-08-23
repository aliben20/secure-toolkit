# Generates 3 launcher-icon concepts (512px) using the app theme (indigo #312E81 -> violet #6D28D9).
Add-Type -AssemblyName System.Drawing

$Out = Join-Path $PSScriptRoot "..\build\concepts"
New-Item -ItemType Directory -Force -Path $Out | Out-Null

function New-Canvas($size) {
    $bmp = New-Object System.Drawing.Bitmap($size, $size)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'
    $g.PixelOffsetMode = 'HighQuality'
    $g.Clear([System.Drawing.Color]::Transparent)
    return ,@($bmp, $g)
}

function New-RoundedRect($size) {
    $r = $size * 0.18
    $d = 2 * $r
    $shape = New-Object System.Drawing.Drawing2D.GraphicsPath
    $shape.AddArc(0, 0, $d, $d, 180, 90)
    $shape.AddArc($size - $d, 0, $d, $d, 270, 90)
    $shape.AddArc($size - $d, $size - $d, $d, $d, 0, 90)
    $shape.AddArc(0, $size - $d, $d, $d, 90, 90)
    $shape.CloseFigure()
    return $shape
}

function Add-Background($g, $shape, $size) {
    $bgBrush = New-Object System.Drawing.Drawing2D.LinearGradientBrush(
        (New-Object System.Drawing.Rectangle(0, 0, $size, $size)),
        [System.Drawing.Color]::FromArgb(0x31, 0x2E, 0x81),
        [System.Drawing.Color]::FromArgb(0x6D, 0x28, 0xD9),
        45.0)
    $g.FillPath($bgBrush, $shape)
}

function New-Pen($color, $width) {
    $p = New-Object System.Drawing.Pen($color, $width)
    $p.StartCap = 'Round'
    $p.EndCap = 'Round'
    $p.LineJoin = 'Round'
    return $p
}

function New-Shield($s) {
    # Classic shield path centred on (s/2, s*0.46), bottom point at s*0.78
    $cx = $s / 2
    $top = $s * 0.20
    $wid = $s * 0.24
    $mid = $s * 0.50
    $pt = $s * 0.76
    $sh = New-Object System.Drawing.Drawing2D.GraphicsPath
    $sh.AddBezier(($cx - $wid), $top, ($cx - $wid * 1.55), ($top + $s * 0.06), ($cx - $wid * 1.32), ($mid + $s * 0.02), ($cx - $wid * 0.86), $mid)
    $sh.AddBezier(($cx - $wid * 0.86), $mid, ($cx - $wid * 0.30), ($mid + $s * 0.14), ($cx + $wid * 0.30), ($mid + $s * 0.14), ($cx + $wid * 0.86), $mid)
    $sh.AddBezier(($cx + $wid * 0.86), $mid, ($cx + $wid * 1.32), ($mid + $s * 0.02), ($cx + $wid * 1.55), ($top + $s * 0.06), ($cx + $wid), $top)
    $sh.CloseFigure()
    return $sh
}

$size = 512
$white = [System.Drawing.Color]::FromArgb(255, 255, 255, 255)
$indigo = [System.Drawing.Color]::FromArgb(255, 0x31, 0x2E, 0x81)
$violet = [System.Drawing.Color]::FromArgb(255, 0x6D, 0x28, 0xD9)

# ---- Concept A: shield + wifi arcs ----
$c = New-Canvas $size
$g = $c[1]
Add-Background $g (New-RoundedRect $size) $size
$shield = New-Shield $size
$g.FillPath((New-Object System.Drawing.SolidBrush($white)), $shield)
$wifiPen = New-Pen $indigo ([math]::Round($size * 0.075))
$cx = $size / 2
$base = $size * 0.50
foreach ($i in 1..3) {
    $rad = $size * 0.085 * $i
    $rect = New-Object System.Drawing.RectangleF(($cx - $rad), ($base - $rad), (2 * $rad), (2 * $rad))
    $g.DrawArc($wifiPen, $rect, 210, 120)
}
$dotR = $size * 0.045
$g.FillEllipse((New-Object System.Drawing.SolidBrush($indigo)), ($cx - $dotR), ($base - $dotR), (2 * $dotR), (2 * $dotR))
$c[0].Save((Join-Path $Out "concept_A_shield_wifi.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $c[0].Dispose()

# ---- Concept B: radar sweep ----
$c = New-Canvas $size
$g = $c[1]
Add-Background $g (New-RoundedRect $size) $size
$cx = $size / 2
$cy = $size * 0.46
$outPen = New-Pen $white ([math]::Round($size * 0.05))
$g.DrawEllipse($outPen, ($cx - $size * 0.27), ($cy - $size * 0.27), ($size * 0.54), ($size * 0.54))
$g.DrawEllipse($outPen, ($cx - $size * 0.16), ($cy - $size * 0.16), ($size * 0.32), ($size * 0.32))
$g.DrawEllipse($outPen, ($cx - $size * 0.05), ($cy - $size * 0.05), ($size * 0.10), ($size * 0.10))
$sweepPen = New-Pen $white ([math]::Round($size * 0.075))
$g.DrawLine($sweepPen, $cx, $cy, ($cx + $size * 0.27), ($cy - $size * 0.16))
$g.FillEllipse((New-Object System.Drawing.SolidBrush($violet)), ($cx - $size * 0.045), ($cy - $size * 0.045), ($size * 0.09), ($size * 0.09))
$c[0].Save((Join-Path $Out "concept_B_radar.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $c[0].Dispose()

# ---- Concept C: shield + check ----
$c = New-Canvas $size
$g = $c[1]
Add-Background $g (New-RoundedRect $size) $size
$shield = New-Shield $size
$g.FillPath((New-Object System.Drawing.SolidBrush($white)), $shield)
$checkPen = New-Pen $indigo ([math]::Round($size * 0.085))
$g.DrawLines($checkPen, @(
    (New-Object System.Drawing.PointF(($size * 0.40), ($size * 0.50))),
    (New-Object System.Drawing.PointF(($size * 0.475), ($size * 0.585))),
    (New-Object System.Drawing.PointF(($size * 0.62), ($size * 0.40)))
))
$c[0].Save((Join-Path $Out "concept_C_shield_check.png"), [System.Drawing.Imaging.ImageFormat]::Png)
$g.Dispose(); $c[0].Dispose()

Write-Host "concepts written to $Out"
Get-ChildItem $Out -Name