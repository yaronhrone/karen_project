# One-off: shrink the existing product photos in S3 and give them a long cache.
#
#   .\optimize-product-images.ps1                 prepare only: downloads the originals
#                                                 (the backup) and builds smaller copies.
#                                                 Changes nothing in S3.
#   .\optimize-product-images.ps1 -Apply <folder> uploads the prepared copies of that run
#                                                 over the same S3 keys.
#   .\optimize-product-images.ps1 -Restore <folder> puts the originals back.
#
# Same key, so nothing changes in the database. -Apply and -Restore need AWS
# credentials with write access to the bucket; preparing needs none.
param(
    [string]$Apply,
    [string]$Restore,
    [string]$Site = 'https://kerendiamonds.co.il',
    [string]$Bucket = 'keren-diamonds-product-images',
    [string]$Region = 'eu-central-1'
)
$ErrorActionPreference = 'Stop'
$MaxSide = 1200
$JpegQuality = 82
$CacheControl = 'public, max-age=31536000, immutable'
Add-Type -AssemblyName System.Drawing

function Send-Folder([string]$Run, [string]$Sub) {
    $manifest = Import-Csv (Join-Path $Run 'manifest.csv')
    foreach ($row in $manifest) {
        $file = Join-Path (Join-Path $Run $Sub) $row.Name
        $type = if ($Sub -eq 'original') { $row.OriginalType } else { $row.NewType }
        aws s3 cp $file "s3://$Bucket/$($row.Key)" --region $Region --content-type $type --cache-control $CacheControl --only-show-errors
        if ($LASTEXITCODE -ne 0) { throw "Upload failed for $($row.Key) - stopped." }
        Write-Output "uploaded $($row.Key)"
    }
}

function Test-Transparency($Bitmap) {
    for ($x = 0; $x -lt $Bitmap.Width; $x += 3) {
        for ($y = 0; $y -lt $Bitmap.Height; $y += 3) {
            if ($Bitmap.GetPixel($x, $y).A -lt 250) { return $true }
        }
    }
    return $false
}

# Writes a smaller copy of $Source to $Target and returns its content type.
function Save-Smaller([string]$Source, [string]$Target) {
    $image = [System.Drawing.Image]::FromFile($Source)
    try {
        # Phone photos store their rotation in EXIF tag 274; re-encoding drops the tag.
        if ($image.PropertyIdList -contains 274) {
            switch ($image.GetPropertyItem(274).Value[0]) {
                3 { $image.RotateFlip('Rotate180FlipNone') }
                6 { $image.RotateFlip('Rotate90FlipNone') }
                8 { $image.RotateFlip('Rotate270FlipNone') }
            }
        }
        $scale = [Math]::Min(1.0, $MaxSide / [Math]::Max($image.Width, $image.Height))
        $bitmap = New-Object System.Drawing.Bitmap ([int]($image.Width * $scale)), ([int]($image.Height * $scale))
        $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
        $graphics.InterpolationMode = 'HighQualityBicubic'
        $graphics.PixelOffsetMode = 'HighQuality'
        # Without TileFlipXY the resampling leaves half-transparent pixels on the
        # edges, and every photo would then be treated as transparent.
        $wrap = New-Object System.Drawing.Imaging.ImageAttributes
        $wrap.SetWrapMode([System.Drawing.Drawing2D.WrapMode]::TileFlipXY)
        $area = New-Object System.Drawing.Rectangle 0, 0, $bitmap.Width, $bitmap.Height
        $graphics.DrawImage($image, $area, 0, 0, $image.Width, $image.Height, [System.Drawing.GraphicsUnit]::Pixel, $wrap)
        $wrap.Dispose()
        $graphics.Dispose()
        if (Test-Transparency $bitmap) {
            $bitmap.Save($Target, [System.Drawing.Imaging.ImageFormat]::Png)
            $type = 'image/png'
        } else {
            $codec = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object MimeType -eq 'image/jpeg'
            $options = New-Object System.Drawing.Imaging.EncoderParameters 1
            $options.Param[0] = New-Object System.Drawing.Imaging.EncoderParameter ([System.Drawing.Imaging.Encoder]::Quality), ([long]$JpegQuality)
            $bitmap.Save($Target, $codec, $options)
            $type = 'image/jpeg'
        }
        $bitmap.Dispose()
        return $type
    } finally {
        $image.Dispose()
    }
}

if ($Apply) { Send-Folder $Apply 'new'; return }
if ($Restore) { Send-Folder $Restore 'original'; return }

$run = Join-Path $HOME ("keren-images\" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Force (Join-Path $run 'original'), (Join-Path $run 'new') | Out-Null

$lists = @("$Site/api/items/boxes")
foreach ($category in 'cake', 'cookie', 'chocolate') {
    $lists += "$Site/api/items/get_by_category/$category/?page=0&size=500"
}
$pattern = "https://$Bucket\.s3\.$Region\.amazonaws\.com/(products/[A-Za-z0-9-]+\.[a-z]+)"
$keys = foreach ($url in $lists) {
    $body = (Invoke-WebRequest -UseBasicParsing -Uri $url -TimeoutSec 60).Content
    [regex]::Matches($body, $pattern) | ForEach-Object { $_.Groups[1].Value }
}
$keys = $keys | Sort-Object -Unique

$rows = foreach ($key in $keys) {
    $name = Split-Path $key -Leaf
    $original = Join-Path (Join-Path $run 'original') $name
    $new = Join-Path (Join-Path $run 'new') $name
    $response = Invoke-WebRequest -UseBasicParsing -Uri "https://$Bucket.s3.$Region.amazonaws.com/$key" -OutFile $original -PassThru -TimeoutSec 120
    $originalType = $response.Headers['Content-Type']
    $newType = $originalType
    $note = ''
    try {
        $newType = Save-Smaller $original $new
    } catch {
        $note = 'could not read - kept as is'
    }
    # Never make a file bigger; the cache header is still added on -Apply.
    if ($note -or (Get-Item $new).Length -ge (Get-Item $original).Length) {
        Copy-Item $original $new -Force
        $newType = $originalType
    }
    [pscustomobject]@{
        Name = $name; Key = $key; OriginalType = $originalType; NewType = $newType
        OriginalKB = [int]((Get-Item $original).Length / 1KB); NewKB = [int]((Get-Item $new).Length / 1KB); Note = $note
    }
}
$rows | Export-Csv (Join-Path $run 'manifest.csv') -NoTypeInformation -Encoding UTF8
$rows | Format-Table Name, OriginalKB, NewKB, NewType, Note -AutoSize | Out-String -Width 200
$before = ($rows | Measure-Object OriginalKB -Sum).Sum
$after = ($rows | Measure-Object NewKB -Sum).Sum
Write-Output "$($rows.Count) images: $before KB -> $after KB"
Write-Output "Folder: $run"
