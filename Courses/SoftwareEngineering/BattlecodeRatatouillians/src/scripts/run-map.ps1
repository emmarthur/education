[CmdletBinding()]
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$TeamA,

    [Parameter(Mandatory = $true, Position = 1)]
    [string]$TeamB,

    [Parameter(Mandatory = $true, Position = 2)]
    [string]$Map,

    [Parameter(Mandatory = $true, Position = 3)]
    [ValidateSet('0', '1')]
    [string]$Gui
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$AllMaps = @(
    'DefaultLarge', 'DefaultMedium', 'DefaultSmall', 'EscapeTheNight', 'Meow', 'Nofreecheese',
    'TheHeist', 'ZeroDay', 'arrows', 'averyfineline', 'averystrangespace', 'canyoudig',
    'cheesebottles', 'cheesefarm', 'cheeseguardians', 'closeup', 'corridorofdoomanddespair',
    'dirtfulcat', 'dirtpassageway', 'evileye', 'hatefullattice', 'jail', 'keepout', 'knifefight',
    'mercifullattice', 'minimaze', 'peaceinourtime', 'pipes', 'popthecork', 'rift',
    'safelycontained', 'sittingducks', 'starvation', 'streetsofnewyork', 'thunderdome', 'tiny',
    'toomuchcheese', 'trapped', 'uneruesansfin', 'wallsofparadis', 'whatsthecatdoin', 'whereisthecheese'
)

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = (Resolve-Path (Join-Path $scriptDir '..\..')).Path
$srcDir = Join-Path $repoRoot 'src'
$teamADir = Join-Path $srcDir $TeamA
$teamBDir = Join-Path $srcDir $TeamB
$gradle = Join-Path $repoRoot 'gradlew.bat'
$client = Join-Path $repoRoot 'client\battlecode-client.exe'

if (-not (Test-Path $gradle)) {
    throw "gradlew.bat not found in $repoRoot"
}
if (-not (Test-Path $teamADir -PathType Container)) {
    throw "Team A bot folder not found: $teamADir"
}
if (-not (Test-Path $teamBDir -PathType Container)) {
    throw "Team B bot folder not found: $teamBDir"
}

# Keep a single map as a one-element array so StrictMode can read .Count.
$mapsToRun = @(if ($Map -eq 'all') { $AllMaps } else { $Map })

function Start-BattlecodeClient {
    if (-not (Test-Path $client)) {
        Write-Host 'Client not found. Downloading with unpackClient...'
        & $gradle unpackClient
        if ($LASTEXITCODE -ne 0) {
            throw "unpackClient failed with exit code $LASTEXITCODE"
        }
    }
    if (-not (Test-Path $client)) {
        throw "Battlecode client not found at $client"
    }

    $alreadyOpen = Get-Process -Name 'battlecode-client' -ErrorAction SilentlyContinue
    if ($alreadyOpen) {
        Write-Host 'Battlecode client is already running.'
        return
    }

    Write-Host "Opening GUI: $client"
    Start-Process -FilePath $client -WorkingDirectory (Split-Path $client)
    Start-Sleep -Seconds 2
}

function Invoke-BattlecodeMatch {
    param([string]$MapName)

    $replay = Join-Path $repoRoot "matches\$TeamA-vs-$TeamB-on-$MapName.bc26"
    $gradleArgs = @(
        'runLocal',
        "-PteamA=$TeamA",
        "-PpackageNameA=$TeamA",
        "-PteamB=$TeamB",
        "-PpackageNameB=$TeamB",
        "-Pmaps=$MapName",
        "-Preplay=$replay",
        '-PoutputVerbose=true',
        '--offline'
    )

    if ($Gui -eq '1') {
        $gradleArgs += '-PwaitForClient=true'
        Write-Host "Running $TeamA vs $TeamB on $MapName with GUI"
    } else {
        Write-Host "Running $TeamA vs $TeamB on $MapName headless"
    }

    & $gradle @gradleArgs
    if ($LASTEXITCODE -ne 0) {
        throw "runLocal failed on $MapName with exit code $LASTEXITCODE"
    }
}

Push-Location $repoRoot
try {
    if ($Gui -eq '1') {
        Start-BattlecodeClient
    }

    $total = $mapsToRun.Count
    for ($i = 0; $i -lt $total; $i++) {
        $currentMap = $mapsToRun[$i]
        Write-Host "[$($i + 1)/$total] $currentMap"
        Invoke-BattlecodeMatch -MapName $currentMap
    }
} finally {
    Pop-Location
}
