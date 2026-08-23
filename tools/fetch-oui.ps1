# fetch-oui.ps1 — downloads the IEEE OUI registry (MA-L + MA-M + MA-S),
# normalizes every prefix to the first 6 hex chars, de-duplicates and writes
# assets/oui.dat as a compact sorted binary table:
#   int32 count | { int32 prefix | int16 nameLen | UTF-8 name } x count
# The Android app loads it via AssetManager; KatTest loads it from disk.
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$Root = Split-Path -Parent $Root   # tools -> project root
$OutDir = Join-Path $Root 'assets'
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutFile = Join-Path $OutDir 'oui.dat'

$urls = @(
    'https://standards-oui.ieee.org/oui/oui.txt',
    'https://standards-oui.ieee.org/oui28/mam.txt'
)
$ua = @{'User-Agent' = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36'}

$entries = @{}
foreach ($u in $urls) {
    Write-Host "fetching $u"
    $tmp = Join-Path $env:TEMP ('oui_' + [System.IO.Path]::GetFileNameWithoutExtension($u.Split('/')[-1]) + '.txt')
    try {
        Invoke-WebRequest -Uri $u -OutFile $tmp -UseBasicParsing -Headers $ua
    } catch {
        Write-Warning "download failed for $u : $($_.Exception.Message)"
        continue
    }
    $names = @{}
    foreach ($line in [System.IO.File]::ReadAllLines($tmp)) {
        if ($line -notmatch '\(hex\)') { continue }
        $parts = $line -split "`t"
        if ($parts.Length -lt 2) { continue }
        $prefix = ($parts[0].Trim() -split '\s+')[0] -replace '-', ''
        if ($prefix -notmatch '^[0-9A-F]{6}') { continue }
        $prefix = $prefix.Substring(0, 6)
        $name = $parts[-1].Trim()
        if ($name -eq '') { continue }
        if (-not $names.ContainsKey($prefix)) { $names[$prefix] = $name }
    }
    foreach ($k in $names.Keys) {
        if (-not $entries.ContainsKey($k)) { $entries[$k] = $names[$k] }
    }
    Remove-Item $tmp -Force
}

$sorted = $entries.GetEnumerator() | Sort-Object { [Convert]::ToInt32($_.Key, 16) }
Write-Host "total prefixes: $($sorted.Count)"

$ms = New-Object System.IO.MemoryStream
$bw = New-Object System.IO.BinaryWriter($ms)
$bw.Write([int]$sorted.Count)
foreach ($e in $sorted) {
    $nameBytes = [System.Text.Encoding]::UTF8.GetBytes($e.Value)
    $bw.Write([int][Convert]::ToInt32($e.Key, 16))
    $bw.Write([int16]$nameBytes.Length)
    $bw.Write($nameBytes)
}
$bw.Flush()
[System.IO.File]::WriteAllBytes($OutFile, $ms.ToArray())
$bw.Dispose()
Write-Host "wrote $OutFile ($((Get-Item $OutFile).Length) bytes)"