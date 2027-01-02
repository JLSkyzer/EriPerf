# EriPerf

Mod Forge 1.20.1 pour générer et charger les chunks plus vite.

**Portage non officiel** de [C2ME](https://github.com/RelativityMC/C2ME-fabric)
(Fabric) vers Forge. Ce projet n'est ni affilié aux auteurs de C2ME, ni approuvé
par eux.

## État

En construction. Sont portés : le socle de C2ME (configuration, interrupteurs par module, choix du nombre de fils,
compteurs, commande `/eriperf`) et ses quatre modules d'optimisation sans parallélisme (`opts-math`,
`opts-worldgen-general`, `opts-worldgen-vanilla`, `opts-allocs`) et ses quatre modules de correctifs
(`fixes-chunkio-threading-issues`, `fixes-general-threading-issues`, `fixes-worldgen-threading-issues`,
`fixes-worldgen-vanilla-bugs`), qui protègent le code du jeu contre les accès depuis plusieurs fils, et les deux modules
du disque (`rewrites-chunkio` : un fil de stockage qui remplace l'écrivain du jeu ; `opts-chunkio`), et le premier module
parallèle, `threading-chunkio` : la lecture et l'écriture des données d'un chunk se font sur les fils du mod, tout ce qui
appelle du code de mods restant sur le fil du serveur. Puis la génération parallèle : `threading-worldgen` (plusieurs
chunks générés à la fois) et `threading-lighting` (un fil de lumière par monde).
Puis l'ordonnancement et l'accès aux chunks : `opts-scheduling` (tâches de chunk pendant les ticks, sauvegarde
au fil de l'eau, déchargement) et `opts-chunk-access` (demandes de chunk depuis les autres fils sans bloquer).
Enfin la distance de vue : `notickvd` (au-delà de 32 chunks, les chunks lointains étant envoyés sans ticker) et
`clientuncapvd` (curseur de distance d'affichage du client débloqué).

**Au rechargement, sur demande** : `optschunkio.keepUnchangedChunks = true` ne réécrit plus les chunks relus qui n'ont
pas changé (le jeu les réécrit tous). Mesuré sur le mini PC : 7,6 % de chunks réécrits au lieu de 100 %, rechargement
17 % plus rapide, processeur occupé 9,0 cœurs → 6,4. Éteint par défaut : un mod qui modifie un chunk sans le signaler
compte sur cette réécriture.

**Génération rapide, sur demande** : à la création d'un monde (bouton dans l'onglet « Monde », ou
`fastworldgen.newWorlds = true` sur un serveur), le terrain est calculé sur des cellules deux fois plus larges :
environ 10 % plus vite, pour un terrain un peu différent. Désactivée par défaut, jamais appliquée à un monde
existant. Différences mesurées et limites : `docs/generation-rapide.md`.

**Au-delà des chunks**, des modules propres à EriPerf, qui ne viennent pas de C2ME, visent ce que le jeu fait à chaque
tick ou à chaque image sans en avoir besoin :

- `opts-entities` : une entité loin de tout fluide ne cherche plus lesquels la poussent, et le bloc sous ses pieds est
  trouvé sans lire tous ses voisins ;
- `opts-ticking` : les tirages au hasard (pousse, herbe, neige) ne lisent plus les blocs qui n'en font rien ;
- `client-rendering` : le nom de la texture d'une armure n'est plus fabriqué par un formatage de texte à chaque image, et
  le biome des blocs autour du joueur n'est plus cherché là où aucun biome n'a de particules d'ambiance.

Mesuré sur un mini PC, avec une douzaine de mods d'optimisation déjà présents : 17 % de mémoire allouée en moins par le
fil du serveur, et des ticks plus courts d'environ 3 % en moyenne, un écart proche de celui entre deux passages
identiques. Le nombre d'images par seconde ne change pas. Détails : `docs/mesures.md`.

Est aussi porté, mais **éteint par défaut** parce qu'expérimental : `rewrites-chunk-serializer`, qui sauvegarde un chunk
sans construire ses balises. Il ne fait rien dès qu'un autre mod écoute la sauvegarde des chunks ; garder des copies du
monde avant de l'allumer. Aucun gain de débit n'en est mesuré.

Mesuré sur un mini PC à 8 cœurs, serveur dédié, contre le jeu seul : génération 1,8 fois plus de chunks par seconde,
rechargement d'un monde 4,5 fois plus. `opts-scheduling` ne change pas ces débits : il raccourcit les ticks en
génération, mais les ticks les plus lents du rechargement sont plus longs. Détails et réserves : `docs/mesures.md`. Biomes et
structures sont ceux du jeu seul. Les blocs ne diffèrent guère plus que d'un lancement du jeu à l'autre (trois dimensions
comparées), sauf avec `fixes-worldgen-vanilla-bugs` ; quand beaucoup de chunks se génèrent à la fois, l'ordre de
décoration change et quelques zones dépassent un peu cet écart (roches, feuillage, champignons du Nether). Ce qui diffère de C2ME, et pourquoi : `docs/ecarts-c2me.md`. **Compatibilité** : un
modpack de 82 mods côté serveur démarre et génère avec le mod sans erreur nouvelle ; un pack d'environ 300 mods a
aussi démarré en solo, client compris, le temps de quelques minutes de jeu ; une longue partie n'est pas essayée. Les réservoirs d'`Immersive Petroleum`, dont la génération n'est pas sûre entre fils, sont
générés un chunk à la fois. `Canary` et `Radium` (portages de Lithium) démarrent et génèrent avec le mod, qui
désactive le `player_chunk_tick` de Radium comme C2ME le fait pour Lithium. La génération parallèle envoie les évènements de génération depuis plusieurs fils à la
fois : si un mod ne le supporte pas, `threadingworldgen.oneAtATime` remet la seule étape concernée en file.

En solo, joueur en mouvement sur le même mini PC, avec Embeddium : sur du terrain jamais généré, à 32 blocs par seconde,
le terrain reste affiché (moins de 1 % de colonnes absentes contre 26 % sans le mod) avec les mêmes images les plus
lentes, et la vue revient en 11 s au lieu de 27 après un saut lointain. La moyenne d'images par seconde est plus basse
quand le mod affiche plus de terrain. **Sans mod de rendu, ce vol coûte beaucoup d'images par seconde** : installer
Embeddium avec EriPerf.

**Au joueur de choisir** entre un terrain qui arrive plus vite et plus d'images par seconde pendant qu'il charge : dans
la liste des mods, bouton « Config » d'EriPerf, ou `/eriperf loading fast | throttled | very-throttled` (rapide, par
défaut ; freiné, 150 chunks par seconde au plus ; très freiné, 60). Un autre plafond se règle avec
`/eriperf loading <chunks par seconde>` ou `loading.chunksPerSecond` dans `config/eriperf.toml`. Le choix est gardé d'un
lancement à l'autre ; le monde est le même à tout rythme. Sur un serveur, c'est le réglage du serveur qui compte.

## Construire

Java 17 requis.

```
./gradlew build
```

Le jar du mod est `build/libs/eriperf-forge-1.20.1-<version>.jar`, MixinExtras compris. Celui qui finit par `-slim`
ne le contient pas : il ne fonctionne pas seul.

Après un clone, activer le contrôle des fichiers avant commit :

```
git config core.hooksPath tools/hooks
```

## Configuration

`config/eriperf.toml` est créé au premier lancement. Chaque réglage vaut `"default"` tant qu'on n'y touche pas, et son
commentaire donne la valeur par défaut.

| Réglage | Défaut | Effet |
|---|---|---|
| `base.enabled` | `true` | Socle commun ; `false` éteint tous les modules |
| `serverutils.enabled` | `true` | Commande `/eriperf` |
| `threads.count` | `0` | Nombre de fils de travail ; `0` laisse la formule décider |
| `threads.formula` | `eriperf` | `eriperf`, ou `c2me` pour la formule plus stricte du mod d'origine |
| `counters.enabled` | `true` | Compteurs de chunks et surveillance des blocages |
| `counters.stallSeconds` | `30` | Délai sans aucune étape terminée avant d'écrire les derniers évènements au journal |
| `counters.eventBuffer` | `256` | Nombre d'évènements gardés en mémoire |
| `optsmath.enabled`, `optsworldgengeneral.enabled`, `optsworldgenvanilla.enabled`, `optsallocs.enabled` | `true` | Un module d'optimisation |
| `fixeschunkiothreadingissues.enabled`, `fixesgeneralthreadingissues.enabled`, `fixesworldgenthreadingissues.enabled`, `fixesworldgenvanillabugs.enabled` | `true` | Un module de correctifs ; le dernier change la portée de génération des chunks (`structure_starts`) |
| `fixesworldgenthreadingissues.enforceSafeWorldRandomAccess` | `true` | Fait planter tout accès au hasard de `ServerLevel` depuis un autre fil que celui du serveur ; à couper si un autre mod le fait |
| `rewriteschunkio.enabled` | `true` avec au moins 2 fils de calcul, sinon `false` | Remplace le lecteur et l'écrivain de chunks du jeu par un fil de stockage ; mêmes fichiers de région |
| `threadingchunkio.enabled` | `true` | Lecture et écriture des données de chunk hors du fil du serveur. Un chunk illisible est régénéré comme avec le jeu seul, et ses données sont copiées dans `<monde>/eriperf-unreadable-chunks/` |
| `threadingworldgen.enabled` | `true` avec au moins 3 fils de calcul, sinon `false` | Génère plusieurs chunks à la fois sur les fils du mod. Les évènements Forge de génération arrivent alors depuis plusieurs fils en même temps |
| `threadingworldgen.allowThreadedFeatures` | `true` | Décorations (arbres, minerais, structures placées) en parallèle ; `false` les remet une par une, si un autre mod ne le supporte pas |
| `threadingworldgen.oneAtATime` | vide | Étapes à générer une par une, les autres restant en parallèle, pour un mod qui ne supporte pas l'une d'elles : `structure_starts`, `structure_references`, `biomes`, `noise`, `surface`, `carvers`, `features`, séparées par des virgules |
| `threadingworldgen.reduceLockRadius` | `true` | Chaque étape réserve moins de chunks voisins ; plus de chunks avancent ensemble |
| `threadingworldgen.asyncScheduling` | `true` | L'ordonnancement des étapes se fait sur les fils du mod plutôt que sur le fil du serveur |
| `threadinglighting.enabled` | `true` | Un fil propre à chaque monde pour la lumière |
| `optsscheduling.enabled` | `true` | Déchargement, sauvegarde et tâches de chunk mieux placés |
| `optsscheduling.unloadAllAtOnce` | `false` | `true` décharge dans le même tick tout ce qui n'est plus voulu, comme C2ME : la mémoire est rendue plus tôt, les ticks les plus lents s'allongent |
| `optsscheduling.autoSaveMode` | `ENHANCED` | Sauvegarde au fil de l'eau : `ENHANCED` seulement quand le serveur a du temps, `VANILLA` celle du jeu (qui ne s'arrête plus quand le tick est en retard), `PERIODIC` seulement la sauvegarde complète périodique |
| `optsscheduling.autoSaveDelayMillis` | `20000` | En `ENHANCED`, durée sans changement avant d'écrire un chunk, 10000 au moins ; un chunk qui change sans cesse est écrit après trois fois cette durée |
| `optsscheduling.midTickChunkTasks`, `optsscheduling.midTickChunkTasksInterval` | `false`, `100000` | Tâches de chunk pendant les ticks, et intervalle minimal en nanosecondes. Coupé par défaut : les ticks sont plus longs avec. Reste coupé avec `dimthread` |
| `optsscheduling.midTickChunkTasksBudget` | `5000000` | Nanosecondes qu'un tick peut passer sur ces tâches ; aucune ne démarre au-delà, celle qui a démarré finit |
| `optschunkaccess.enabled` | `true` | Accès aux chunks depuis d'autres fils |
| `optschunkaccess.asyncChunkRequest` | `true` | Un chunk demandé depuis un autre fil ne fait plus attendre le fil du serveur |
| `notickvd.enabled` | `true` | Entre la distance de simulation et la distance de vue, les chunks sont chargés sans ticker ; la vue peut dépasser 32 |
| `notickvd.maxConcurrentChunkLoads` | fils + 1 | Chunks lointains chargés à la fois : moins pour que les plus proches arrivent plus tôt, plus pour tout charger plus vite |
| `notickvd.compatibilityMode` | `true` | Envoie ces chunks dans une tâche à part, plus sûr avec les autres mods |
| `notickvd.ensureChunkCorrectness` | `false` | Renvoie un chunk quand il commence à ticker ; plus de réseau |
| `clientuncapvd.enabled` | `true` | Client : distance de rendu au-delà de 32 dans les options |
| `clientuncapvd.maxViewDistance` | selon la mémoire | Plus grande distance proposée (54 avec 8 Go, 248 au plus) |
| `rewriteschunkserializer.enabled` | `false` | Expérimental : écrit les chunks sauvegardés sans construire leurs balises. Demande `rewriteschunkio` ; se retire, avec une ligne au journal, quand un autre mod écoute la sauvegarde des chunks ou change le code qui les écrit |
| `rewriteschunkserializer.verify` | `false` | Sérialise aussi chaque chunk comme le jeu, compare et écrit les différences au journal ; plus lent |
| `optschunkio.enabled` | `true` | Compression au choix, plafond du cache de l'écrivain du jeu |
| `optschunkio.chunkStreamVersion` | `-1` | Compression des chunks écrits : `-1` celle du jeu, `1` gzip, `2` zlib, `3` aucune |
| `optschunkio.hideSyncDiskWrites` | `false` | `true` ignore `sync-chunk-writes` comme C2ME ; plus rapide, mais une coupure de courant peut abîmer les fichiers |
| `optschunkio.chunkDataCacheSoftLimit`, `optschunkio.chunkDataCacheLimit` | `8192`, `32678` | Plafonds du cache de l'écrivain du jeu (utilisé quand `rewriteschunkio` est coupé) |
| `optschunkio.keepUnchangedChunks` | `false` | `true` ne réécrit plus un chunk relu et non modifié : moins de calcul et d'écritures disque. À essayer avec vos mods (copie du monde d'abord) |
| `optsworldgenvanilla.optimizeAquifer` | `true` | Calcul des nappes réécrit ; coupé tout seul avec `cavetweaks` |
| `optsworldgenvanilla.shareSurfaceHeights` | `true` | La hauteur du sol d'une colonne est calculée une fois pour tous les chunks voisins qui la demandent ; à couper si les fonctions de densité d'un mod dépendent du chunk généré |
| `optsworldgenvanilla.useEndBiomeCache` | `true` | Cache des biomes de l'End ; à couper si un datapack les fait dépendre de la hauteur |
| `optsallocs.fastNbtMaps` | `true` | Étiquettes NBT sur des collections fastutil ; coupé tout seul avec `lithium`, `canary` ou `radium` |
| `optsentities.enabled`, `optsticking.enabled`, `clientrendering.enabled` | `true` | Un module propre à EriPerf |
| `optsentities.fluids` | `true` | Une entité loin de tout fluide n'en cherche plus ; coupé tout seul avec `valkyrienskies` |
| `optsentities.supportingBlock` | `true` | Recherche plus courte du bloc sous une entité ; coupé tout seul avec `valkyrienskies` |
| `clientrendering.ambientParticles` | `true` | Client : biome des blocs autour du joueur cherché seulement près des biomes à particules d'ambiance (cendres et spores du Nether) |
| `debug.verifyShortcuts` | `false` | Refait aussi le calcul du jeu à chaque raccourci des modules propres, compare et écrit les différences au journal ; plus lent |
| `fastworldgen.newWorlds` | `false` | Les mondes créés ensuite ont la génération rapide (`docs/generation-rapide.md`) ; un monde existant ne change jamais. Coupé avec `base.enabled` |
| `log.base`, `log.serverutils` | `false` | Journal détaillé d'un module |

