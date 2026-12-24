param([string]$File, [string]$Printer = 'HP LaserJet P1007', [string]$JobName = 'Print', [switch]$Fit)
# Prints one image on one A4 page, at its real size (from dpi), centred; shrinks only if larger than the printable area.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile((Resolve-Path -LiteralPath $File).Path)
$doc = New-Object System.Drawing.Printing.PrintDocument
$doc.PrinterSettings.PrinterName = $Printer
if (-not $doc.PrinterSettings.IsValid) { throw "Printer not valid: $Printer" }
$doc.DocumentName = $JobName
$doc.PrinterSettings.Copies = 1
$doc.PrintController = New-Object System.Drawing.Printing.StandardPrintController
$a4 = $null
foreach ($p in $doc.PrinterSettings.PaperSizes) { if ($p.Kind -eq 'A4') { $a4 = $p; break } }
if (-not $a4) { throw 'A4 not offered by driver' }
$doc.DefaultPageSettings.PaperSize = $a4
$doc.DefaultPageSettings.Landscape = $false
$doc.add_PrintPage({
    param($s, $e)
    $w = $img.Width / $img.HorizontalResolution * 100; $h = $img.Height / $img.VerticalResolution * 100
    $pa = $e.PageSettings.PrintableArea; $b = $e.PageBounds
    # a full A4 page image keeps its real size (only blank margins are clipped)
    $isPage = [math]::Abs($w - $b.Width) -lt 5 -and [math]::Abs($h - $b.Height) -lt 5
    $k = 1.0
    if ($Fit -or -not $isPage) { $k = [math]::Min(1.0, [math]::Min($pa.Width / $w, $pa.Height / $h)) }
    $w *= $k; $h *= $k
    $x = ($b.Width - $w) / 2 - $pa.X; $y = ($b.Height - $h) / 2 - $pa.Y
    $e.Graphics.InterpolationMode = 'HighQualityBicubic'
    $e.Graphics.DrawImage($img, [single]$x, [single]$y, [single]$w, [single]$h)
    $e.HasMorePages = $false
    "scale $([math]::Round($k*100))%  printable $($pa.Width)x$($pa.Height)" | Out-Host
})
try { $doc.Print() } finally { $img.Dispose(); $doc.Dispose() }
"Sent '$JobName' to $Printer"
