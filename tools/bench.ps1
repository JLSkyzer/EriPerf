<#
.SYNOPSIS
Mesure le débit de génération et de rechargement de chunks, sur un serveur dédié Forge ou en solo
(mod d'essai eriperfbench).

.DESCRIPTION
Un seul lancement de Minecraft à la fois : le script passe par un fichier de verrou et une file d'attente
(variable BENCH_LOCK_FILE, obligatoire ; la file porte le suffixe -attente). Si un lanceur tient déjà le verrou
de la machine, donner ici un autre fichier, sinon le script se bloquerait lui-même. Il refuse si le verrou n'est pas vide,
si quelqu'un d'autre est en tête de file ou si un autre Minecraft tourne. Les résultats vont dans
bench-results.jsonl du dossier de lancement, une ligne JSON par passe.

-Side solo lance le client de développement, sans aucune action humaine : il crée le monde (graine, difficulté
facile, vue 12, simulation 10), fait la même mesure sur le serveur intégré, note les images par seconde
(moyenne et 1 % les plus lentes), sauve, puis quitte. Sa fenêtre s'ouvre (1280 x 720, jamais en plein écran)
et ne capture pas la souris ; ne pas la réduire. Son dossier de lancement est à part, les mondes sont sous
saves/. Les images sont comptées pendant que le joueur reste au point d'apparition : les chunks mesurés sont
loin de lui et ne lui sont pas envoyés.

-Mode walk (solo seulement) mesure ce que voit un joueur qui se déplace : sur place, en vol à 32 puis
100 blocs/s, puis après un saut de 4000 blocs. Une ligne par étape : images par seconde, ticks, part des
colonnes absentes autour de lui, temps pour retrouver une vue complète. Un monde neuf mesure la génération,
le même monde relancé la lecture.

Il n'écrit jamais eula.txt : accepter l'EULA de Minecraft revient à l'utilisateur (serveur seulement).

.EXAMPLE
tools/bench.ps1 -Mode gen -Tag gen1
tools/bench.ps1 -Mode reload -Tag reload1 -World gen1
tools/bench.ps1 -Mode window -Tag carvers1 -Snapshot CARVERS -Order 1
tools/bench.ps1 -Side solo -Mode gen -Tag solo1
tools/bench.ps1 -Side solo -Mode reload -Tag solo-reload1 -World solo1
tools/bench.ps1 -Side solo -Mode walk -Tag marche1
tools/bench.ps1 -Side solo -Mode walk -Tag marche1-relu -World marche1

Codes de sortie : 0 toutes les passes acceptées ; 1 échec ou passe rejetée ; 2 préalable manquant ;
3 verrou indisponible.
#>
[CmdletBinding()]
param(
    [ValidateSet('gen', 'reload', 'square', 'window', 'walk')][string]$Mode = 'gen',
    # server : serveur dédié ; solo : serveur intégré d'un client.
    [ValidateSet('server', 'solo')][string]$Side = 'server',
    # Nom de la mesure ; par défaut le mode.
    [string]$Tag,
    # Nom du monde dans le dossier de lancement ; par défaut le Tag. « reload » relit un monde de « gen ».
    [string]$World,
    [ValidateSet('overworld', 'the_nether', 'the_end')][string]$Dimension = 'overworld',
    [ValidateSet('CARVERS', 'FULL')][string]$Snapshot = 'FULL',
    # Graine qui mélange l'ordre des demandes ; vide : colonne par colonne.
    [string]$Order = '',
    [ValidateRange(1, 100000)][int]$Window = 800,
    [ValidatePattern('^\d+[MmGg]$')][string]$Xmx = '4G',
    [string]$LevelSeed = '4815162342',
    # Fils de fond de Minecraft (max.bg.threads) ; 0 : valeur du jeu.
    [int]$Threads = 0,
    # Dossier de lancement ; par défaut BENCH_DIR, sinon run/bench du dépôt. En solo : BENCH_CLIENT_DIR,
    # sinon run/bench-client.
    [string]$Dir,
    [int]$Port = 25610,
    # 0 : estimation selon le mode.
    [int]$EstimatedMinutes = 0,
    [int]$TimeoutMinutes = 45,
    # Nom de cette session dans le verrou et la file.
    [string]$Owner = 'EriPerf (mesure)',
    [switch]$Offline,
    # Prend et libère le verrou sans rien lancer ni écrire ailleurs.
    [switch]$DryRun,
    # Avec -DryRun : le lancement simulé échoue, pour vérifier que le verrou est rendu.
    [switch]$SimulateFailure,
    # Essai de fonctionnement : lancer même si un autre Minecraft tourne (BENCH_SHARE_MACHINE=true de même).
    [switch]$ShareMachine
)

$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)

