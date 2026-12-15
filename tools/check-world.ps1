<#
.SYNOPSIS
Vérifie en une commande que le mod laisse le monde identique à celui du jeu seul.

.DESCRIPTION
Pour chaque dimension et chaque instantané demandés : génère au besoin trois mondes de référence SANS le mod
(gardés dans run/bench pour les fois suivantes), génère un monde candidat AVEC le mod, puis les compare avec
« gradlew compareWorlds ». Même graine et même rectangle de 64 × 64 chunks (tools/bench.ps1 -Mode window).

Les journaux de chaque génération sont contrôlés : une référence où le mod s'est appliqué, ou un candidat où il
ne s'est pas appliqué, arrête tout. Sans cela, on pourrait comparer le mod à lui-même et toujours réussir.

Les références sont à refaire (-RefreshReferences) quand la version du jeu ou de Forge change.

.EXAMPLE
tools/check-world.ps1
tools/check-world.ps1 -Dimensions overworld,the_nether,the_end
tools/check-world.ps1 -Snapshots FULL -Candidate run/bench/un-monde-a-verifier

Codes de sortie : 0 conforme ; 1 le monde diffère ; 2 préalable manquant ou génération en échec ;
3 verrou de lancement indisponible.
#>
[CmdletBinding()]
param(
    # overworld, the_nether, the_end : un nom ou plusieurs séparés par des virgules.
    [string[]]$Dimensions = @('overworld'),
    # CARVERS : avant les décorations, au bloc près. FULL : monde terminé, au bruit du jeu près.
    [string[]]$Snapshots = @('CARVERS', 'FULL'),
    [string]$LevelSeed = '4815162342',
    [ValidatePattern('^\d+[MmGg]$')][string]$Xmx = '4G',
    # Monde déjà généré à vérifier à la place d'un nouveau candidat (une dimension, un instantané).
    [string]$Candidate = '',
    [switch]$RefreshReferences,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$bench = Join-Path $root 'run/bench'
$marker = 'EriPerf: mixins applied'
# Le même rectangle que bench.ps1 -Mode window.
$area = '-1500,0,-1437,63'
# Ordre des demandes et fils de fond de chaque référence. La première suit l'ordre par défaut, comme le candidat :
# sans référence de la même sorte d'ordre, un monde du jeu seul échoue à tort sur le monde terminé.
$references = @(@{ Order = ''; Threads = 0 }, @{ Order = '2'; Threads = 0 }, @{ Order = '3'; Threads = 3 })

# « -File » ne découpe pas une liste : on accepte les virgules.
$Dimensions = @($Dimensions | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
$Snapshots = @($Snapshots | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
foreach ($d in $Dimensions) {
    if (@('overworld', 'the_nether', 'the_end') -notcontains $d) { Write-Host "Dimension inconnue : $d."; exit 2 }
}
foreach ($s in $Snapshots) {
    if (@('CARVERS', 'FULL') -cnotcontains $s) { Write-Host "Instantané inconnu : $s (CARVERS ou FULL)."; exit 2 }
}
if ($LevelSeed -notmatch '^-?\d+$') { Write-Host "-LevelSeed attend un nombre entier."; exit 2 }
if ($Candidate) {
    if ($Dimensions.Count -ne 1 -or $Snapshots.Count -ne 1) {
        Write-Host "-Candidate vérifie un seul monde : donner une dimension et un instantané."; exit 2
    }
    if ($Candidate -match '\s' -or -not (Test-Path -LiteralPath (Join-Path $root $Candidate))) {
        Write-Host "-Candidate attend un monde existant, chemin relatif au dépôt et sans espace : $Candidate."; exit 2
    }
}

# Génère run/bench/<nom> et vérifie que le mod y était, ou n'y était pas.
function New-CheckWorld([string]$Name, [string]$Dimension, [string]$Snapshot, [string]$Order, [int]$Threads,
    [bool]$WithoutMod) {
    $path = Join-Path $bench $Name
    # Seuls les mondes de cet outil (check-…) sont effacés.
    if ($Name -like 'check-*' -and (Test-Path -LiteralPath $path)) { Remove-Item -LiteralPath $path -Recurse -Force }
    $previous = $env:BENCH_WITHOUT_MOD
    $previousLoad = $env:BENCH_TOLERATELOAD
    $env:BENCH_WITHOUT_MOD = if ($WithoutMod) { 'true' } else { '' }
    # On compare des mondes, pas des vitesses : une charge extérieure ne doit pas faire échouer la génération.
    $env:BENCH_TOLERATELOAD = 'true'
    try {
        & (Join-Path $PSScriptRoot 'bench.ps1') -Mode window -Tag $Name -World $Name -Dir $bench `
            -Dimension $Dimension -Snapshot $Snapshot -Order $Order -Threads $Threads -LevelSeed $LevelSeed `
            -Xmx $Xmx -Offline:$Offline | Out-Host
        $code = $LASTEXITCODE
    } finally {
        $env:BENCH_WITHOUT_MOD = $previous
        $env:BENCH_TOLERATELOAD = $previousLoad
    }
    if ($code -ne 0) {
        Write-Host "Génération de $Name en échec (code $code)."
        exit $(if ($code -eq 3) { 3 } else { 2 })
    }
    $applied = [bool](Select-String -LiteralPath (Join-Path $bench "bench-$Name.log") -SimpleMatch $marker -Quiet)
    if ($WithoutMod -and $applied) {
        Write-Host "La référence $Name a été générée AVEC le mod : comparaison refusée."; exit 2
    }
    if (-not $WithoutMod -and -not $applied) {
        Write-Host "Le candidat $Name a été généré SANS le mod : comparaison refusée."; exit 2
    }
}

# Rend $true si le candidat est conforme, $false s'il diffère ; toute autre issue arrête le script.
function Test-CheckWorld([string]$CandidatePath, [string[]]$ReferencePaths, [string[]]$BiomePaths, [string]$Dimension,
    [string]$Snapshot) {
    $refs = (@($ReferencePaths | ForEach-Object { "--ref $_" }) + @($BiomePaths | ForEach-Object { "--biome-ref $_" })) -join ' '
    $arguments = "--snapshot $Snapshot --dimension minecraft:$Dimension --area $area $refs --candidate $CandidatePath"
    Push-Location $root
    try {
        # Java écrit sur la sortie d'erreur : ne pas en faire une exception.
        $ErrorActionPreference = 'Continue'
        $output = @(& (Join-Path $root 'gradlew.bat') compareWorlds --no-daemon --max-workers=2 --console=plain -q `
                "--args=$arguments" 2>&1 | ForEach-Object { "$_" })
    } finally {
        $ErrorActionPreference = 'Stop'
        Pop-Location
    }
    $output | ForEach-Object { Write-Host $_ }
    if ($output -match '^Verdict : CONFORME') { return $true }
    if ($output -match '^Verdict : ') { return $false }
    Write-Host "La comparaison n'a pas rendu de verdict."
    exit 2
}

$different = @()
foreach ($dimension in $Dimensions) {
    foreach ($snapshot in $Snapshots) {
        $referencePaths = @()
        for ($i = 0; $i -lt $references.Count; $i++) {
            $name = "check-ref-$LevelSeed-$dimension-$snapshot-$($i + 1)"
            $ok = Join-Path $bench "$name/reference.ok"
            if ($RefreshReferences -or -not (Test-Path -LiteralPath $ok)) {
                Write-Host "=== Référence sans le mod : $name"
                New-CheckWorld $name $dimension $snapshot $references[$i].Order $references[$i].Threads $true
                New-Item -ItemType File -Path $ok | Out-Null
            }
            $referencePaths += "run/bench/$name"
        }
        if ($Candidate) {
            $candidatePath = $Candidate -replace '\\', '/'
        } else {
            $name = "check-cand-$dimension-$snapshot"
            Write-Host "=== Candidat avec le mod : $name"
            New-CheckWorld $name $dimension $snapshot '' 0 $false
            $candidatePath = "run/bench/$name"
        }
        Write-Host "=== Comparaison $dimension $snapshot"
        # Les biomes sont fixés avant les décorations : les références de l'autre instantané disent aussi ce que le
        # jeu peut choisir (biomes à égalité, surtout dans le Nether). Elles ne comptent que pour les biomes.
        $biomePaths = @(Get-ChildItem -LiteralPath $bench -Directory -Filter "check-ref-$LevelSeed-$dimension-*" |
                Where-Object { $_.Name -notlike "*-$snapshot-*" -and (Test-Path -LiteralPath (Join-Path $_.FullName 'reference.ok')) } |
                ForEach-Object { "run/bench/$($_.Name)" })
        if (-not (Test-CheckWorld $candidatePath $referencePaths $biomePaths $dimension $snapshot)) {
            $different += "$dimension $snapshot"
        }
    }
}

if ($different.Count -gt 0) {
    Write-Host "LE MONDE DIFFÈRE : $($different -join ', ')."
    exit 1
}
Write-Host "Monde conforme : $($Dimensions -join ', ') ($($Snapshots -join ', '))."
exit 0
