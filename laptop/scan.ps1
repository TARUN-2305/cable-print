param([string]$Out, [int]$Dpi = 300, [switch]$Check)
$ErrorActionPreference = 'Stop'
$dm = New-Object -ComObject WIA.DeviceManager
$info = $null
foreach ($d in $dm.DeviceInfos) { if ($d.Type -eq 1) { $info = $d; break } }
if (-not $info) { throw 'No scanner found' }
$dev = $info.Connect()
$item = $dev.Items.Item(1)

function Set-Prop($id, $val) {
    foreach ($p in $item.Properties) { if ($p.PropertyID -eq $id) { $p.Value = $val; return } }
}
function Get-DevProp($id) {
    foreach ($p in $dev.Properties) { if ($p.PropertyID -eq $id) { return $p.Value } }
}

if ($Check) {
    'Connected OK'
    foreach ($p in $item.Properties) { "$($p.PropertyID) $($p.Name) = $($p.Value)" }
    'Bed size (1/1000 in): {0} x {1}' -f (Get-DevProp 3074), (Get-DevProp 3075)
    return
}

Set-Prop 6146 1      # colour
Set-Prop 6147 $Dpi   # horizontal dpi
Set-Prop 6148 $Dpi   # vertical dpi
Set-Prop 6149 0      # start x
Set-Prop 6150 0      # start y
$w = Get-DevProp 3074; $h = Get-DevProp 3075
if ($w -and $h) {
    Set-Prop 6151 ([int][math]::Floor($w * $Dpi / 1000))
    Set-Prop 6152 ([int][math]::Floor($h * $Dpi / 1000))
}
$img = $item.Transfer('{B96B3CAB-0728-11D3-9D7B-0000F81EF32E}')  # BMP
if (Test-Path -LiteralPath $Out) { throw "Refusing to overwrite $Out" }
$img.SaveFile($Out)
"Saved $Out  $($img.Width)x$($img.Height)"
