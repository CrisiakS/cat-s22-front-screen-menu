param(
    [string]$RegionName = "MANHATTAN 97",
    [double]$South = 40.704,
    [double]$West = -74.018,
    [double]$North = 40.728,
    [double]$East = -73.994,
    [double]$BldgSouth = 40.705,
    [double]$BldgWest = -74.016,
    [double]$BldgNorth = 40.722,
    [double]$BldgEast = -73.998,
    [string]$OutPath = "C:\Users\PiotrPC\.gemini\antigravity\scratch\cat-s22-cover-notifier\assets\maps\manhattan97.c22map",
    [int]$MaxBuildings = 15000
)

$ErrorActionPreference = "Stop"
$outDir = Split-Path -Parent $OutPath
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

# Full walking-grade highway set (every road, alley, footpath, stair, trail, cycleway, track)
$hwRegex = "motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|pedestrian|footway|path|steps|cycleway|track|bridleway"
$bbox = "$South,$West,$North,$East"
$bb = "$BldgSouth,$BldgWest,$BldgNorth,$BldgEast"

$q = "[out:json][timeout:50];(" +
     "way[highway~`"$hwRegex`"]($bbox);" +
     "way[waterway]($bbox);" +
     "way[natural~`"coastline|water|wood|wetland`"]($bbox);" +
     "way[leisure~`"park|garden|nature_reserve|playground`"]($bbox);" +
     "way[landuse~`"forest|grass|meadow|recreation_ground|cemetery`"]($bbox);" +
     "way[railway~`"rail|tram`"]($bbox);" +
     "way[building]($bb);" +
     ");out geom;"

$mirrors = @(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter"
)

$resp = $null
foreach ($url in $mirrors) {
    try {
        Write-Host "Fetching walking map $RegionName from $url ..."
        $resp = Invoke-RestMethod -Uri $url -Method Post -Body ("data=" + [uri]::EscapeDataString($q)) -TimeoutSec 60 -Headers @{"User-Agent"="CatS22CoverGPS/2.6"}
        if ($resp -and $resp.elements) { break }
    } catch {
        Write-Host "Mirror failed ($url): $_"
    }
}
if (-not $resp -or -not $resp.elements) { throw "All Overpass mirrors failed" }

$elems = $resp.elements
Write-Host "Fetched $($elems.Count) raw elements"

$nameMap = @{}
$nameList = New-Object System.Collections.Generic.List[string]
$ways = New-Object System.Collections.Generic.List[object]
$minLat = [int]::MaxValue; $maxLat = [int]::MinValue
$minLon = [int]::MaxValue; $maxLon = [int]::MinValue
$bldgCount = 0; $parkCount = 0; $pathCount = 0

function Get-NameId([string]$str) {
    if ([string]::IsNullOrWhiteSpace($str)) { return [int16]-1 }
    if ($nameMap.ContainsKey($str)) { return [int16]$nameMap[$str] }
    if ($nameList.Count -ge 32000) { return [int16]-1 }
    $id = $nameList.Count
    $nameMap[$str] = $id
    $nameList.Add($str)
    return [int16]$id
}

foreach ($el in $elems) {
    if ($el.type -ne "way" -or -not $el.geometry -or $el.geometry.Count -lt 2) { continue }
    $t = 1
    $tags = $el.tags
    if ($tags) {
        if ($tags.building) {
            if ($bldgCount -ge $MaxBuildings) { continue }
            $t = 6
        }
        elseif ($tags.natural -eq "water") { $t = 8 }
        elseif ($tags.natural -eq "coastline" -or $tags.waterway) { $t = 4 }
        elseif ($tags.leisure -or $tags.landuse -or $tags.natural -eq "wood" -or $tags.natural -eq "wetland") { $t = 7 }
        elseif ($tags.railway) { $t = 5 }
        elseif ($tags.highway -match "motorway|trunk|primary") { $t = 3 }
        elseif ($tags.highway -match "secondary|tertiary") { $t = 2 }
        elseif ($tags.highway -match "footway|path|steps|cycleway|pedestrian|track|bridleway") { $t = 0 }
        else { $t = 1 }
    }

    $nId = [int16]-1
    $rId = [int16]-1
    if ($t -ne 6 -and $tags) {
        if ($tags.name) { $nId = Get-NameId ([string]$tags.name) }
        if ($tags.ref) {
            $rf = ([string]$tags.ref).Split(';')[0].Trim()
            if ($rf.Length -gt 8) { $rf = $rf.Substring(0, 8) }
            $rId = Get-NameId $rf
        }
    }

    $wMinLa = [int]::MaxValue; $wMaxLa = [int]::MinValue
    $wMinLo = [int]::MaxValue; $wMaxLo = [int]::MinValue
    $pts = New-Object System.Collections.Generic.List[int]
    $cnt = $el.geometry.Count
    # Preserve high walking precision (only downsample huge polygons > 40 nodes)
    $step = 1
    if ($t -eq 6) {
        if ($cnt -gt 24) { $step = [math]::Ceiling($cnt / 18.0) }
    } elseif ($t -eq 7 -or $t -eq 8) {
        if ($cnt -gt 48) { $step = [math]::Ceiling($cnt / 36.0) }
    } else {
        if ($cnt -gt 80) { $step = 2 }
    }

    for ($i = 0; $i -lt $cnt; $i += $step) {
        $g = $el.geometry[$i]
        $la = [int][math]::Round([double]$g.lat * 1000000.0)
        $lo = [int][math]::Round([double]$g.lon * 1000000.0)
        $pts.Add($la); $pts.Add($lo)
        if ($la -lt $wMinLa) { $wMinLa = $la }; if ($la -gt $wMaxLa) { $wMaxLa = $la }
        if ($lo -lt $wMinLo) { $wMinLo = $lo }; if ($lo -gt $wMaxLo) { $wMaxLo = $lo }
    }
    if ((($cnt - 1) % $step) -ne 0) {
        $g = $el.geometry[$cnt - 1]
        $la = [int][math]::Round([double]$g.lat * 1000000.0)
        $lo = [int][math]::Round([double]$g.lon * 1000000.0)
        $pts.Add($la); $pts.Add($lo)
        if ($la -lt $wMinLa) { $wMinLa = $la }; if ($la -gt $wMaxLa) { $wMaxLa = $la }
        if ($lo -lt $wMinLo) { $wMinLo = $lo }; if ($lo -gt $wMaxLo) { $wMaxLo = $lo }
    }
    if ($pts.Count -lt 4) { continue }
    if ($t -eq 6) {
        if (($wMaxLa - $wMinLa) -lt 40 -and ($wMaxLo - $wMinLo) -lt 55) { continue }
        $bldgCount++
    } elseif ($t -eq 7) { $parkCount++ } elseif ($t -eq 0) { $pathCount++ }
    if ($wMinLa -lt $minLat) { $minLat = $wMinLa }; if ($wMaxLa -gt $maxLat) { $maxLat = $wMaxLa }
    if ($wMinLo -lt $minLon) { $minLon = $wMinLo }; if ($wMaxLo -gt $maxLon) { $maxLon = $wMaxLo }
    $ways.Add([pscustomobject]@{t=[byte]$t; n=$nId; r=$rId; minLa=$wMinLa; maxLa=$wMaxLa; minLo=$wMinLo; maxLo=$wMaxLo; pts=$pts})
}

function WriteBEInt($s, [int]$v) { $b = [BitConverter]::GetBytes($v); [Array]::Reverse($b); $s.Write($b,0,4) }
function WriteBEShort($s, [int16]$v) { $b = [BitConverter]::GetBytes($v); [Array]::Reverse($b); $s.Write($b,0,2) }
function WriteUTF($s, [string]$str) { $bytes = [Text.Encoding]::UTF8.GetBytes($str); WriteBEShort $s ([int16]$bytes.Length); $s.Write($bytes,0,$bytes.Length) }

$fs = [IO.File]::Create($OutPath)
try {
    $magic = [Text.Encoding]::ASCII.GetBytes("C22M")
    $fs.Write($magic, 0, 4)
    WriteBEInt $fs 2
    WriteUTF $fs $RegionName
    WriteBEInt $fs $minLat; WriteBEInt $fs $maxLat; WriteBEInt $fs $minLon; WriteBEInt $fs $maxLon
    WriteBEInt $fs $nameList.Count
    foreach ($nm in $nameList) { WriteUTF $fs $nm }
    WriteBEInt $fs $ways.Count
    foreach ($w in $ways) {
        $fs.WriteByte($w.t)
        WriteBEShort $fs $w.n
        WriteBEShort $fs $w.r
        WriteBEInt $fs $w.minLa; WriteBEInt $fs $w.maxLa; WriteBEInt $fs $w.minLo; WriteBEInt $fs $w.maxLo
        $np = [int16]($w.pts.Count / 2)
        WriteBEShort $fs $np
        foreach ($v in $w.pts) { WriteBEInt $fs $v }
    }
} finally {
    $fs.Close()
}
$sz = (Get-Item $OutPath).Length
Write-Host "BUILT_WALK_V2: $OutPath ($($ways.Count) ways: $bldgCount bldgs, $pathCount footpaths, $parkCount parks, $sz bytes)"
