# Builds the Roku channel package: roku\ClearHome-Roku.zip
# Uses the first picture in ..\backgrounds as the home picture (or images\background.jpg if
# it's already there), and makes the channel icon and splash screen from it.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$here = $PSScriptRoot
$images = Join-Path $here 'images'
$bg = Join-Path $images 'background.jpg'
$pick = Get-ChildItem (Join-Path $here '..\backgrounds') -Include *.jpg, *.jpeg, *.png -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1

function Save-Jpeg($bitmap, $path) {
    $codec = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object { $_.MimeType -eq 'image/jpeg' }
    $params = New-Object System.Drawing.Imaging.EncoderParameters 1
    $params.Param[0] = New-Object System.Drawing.Imaging.EncoderParameter ([System.Drawing.Imaging.Encoder]::Quality), 88L
    $bitmap.Save($path, $codec, $params)
}

# A picture of the given size, cropped to fill it, darkened a little, with "Clear Home" on it.
function New-Card($source, $w, $h, $label, $fontSize) {
    $bmp = New-Object System.Drawing.Bitmap $w, $h
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = 'HighQualityBicubic'
    $g.SmoothingMode = 'AntiAlias'
    $g.TextRenderingHint = 'AntiAliasGridFit'
    $scale = [Math]::Max($w / $source.Width, $h / $source.Height)
    $sw = $source.Width * $scale; $sh = $source.Height * $scale
    $g.DrawImage($source, ($w - $sw) / 2, ($h - $sh) / 2, $sw, $sh)
    if ($label) {
        $shade = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(70, 0, 0, 0))
        $g.FillRectangle($shade, 0, 0, $w, $h)
        $font = New-Object System.Drawing.Font 'Segoe UI Semibold', $fontSize, ([System.Drawing.FontStyle]::Regular), ([System.Drawing.GraphicsUnit]::Pixel)
        $fmt = New-Object System.Drawing.StringFormat
        $fmt.Alignment = 'Center'; $fmt.LineAlignment = 'Center'
        $g.DrawString($label, $font, [System.Drawing.Brushes]::White, (New-Object System.Drawing.RectangleF 0, 0, $w, $h), $fmt)
    }
    $g.Dispose()
    return $bmp
}

if ($pick) {
    $src = [System.Drawing.Image]::FromFile($pick.FullName)
    $full = New-Card $src 1920 1080 $null 0
    Save-Jpeg $full $bg
    $full.Dispose(); $src.Dispose()
}
if (-not (Test-Path $bg)) {
    # No picture: a plain night-sky gradient.
    $bmp = New-Object System.Drawing.Bitmap 1920, 1080
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $brush = New-Object System.Drawing.Drawing2D.LinearGradientBrush (New-Object System.Drawing.Point 0, 0), (New-Object System.Drawing.Point 0, 1080), ([System.Drawing.Color]::FromArgb(255, 18, 24, 48)), ([System.Drawing.Color]::FromArgb(255, 4, 6, 12))
    $g.FillRectangle($brush, 0, 0, 1920, 1080); $g.Dispose()
    Save-Jpeg $bmp $bg; $bmp.Dispose()
}

$src = [System.Drawing.Image]::FromFile($bg)
$icon = New-Card $src 540 405 'Clear Home' 78; $icon.Save((Join-Path $images 'icon_fhd.png'), [System.Drawing.Imaging.ImageFormat]::Png); $icon.Dispose()
$icon = New-Card $src 290 218 'Clear Home' 42; $icon.Save((Join-Path $images 'icon_hd.png'), [System.Drawing.Imaging.ImageFormat]::Png); $icon.Dispose()
$splash = New-Card $src 1920 1080 $null 0; Save-Jpeg $splash (Join-Path $images 'splash_fhd.jpg'); $splash.Dispose()
$src.Dispose()

$zip = Join-Path $here 'ClearHome-Roku.zip'
if (Test-Path $zip) { Remove-Item $zip }
Push-Location $here
try { & "$env:SystemRoot\System32\tar.exe" -a -cf ClearHome-Roku.zip manifest source components images } finally { Pop-Location }
"Built $zip ({0:N0} KB)" -f ((Get-Item $zip).Length / 1KB)