Un réglage peut être imposé au lancement : `-Deriperf.config.<réglage>=<valeur>`. Un fichier illisible est gardé en
`eriperf.toml.bak` et remplacé.

Un autre mod peut éteindre un interrupteur qui le gêne, dans son `mods.toml` :

```toml
[modproperties.sonmodid]
"eriperf:incompatibleConfig" = ["serverutils.enabled"]
```

## Compteurs

Réservé aux opérateurs :

- `/eriperf stats` : chunks générés et lus du disque (total et débit), écritures dont les réécritures, étapes de
  génération en cours et terminées avec leurs durées, temps d'un tick serveur ;
- `/eriperf modules` : nombre de fils retenu et pourquoi, modules actifs ou éteints et pourquoi.

Si une étape de génération échoue, ou si aucune ne se termine alors qu'il en reste en cours, les étapes en attente et
les derniers évènements sont écrits au journal.

## Vérifier que le monde ne change pas

```
tools/check-world.ps1 -Dimensions overworld,the_nether,the_end
```

La commande génère des mondes sans le mod (références, gardées pour les fois suivantes) et un monde avec, puis les
compare. Code de sortie 1 si le monde diffère. Elle lance le jeu en serveur dédié : la première fois, les trois dimensions
ont pris 1 h 32 sur un processeur de portable à 8 cœurs, à 4 Go ; ensuite seuls les mondes avec le mod sont regénérés.
Il faut avoir accepté l'EULA de Minecraft dans `run/bench/eula.txt`.

Le mod se désactive entièrement avec `-Deriperf.disabled=true` au lancement de Java.

## Licences

MIT (`LICENSE`). Le travail repris de C2ME est sous MIT, Copyright (c) 2021-2024
ishland (`NOTICE`, `licenses/C2ME-MIT.txt`). Le jar contient
[MixinExtras](https://github.com/LlamaLad7/MixinExtras) (MIT, LlamaLad7), dont il porte la licence.