function Test-EulaText([string]$Text) {
    return $Text -match '(?m)^﻿?[ \t]*eula[ \t]*=[ \t]*true[ \t]*\r?$'
}

function Test-BlankText([string]$Text) {
    return -not ($Text -replace "﻿", '').Trim()
}

function Test-OwnLine([string]$Line, [string]$Name) {
    return ($Line -replace "﻿", '') -match ('^\s*' + [regex]::Escape($Name) + '\s*($|-|—)')
}

function Get-QueuePath([string]$LockPath) {
    $folder = [IO.Path]::GetDirectoryName($LockPath)
    $name = [IO.Path]::GetFileNameWithoutExtension($LockPath) + '-attente' + [IO.Path]::GetExtension($LockPath)
    return [IO.Path]::Combine($folder, $name)
}

# Ouverture exclusive : lire puis écrire sans qu'une autre session puisse s'intercaler.
function Open-Exclusive([string]$Path) {
    for ($try = 1; ; $try++) {
        try {
            return [IO.File]::Open($Path, [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
        } catch [IO.IOException] {
            if ($try -ge 20) { throw }
            Start-Sleep -Milliseconds 250
        }
    }
}

function Read-Stream($Stream) {
    $Stream.Position = 0
    $bytes = New-Object byte[] $Stream.Length
    $read = 0
    while ($read -lt $bytes.Length) { $read += $Stream.Read($bytes, $read, $bytes.Length - $read) }
    return $Utf8.GetString($bytes)
}

function Write-Stream($Stream, [string]$Text) {
    $Stream.SetLength(0)
    $bytes = $Utf8.GetBytes($Text)
    $Stream.Write($bytes, 0, $bytes.Length)
    $Stream.Flush()
}

# Prend le verrou. Rend $null en cas de succès, sinon la raison du refus.
function Enter-Lock([string]$LockPath, [string]$Name, [string]$Line) {
    $queuePath = Get-QueuePath $LockPath
    $lockStream = Open-Exclusive $LockPath
    try {
        $held = Read-Stream $lockStream
        if (-not (Test-BlankText $held)) {
            return "le verrou est pris : $($held.Trim())"
        }
        if (Test-Path -LiteralPath $queuePath) {
            $head = [IO.File]::ReadAllLines($queuePath, $Utf8) | Where-Object { -not (Test-BlankText $_) } | Select-Object -First 1
            if ($head -and -not (Test-OwnLine $head $Name)) {
                return "la file d'attente a une autre session en tête : $($head.Trim()) (file : $queuePath)"
            }
        }
        Write-Stream $lockStream "$Line`n"
    } finally {
        $lockStream.Dispose()
    }
    # Le verrou est écrit avant de quitter la file, jamais l'inverse. Seule notre ligne est retirée.
    if (Test-Path -LiteralPath $queuePath) {
        $queueStream = Open-Exclusive $queuePath
        try {
            $lines = (Read-Stream $queueStream) -split "`n"
            $removed = $false
            $kept = foreach ($entry in $lines) {
                if (-not $removed -and (Test-OwnLine $entry $Name)) { $removed = $true } else { $entry }
            }
            if ($removed) { Write-Stream $queueStream (@($kept) -join "`n") }
        } finally {
            $queueStream.Dispose()
        }
    }
    return $null
}

# Retire du verrou notre seule ligne : une autre session a pu y ajouter la sienne (lancement en parallèle).
function Exit-Lock([string]$LockPath, [string]$Id) {
    $lockStream = Open-Exclusive $LockPath
    try {
        $held = Read-Stream $lockStream
        if (-not $held.Contains($Id)) {
            Write-Warning "Le verrou ne porte plus notre ligne : il est laissé tel quel."
            return
        }
        $kept = @($held -split "`n" | Where-Object { -not $_.Contains($Id) })
        if (Test-BlankText ($kept -join '')) {
            Write-Stream $lockStream ''
        } else {
            Write-Stream $lockStream (($kept -join "`n").TrimEnd() + "`n")
        }
        Write-Host "Verrou libéré."
    } finally {
        $lockStream.Dispose()
    }
}

# Les nôtres : identifiant dans la ligne de commande, ou descendant du lanceur démarré par ce script.
function Select-OwnProcesses($Processes, [int]$LauncherId, [datetime]$Since, [string]$Id) {
    $own = @{}
    foreach ($p in $Processes) {
        if ($p.Name -match '^javaw?\.exe$' -and $p.CommandLine -and $p.CommandLine.Contains($Id)) { $own[[int]$p.ProcessId] = $p }
    }
    if ($LauncherId -gt 0) {
        # « visited » à part : un processus déjà reconnu a encore des enfants à parcourir (démon Gradle).
        $visited = @{}
        $parents = @($LauncherId)
        while ($parents.Count -gt 0) {
            $children = @($Processes | Where-Object { $parents -contains [int]$_.ParentProcessId -and $_.CreationDate -ge $Since })
            $parents = @()
            foreach ($child in $children) {
                if (-not $visited.ContainsKey([int]$child.ProcessId) -and $child.Name -match '^(javaw?|cmd)\.exe$') {
                    $visited[[int]$child.ProcessId] = $true
                    $own[[int]$child.ProcessId] = $child
                    $parents += [int]$child.ProcessId
                }
            }
        }
    }
    return @($own.Values)
}

# Un autre Minecraft fausserait la mesure, verrou ou pas.
function Select-OtherMinecraft($Processes) {
    return @($Processes | Where-Object {
            $_.Name -match '^javaw?\.exe$' -and
            $_.CommandLine -match 'bootstraplauncher|--launchTarget|net\.minecraft|minecraft_server|GameTestServer' -and
            $_.CommandLine -notmatch 'GradleDaemon'
        })
}

$root = Split-Path -Parent $PSScriptRoot
if ($env:BENCH_SHARE_MACHINE -eq 'true') { $ShareMachine = $true }
if (-not $Tag) { $Tag = $Mode }
if (-not $World) { $World = $Tag }
foreach ($name in @($Tag, $World)) {
    if ($name -notmatch '^[A-Za-z0-9][A-Za-z0-9_.-]*$') { Write-Host "Nom refusé : $name (lettres, chiffres, . _ -)."; exit 2 }
}
if ($Order -and $Order -notmatch '^-?\d+$') { Write-Host "-Order attend un nombre entier."; exit 2 }
if ($SimulateFailure -and -not $DryRun) { Write-Host "-SimulateFailure ne sert qu'avec -DryRun."; exit 2 }
$solo = $Side -eq 'solo'
if ($Mode -eq 'walk' -and -not $solo) { Write-Host "-Mode walk demande -Side solo."; exit 2 }
if (-not $Dir) { $Dir = if ($solo) { $env:BENCH_CLIENT_DIR } else { $env:BENCH_DIR } }
if (-not $Dir) { $Dir = Join-Path $root $(if ($solo) { 'run/bench-client' } else { 'run/bench' }) }
$Dir = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Dir)
$lockPath = $env:BENCH_LOCK_FILE
if (-not $lockPath) {
    # Pas de valeur par défaut : un verrou que les autres ne lisent pas laisserait partir deux jeux à la fois.
    Write-Host "BENCH_LOCK_FILE n'est pas définie : y mettre le chemin du fichier de verrou des lancements."
    exit 2
}
$lockPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($lockPath)

# Préalables, vérifiés avant de toucher au verrou.
$missing = @()
$eula = Join-Path $Dir 'eula.txt'
if (-not $solo -and -not ((Test-Path -LiteralPath $eula) -and (Test-EulaText ([IO.File]::ReadAllText($eula))))) {
    $missing += "EULA non acceptée : $eula ne contient pas eula=true. Lire https://aka.ms/MinecraftEULA puis écrire ce fichier soi-même ; ce script ne l'écrit jamais."
}
if ($solo -and [Diagnostics.Process]::GetCurrentProcess().SessionId -eq 0) {
    # Sans bureau (service, SSH), le client ouvre une boîte d'erreur que personne ne peut fermer et reste là.
    $missing += "Le client a besoin d'un écran : ce script tourne sans bureau (session 0). Le lancer dans la session ouverte de la machine."
}
$worldPath = Join-Path $Dir $(if ($solo) { "saves/$World" } else { $World })
if ($Mode -eq 'reload') {
    if (-not (Test-Path -LiteralPath (Join-Path $worldPath 'level.dat'))) {
        $missing += "Aucun monde à relire : $worldPath. Lancer d'abord -Side $Side -Mode gen -Tag $World."
    }
} elseif ($Mode -ne 'walk' -and (Test-Path -LiteralPath $worldPath)) {
    $missing += "Le monde $worldPath existe déjà : ses chunks ne seraient pas neufs. Choisir un autre -Tag ou -World."
}
if ($missing.Count -gt 0) {
    if (-not $DryRun) {
        $missing | ForEach-Object { Write-Host $_ }
        exit 2
    }
    $missing | ForEach-Object { Write-Warning "Le lancement réel s'arrêterait ici : $_" }
}

if ($EstimatedMinutes -le 0) {
    # Estimations, non mesurées avec cet outil.
    $EstimatedMinutes = @{ gen = 8; reload = 6; square = 8; window = 4; walk = 5 }[$Mode]
    # Le client met plus longtemps à démarrer qu'un serveur.
    if ($solo) { $EstimatedMinutes += 2 }
}
$id = 'eriperf-bench-{0}-{1}' -f (Get-Date -Format 'yyyyMMdd-HHmmss'), $PID
$start = Get-Date
$end = $start.AddMinutes($EstimatedMinutes)
$task = if ($solo) { 'runBenchClient' } else { 'runBenchServer' }
$line = '{0} - mesure de chunks {1} ({2}, -Xmx{3}) - debut {4} - fin estimee {5} - sensible a la charge : oui - {6} - pid {7}' -f `
    $Owner, $Mode, $(if ($solo) { 'client solo' } else { 'serveur dedie' }), $Xmx, $start.ToString('HH:mm'), $end.ToString('HH:mm'), $id, $PID

$code = 1
$refusal = $null
$launcher = $null
$saved = @{}
try {
    # Dans le try : un échec après l'écriture du verrou doit aussi le rendre.
    $refusal = Enter-Lock $lockPath $Owner $line
    if (-not $refusal) { Write-Host "Verrou pris : $line" }
    if ($refusal) {
        Write-Host "Lancement refusé : $refusal"
        $code = 3
    } elseif ($DryRun) {
        Write-Host "À blanc : rien n'est lancé. Le lancement serait $task, monde $worldPath."
        if ($SimulateFailure) { throw "échec simulé du lancement" }
        $code = 0
    } else {
        $others = @(Select-OtherMinecraft (Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'"))
        # -ShareMachine : essai de fonctionnement, pas une mesure ; les chiffres de ces passes ne valent rien.
        if ($others.Count -gt 0 -and -not $ShareMachine) {
            Write-Host "Lancement refusé : un autre Minecraft tourne (pid $(($others | ForEach-Object ProcessId) -join ', '))."
            $code = 3
        } else {
            New-Item -ItemType Directory -Force -Path $Dir | Out-Null
            # En solo, les mêmes réglages passent par le mod d'essai et par options.txt (tâche prepareBenchClient).
            if (-not $solo) {
                $properties = @(
                    "level-name=$World", "level-seed=$LevelSeed", 'level-type=minecraft\:normal',
                    'online-mode=false', 'server-ip=127.0.0.1', "server-port=$Port",
                    'view-distance=12', 'simulation-distance=10', 'sync-chunk-writes=true',
                    'enable-status=false', 'spawn-protection=0', 'motd=mesure des chunks')
                [IO.File]::WriteAllText((Join-Path $Dir 'server.properties'), (($properties -join "`n") + "`n"), $Utf8)
            }
            if ($env:BENCH_DATAPACK) {
                # Un pack de donnees pose avant la creation du monde : le serveur le charge tout seul.
                New-Item -ItemType Directory -Force -Path (Join-Path $worldPath 'datapacks') | Out-Null
                Copy-Item -LiteralPath $env:BENCH_DATAPACK -Destination (Join-Path $worldPath 'datapacks') -Recurse
            }

            $settings = @{
                BENCH_DIR = $Dir; BENCH_XMX = $Xmx; BENCH_MODE = $Mode; BENCH_TAG = $Tag; BENCH_ID = $id
                BENCH_WINDOW = "$Window"; BENCH_SNAPSHOT = $Snapshot; BENCH_ORDER = $Order; BENCH_DIMENSION = $Dimension
                BENCH_THREADS = $(if ($Threads -gt 0) { "$Threads" } else { '' })
                BENCH_WORLD = $World; BENCH_SEED = $LevelSeed
            }
            foreach ($key in $settings.Keys) {
                $saved[$key] = [Environment]::GetEnvironmentVariable($key)
                [Environment]::SetEnvironmentVariable($key, $settings[$key])
            }

            $log = Join-Path $Dir "bench-$Tag.log"
            $errors = Join-Path $Dir "bench-$Tag.err.log"
            # L'identifiant est aussi sur la ligne de commande du lanceur Gradle.
            $gradle = '"{0}" {1} --no-daemon --max-workers=2 -Deriperf.bench.id={2}' -f (Join-Path $root 'gradlew.bat'), $task, $id
            if ($Offline) { $gradle += ' --offline' }
            Write-Host "Lancement, journal : $log ; fin estimée $($end.ToString('HH:mm'))."
            $launcher = Start-Process -FilePath $env:ComSpec -ArgumentList "/d /s /c `"$gradle`"" -WorkingDirectory $root `
                -NoNewWindow -PassThru -RedirectStandardOutput $log -RedirectStandardError $errors
            $null = $launcher.Handle
            if (-not $launcher.WaitForExit($TimeoutMinutes * 60000)) {
                Write-Host "Délai de $TimeoutMinutes min dépassé."
            }

            $finished = [bool](Select-String -LiteralPath $log -SimpleMatch '[BENCH] FIN' -Quiet)
            $results = @()
            $resultsPath = Join-Path $Dir 'bench-results.jsonl'
            if (Test-Path -LiteralPath $resultsPath) {
                $results = @(Get-Content -LiteralPath $resultsPath -Encoding UTF8 |
                        Where-Object { $_.Contains($id) } | ForEach-Object { $_ | ConvertFrom-Json })
            }
            $columns = if ($Mode -eq 'walk') {
                @('passe', 'monde', 'secondes', 'trousPct', 'trousMaxPct', 'tickP95Ms', 'vueComplete',
                    @{ n = 'tasMaxMo'; e = { $_.memoire.tasMaxMo } })
            } else {
                @('passe', 'mesuree', 'chunks', 'chunksNeufs', 'secondes', 'chunksParSeconde', 'tickP95Ms',
                    'chunksReecrits', @{ n = 'tasMaxMo'; e = { $_.memoire.tasMaxMo } })
            }
            if ($solo) {
                $columns += @{ n = 'fps'; e = { $_.fps.moyenne } }
                $columns += @{ n = 'fps1pc'; e = { $_.fps.lentes1pc } }
            }
            $results | Format-Table -Property ($columns + 'rejetee') -AutoSize | Out-String -Width 200 | Write-Host
            $rejected = @($results | Where-Object { $_.rejetee })
            foreach ($r in $rejected) { Write-Host "REJETÉE $($r.passe) : $($r.motifs -join ' ; ')" }
            # En solo, le client doit aussi avoir sauvé et fermé le monde avant de quitter.
            $closed = -not $solo -or [bool](Select-String -LiteralPath $log -SimpleMatch '[BENCH] SOLO FERME' -Quiet)
            Select-String -LiteralPath $log -SimpleMatch '[BENCH] ECHEC' | ForEach-Object { Write-Host $_.Line }
            if (-not $finished) {
                Write-Host "La mesure n'est pas allée au bout : voir $log et $errors."
            } elseif (-not $closed) {
                Write-Host "Le client n'a pas fermé le monde proprement : voir $log et $errors."
            } elseif (@($results | Where-Object { $_.mesuree }).Count -eq 0) {
                Write-Host "Aucune passe mesurée dans $resultsPath."
            } elseif ($rejected.Count -eq 0) {
                Write-Host "Résultats : $resultsPath (au moins deux lancements par réglage avant de conclure)."
                $code = 0
            }
        }
    }
} catch {
    Write-Host "Échec : $($_.Exception.Message)"
    $code = 1
} finally {
    try {
        if ($launcher) {
            $all = Get-CimInstance Win32_Process
            foreach ($p in (Select-OwnProcesses $all $launcher.Id $start.AddSeconds(-5) $id)) {
                Write-Host "Arrêt du processus resté actif : $($p.Name) pid $($p.ProcessId)"
                Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
            }
        }
    } finally {
        foreach ($key in $saved.Keys) { [Environment]::SetEnvironmentVariable($key, $saved[$key]) }
        if (-not $refusal) { Exit-Lock $lockPath $id }
    }
}
exit $code
