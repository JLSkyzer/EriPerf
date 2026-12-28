# Écarts avec C2ME

EriPerf reprend le code de C2ME 1.20.1 (Fabric, licence MIT, voir `licenses/C2ME-MIT.txt`) et le porte sur
Forge. Ce document dit ce qui **n'a pas été repris tel quel**, et pourquoi. Chaque écart est une décision :
elle dit ce que coûte l'erreur si elle est fausse.

Règle de fond : un module d'optimisation ne doit pas changer le monde. Quand le code de C2ME change un
résultat, EriPerf garde le code du jeu ou en fait une réécriture qui rend exactement les mêmes valeurs.

## E2 : opts-math, opts-worldgen-general, opts-worldgen-vanilla, opts-allocs

### Pas porté

| Élément de C2ME | Pourquoi pas | Coût si c'est faux |
|---|---|---|
| Réécriture de `computeFluid` des nappes (`getFluidLevel`) | Le jeu teste `OverworldBiomeBuilder.isDeepDarkRegion` pour fixer le niveau d'un fluide ; la copie de C2ME n'a pas ce test et compare le niveau de lave avant le minimum. Le monde changerait dans les zones d'abîme profond. | Un gain non pris (non mesuré ; le jeu garde en cache le résultat de `computeFluid` par cellule de grille) |
| Réutilisation d'une instance aléatoire par la nappe | Garde des centaines d'objets par chunk vivants plus longtemps pour économiser des allocations très courtes. | Un gain non pris |
| `ListTag.add` qui retourne `false` en silence | Le jeu lève `UnsupportedOperationException` sur un élément de mauvais type ; un mod qui s'appuie là-dessus se comporterait autrement. | Un gain non pris (négligeable) |
| Remplacement de `Util.sequence*` | Le jeu utilise déjà `CompletableFuture.allOf` ; la version de C2ME demande sa bibliothèque asyncutil. | Un gain non pris |
| Réutilisation de `FeaturePlaceContext` | Le gain d'allocation est négligeable, et la réécriture contourne les surcharges de `Feature.place` d'autres mods. | Un gain non pris |
| Remplacement de `Maps.newHashMap` dans `NbtOps$NbtRecordBuilder.build` | Le jeu y renvoie un `HashMap` : un `@Redirect` ne peut pas rendre une table fastutil, il faudrait réécrire la méthode (ou une transformation ASM comme chez C2ME) pour un gain mineur. | Un gain non pris (non mesuré) |
| Raccourci de `SequenceRuleSource.apply` | Le jeu l'a déjà pour une règle seule. | Aucun |
| `NbtCompound$1` / `NbtList$1` | Non enregistrés dans le `mixins.json` de C2ME : code mort chez lui aussi. | Aucun |

### Porté autrement

- **Aléatoire sans atomique** : une seule sous-classe de `LegacyRandomSource` (`NonAtomicLegacyRandom`),
  au lieu des classes séparées de C2ME. Elle reste un `LegacyRandomSource`, donc `WorldgenRandom` la traite
  comme celle du jeu, et `setSeed` oublie la valeur gaussienne en attente comme le jeu. Les suites de
  valeurs sont comparées une à une au générateur du jeu (`NonAtomicLegacyRandomTest`). Le jeu fait planter un
  générateur partagé à tort entre fils (`ThreadingDetector`) ; celui-ci donnerait des valeurs fausses sans le dire.
  Aucun partage trouvé : les sites redirigés créent tous leur instance localement, et la fabrique positionnelle en
  rend une neuve à chaque appel. L'`AtomicLong` du parent est encore créé : le gain est partiel.
- **Bruit de Perlin** : mêmes opérations dans le même ordre que le jeu, comparées au bit près
  (`NoiseMathTest`, 600 000 tirages et des valeurs extrêmes). `wrap` garde l'arrondi du jeu par un `long` : la
  version de C2ME (`Math.floor`) donne un autre résultat au-delà de 3e26 et pour l'infini. Les deux Mixins ont la
  priorité 1090 de C2ME : leur `@Overwrite` passe après ceux des autres mods, qui seraient écrasés sans erreur.
- **Nappes (`computeSubstance`)** : réécrit à partir du code du jeu pour supprimer le `MutableDouble` (et le
  `Double` emballé relu à chaque calcul de pression) ; les appels à `at()` et `getAquiferStatus()` sont ceux du
  jeu, dans le même ordre. `computeFluid` reste celui du jeu. Réglage
  `optsworldgenvanilla.optimizeAquifer`, coupé tout seul si le mod `cavetweaks` est installé.
  **En plus de C2ME** : loin au-dessus de l'eau et du sol, les trois couches de cellules autour du bloc ont le même
  niveau de fluide ; le jeu n'y trouve aucune pression et rend de l'air. Le mod le constate une fois par couche et
  répond sans chercher les trois cellules les plus proches (`UniformLayers`). L'indicateur « fluide à mettre à
  jour » d'un tel bloc n'est cherché que s'il est lu : les grottes posent leur lave sans interroger les nappes et
  relisent l'indicateur du bloc précédent. Un premier essai le mettait à faux : la comparaison du monde l'a refusé
  (175 positions à retraiter en moins ou en plus après les grottes).
- **Hauteur du sol partagée (ajout d'EriPerf, absent de C2ME)** : les nappes demandent la hauteur préliminaire du
  terrain jusqu'à plusieurs chunks autour d'elles, et le jeu ne la garde que pour le chunk en cours. Elle est
  gardée par dimension (`SurfaceHeights`, 65 536 colonnes, 512 Kio) et partagée entre les fils, sans verrou : une
  case porte la colonne et sa hauteur dans un seul `long`. Elle ne dépend que de la colonne et du bruit de la
  dimension, sauf là où le terrain se raccorde à celui d'une ancienne version : ces chunks gardent le calcul du jeu.
  Un mod dont une fonction de densité dépendrait du chunk généré casserait cette hypothèse. Réglage
  `optsworldgenvanilla.shareSurfaceHeights`.
- **Biomes de l'End** : cache par fil, clé (x, z) sans la hauteur, comme C2ME. Exact tant que l'érosion de
  l'End ne dépend pas de la hauteur (vrai en vanilla). La clé ne contient pas non plus l'échantillonneur de climat :
  faux si une même source de biomes servait avec deux graines (un mod de graine par dimension ; en vanilla la
  source est recréée par monde). La table de chaque fil reste en mémoire (environ 1 024 entrées) après la fermeture
  d'un monde, comme chez C2ME. Réglage `optsworldgenvanilla.useEndBiomeCache`.
- **Transformation ASM de `NbtOps`** de C2ME : non reprise (voir plus haut).
- **Étiquettes NBT** : `CompoundTag` et `ListTag` sur des collections fastutil, comme C2ME. L'ordre des clés d'un
  composé change (les formes texte les trient, la comparaison du monde aussi) : les octets d'un chunk enregistré
  les listent dans un autre ordre, pour le même contenu. Réglage `optsallocs.fastNbtMaps`, coupé tout seul si
  `lithium`, `canary` ou `radium` est installé.
- **Règles de surface** : le fournisseur de biome n'est plus recréé à chaque bloc ; il lit la dernière position
  enregistrée par `updateY`. Un mod qui garderait ce fournisseur d'un bloc à l'autre verrait le biome du bloc
  courant, pas celui de l'appel. Cela demande un Access Transformer (`META-INF/accesstransformer.cfg`) :
  l'interface `SurfaceRule` et deux constructeurs de NBT sont cachés dans le jeu.
- **Accès à `BlockPos`** : le widener de C2ME est remplacé par les méthodes publiques `getX/getY/getZ`.

## E3 : fixes-chunkio-threading-issues, fixes-general-threading-issues, fixes-worldgen-threading-issues, fixes-worldgen-vanilla-bugs

Ces quatre modules ne servent à rien seuls : ils protègent le code du jeu contre les accès depuis plusieurs fils, et
corrigent un bogue de portée de génération. Tant que le parallélisme n'est pas porté (E4 et suivants), le jeu
reste à un seul fil de génération et ils ne changent pas le monde, sauf `fixes-worldgen-vanilla-bugs`. Quelques
détails de la gestion des chunks diffèrent pourtant du jeu seul, même à un seul fil : ils sont listés plus bas
(« Repris de C2ME, visible même à un seul fil »).

### Seul changement de comportement : `fixes-worldgen-vanilla-bugs`

`ChunkStatus.STATUS_BY_RANGE` reçoit une entrée de plus (`structure_starts`, 13 au lieu de 12) : l'étape
`structure_references` lit les débuts de structure sur un anneau de chunks de plus. C'est le correctif de C2ME
(bogue du jeu, voisins de `structure_starts` jamais garantis). Conséquence : un chunk demande un anneau de voisins
de plus au même statut avant d'être généré ; le journal le dit au démarrage (« 13 chunk status ranges instead of 12 »).
Réglage : `fixesworldgenvanillabugs.enabled` (indépendant de `counters.enabled`). Défaut : actif, comme C2ME. Coût si c'est faux : une structure
différente au bord de certains chunks, au regard du jeu seul (voir `docs/mesures.md`).

### Pas porté

| Élément de C2ME | Pourquoi pas | Coût si c'est faux |
|---|---|---|
| Trace de pile enrichie par SMAP (`SMAPPool`, `SMAPSourceDebugExtension`) du générateur aléatoire contrôlé | Aide au diagnostic seulement, et dépend du format interne de Mixin. Le message d'erreur donne le fil fautif et la pile standard. | Un diagnostic moins lisible |
| `threading.checks.MixinThreadedAnvilChunkStorage` (détection de double planification, en journal seulement) | Elle vise une lambda au nom instable d'une version à l'autre. | Une double planification ne serait pas signalée au journal |
| `MixinChunk`, `MixinNoiseChunkGenerator` | Mixins vides chez C2ME. | Aucun |
| `SynchronizedCodec.ManagedLocker` | Inutilisé chez C2ME. | Aucun |
| `potentialSuspiciousSandWorldPositions` et `randomCollapsedRoofPos` du temple du désert | Non touchés par C2ME non plus ; une seule opération par structure, sur un seul fil. | Course possible si deux fils plaçaient le même temple |
| `MixinWeightedList` (mélange sur une copie) et `MixinOrder` de C2ME, portés d'abord comme `MixinShufflingList` / `MixinOrderPolicy` puis retirés | Le jeu appelle `shuffle()` sans lire son résultat (`TriggerGate`, vérifié au bytecode) : le mélange sur une copie arrête de mélanger l'ordre des tâches des villageois et des piglins. C2ME ne corrige que `OrderPolicy.SHUFFLED` du `GateBehavior`, pas cet appel. Aucune génération n'en dépend. | Deux fils qui mélangeraient la même liste : aucun cas connu (les cerveaux se jouent sur le fil serveur) ; à revoir avec le parallélisme |
| `deadlocks.MixinDataFixerType` (attente du futur du réarrangement de types de DataFixerUpper) : porté, **mais jamais appliqué sous Forge** | Sur trois essais de serveur Forge de production, sa classe cible (`com.mojang.datafixers.types.Type`) n'est jamais passée par la transformation de Mixin : le rapport « mixins applied » la donne chaque fois comme jamais chargée. Cause non établie (la bibliothèque est probablement chargée hors du chargeur qui transforme). Le Mixin reste dans la liste, sans effet. | Sans parallélisme, aucun : le correctif ne sert que si plusieurs fils attendent le même réarrangement. À reprendre à l'étape du parallélisme (autre point d'accroche, côté appelant) |
| Entrée ASM pour `SimpleStructurePiece` / `TemplateStructurePiece` (champs rendus volatils) | Jamais atteinte chez C2ME (code mort) ; gardée dans la table de `MakeVolatile` mais sans effet. | Aucun |

### Porté autrement ou corrigé

- **Drapeaux de coffre du temple du désert** : initialisés à `FALSE` et non à `null`. Chez C2ME, un `null` fait
  perdre les drapeaux relus du disque quand la structure est relancée. Le tableau du jeu (`boolean[4]`) part à
  `false` : `FALSE` est son état initial. Le tableau est construit par `ChestFlags` : un initialiseur de champ de Mixin ne peut pas écrire
  dans un tableau (« Cannot handle AASTORE », vu au premier essai sur serveur).
- **`StructureStart.references`** : atomique, comme chez C2ME, et le `PUTFIELD` du constructeur est aussi redirigé,
  sinon le compteur relu du disque repartait de zéro. Coût si c'est faux : un compteur de références d'un autre
  type que celui attendu par un mod qui lirait le champ par réflexion.
- **Générateur aléatoire du monde (`Level.random`)** : remplacé par `CheckedThreadLocalRandom` seulement pour un
  `ServerLevel`, pas pour un monde client. Un accès depuis un autre fil que celui du serveur fait planter, comme chez
  C2ME, mais le réglage `fixesworldgenthreadingissues.enforceSafeWorldRandomAccess = false` le rend tolérant
  (valeurs d'un générateur par fil). Défaut : actif comme C2ME. Coût si c'est faux : un autre mod Forge qui tire
  au hasard sur `ServerLevel.random` depuis un fil de travail ferait planter le serveur ; l'interrupteur existe pour ça.
- **`ChunkHolder.getOrScheduleFuture`** : `@WrapMethod` qui n'appelle pas l'original, au lieu de `@Overwrite` (le
  jeu ne l'écrase pas, MixinExtras fait la coordination avec d'autres mods). La planification se fait hors du verrou.
- **Champs volatils (`MakeVolatile`)** : transformation ASM faite par `MixinPlugin.preApply` sur la liste de classes de
  C2ME, en noms officiels (Mojmap). Le jeu livré n'a que les noms SRG (`f_xxxxx_`) : chaque champ est donc écrit sous
  ses deux noms, le second tiré des correspondances de Forge 1.20.1, et reconnu sous l'un ou l'autre. Les noms
  officiels sont vérifiés dans le jar du jeu par un essai unitaire ; les noms SRG, par l'essai sur un serveur Forge
  de production (classe exportée par Mixin, drapeau `volatile` lu avec `javap`).
- **Piège des pièces de forteresse / fort** : les compteurs de pièces par fil sont réinitialisés dans `resetPieces`
  aussi pour la pièce imposée, ce que C2ME ne fait pas.
- **Constructeur de `NetherFortressPieces$StartPiece`** : garde contre `null` pour la liste des pièces lors du
  chargement depuis le disque.

### Repris de C2ME, visible même à un seul fil

Ces changements sont ceux de C2ME ; ils n'altèrent pas le monde généré, mais le jeu seul ne fait pas pareil.

- **`ChunkHolder.updateFutures` (chunkio)** : la carte visible des chunks est promue (`promoteChunkMap`) au début de
  chaque mise à jour, et non seulement à la fin de `runDistanceManagerUpdates`. Un lecteur voit donc un chunk un peu plus tôt dans le même tick.
- **`ChunkHolder.getOrScheduleFuture` et `addSaveDependency` (general)** : une valeur `null` dans la table des futurs ne lève
  plus l'erreur « null value previously set for chunk status » ; un futur de remplacement est posé avant la
  planification ; l'échec d'une dépendance de sauvegarde est avalé (`exceptionally(null)`) au lieu de faire échouer
  `chunkToSave`, et l'historique de débogage `chunkToSaveHistory` n'est plus alimenté. Un échec de sauvegarde se voit
  donc avec une autre cause (NPE dans le combinateur).
- **`Level.random` d'un `ServerLevel`** : `CheckedThreadLocalRandom` lève dès qu'un autre fil que celui du serveur y
  touche, même sans accès simultané (le jeu seul ne lève que sur un accès simultané). Voir le réglage plus haut.
- **`ChunkMap.scheduleChunkGeneration`** : le compteur de profileur `chunkGenerate <statut>` n'est plus alimenté
  (`InactiveProfiler`), visible seulement avec le profileur actif.
- **`Transformation`** : la décomposition (SVD) est faite à chaque construction, y compris côté client, au lieu de
  l'être à la demande. Mêmes valeurs, un peu plus de calcul.
- **`RandomizedIntStateProvider`** : écrit sur `System.err` quand la propriété change, ce que le jeu ne fait pas.
- **`StructureCheck.featureChecks`** : table fastutil au lieu d'un `HashMap`, et sous-tables vides retirées.
- **Temple du désert** : le tableau de drapeaux est écrit par `set`, C2ME utilise `compareAndSet(index, false, valeur)` ;
  équivalent à un seul fil.
- **`CheckedThreadLocalRandom`** : le `fillInStackTrace` neutre de C2ME n'est pas repris, pas plus que le SMAP.

## E4 : rewrites-chunkio, opts-chunkio

`rewrites-chunkio` remplace le lecteur et l'écrivain de chunks du jeu (`IOWorker`) par un fil de stockage à lui ;
`opts-chunkio` choisit la compression, peut cacher l'écriture synchrone et plafonne le cache de l'écrivain du jeu.
Les fichiers de région gardent leur format : un monde écrit avec le mod se relit sans lui, et inversement.

### Pas porté

| Élément de C2ME | Pourquoi pas | Coût si c'est faux |
|---|---|---|
| `IDirectStorage` (écrire des octets déjà sérialisés) | Utilisé seulement par `threading-chunkio` et `rewrites-chunk-serializer` (étapes E5 et E9). Le fil de stockage sait déjà écrire des octets ; l'interface viendra avec eux. | Aucun avant E5 |
| Dépendance `asyncutil` (`Either`) | Licence non vérifiée (spec §10) : l'`Either` de Mojang, déjà dans le jeu, la remplace. | Aucun |
| `needsBlending` redéfini pour appeler `super` | Sans effet. | Aucun |
| Champ `world` caché dans les trois Mixins de création | Jamais lu. | Aucun |

### Porté autrement ou corrigé

- **Écriture synchrone (`sync-chunk-writes`)** : C2ME la coupe toujours, par une propriété système. Ici le jeu garde la sienne
  par défaut ; `optschunkio.hideSyncDiskWrites = true` la coupe comme C2ME. Le cahier des charges demande un arrêt brutal sans
  perte (§9.2). Un arrêt du processus ne perd pas de données déjà confiées au système ; une coupure de courant le peut si
  l'écriture n'est pas synchrone. Coût si c'est faux : un peu de latence sur le fil de stockage.
- **Lecture après écriture** : chez C2ME les écritures et les lectures sont dans deux files, et une lecture pouvait être
  traitée avant une écriture de la même chunk postée avant elle (par le même appelant) : elle répondait avec l'ancienne
  donnée. Trouvé par un essai à quatre fils ; le fil de stockage reprend maintenant les écritures en attente avant chaque lecture.
- **Fermeture** : l'attente active du fil de stockage ne regardait pas la fermeture et dormait par `parkNanos(10 µs)`, que Windows
  arrondit à plus d'une milliseconde : un essai a attendu plus de 50 secondes à la fermeture, et chaque requête après un temps
  mort attendait la fin du petit somme. Le fil vérifie maintenant la fermeture à chaque tour et est réveillé par `unpark`.
- **`close()` attend** : chez C2ME `close()` rend la main tout de suite, sans attendre l'écriture des chunks en attente
  (le fil est un démon : l'arrêt du jeu pouvait le couper avant la fin). Ici `close()` attend, comme celui du jeu.
- **`synchronize(flush)`** respecte son paramètre (C2ME force toujours la synchronisation des fichiers).
- **Erreurs de lecture** : l'erreur d'entrée-sortie est rendue telle quelle, comme celle du jeu (C2ME la rendait enveloppée).
- **Lecture d'un chunk encore en attente** : le tag rendu est une copie, comme celle de l'écrivain du jeu. Chez C2ME c'est
  l'instance mise en cache : le jeu la modifie (`ChunkStorage.upgradeChunkTag`) pendant qu'un fil de calcul la sérialise, ce qui peut
  donner une `ConcurrentModificationException` et un chunk non écrit (trouvé à la relecture du code ; test
  `editingTheTagGivenByAReadChangesNeitherTheNextReadNorTheFile`).
- **Réveil du fil de stockage** : C2ME ne le réveille que si la file était vide, et la regarde avant d'y ajouter. Le fil
  peut répondre à la dernière demande et s'endormir entre les deux : plus personne ne le réveille, et toutes les lectures
  restent sans réponse (serveur bloqué au démarrage, vu une fois sur plus de 350 ; reproduit à coup sûr par
  `aReadQueuedAsTheThreadFallsAsleepIsStillAnswered`). Ici il est réveillé à chaque ajout.
- **Fil de stockage mort** : une `Error` dans la boucle ferme le fil proprement (journal, fichiers fermés, `close()` rend la main) au lieu
  de bloquer l'arrêt du serveur pour toujours.
- **Effacement en échec** : le chunk reste marqué effacé dans le cache (une lecture ne ressuscite pas l'ancien) ; pas de nouvel essai.
- **Réglages** : `rewriteschunkio.enabled` est vrai par défaut avec au moins deux fils de calcul (c'est le `ioSystem.replaceImpl`
  de C2ME) ; le nombre de fils suit la formule d'EriPerf, et non celle de C2ME. `optschunkio.chunkDataCacheLimit` garde la valeur
  32678 de C2ME (probablement 32768 voulu ; non changé).
- **Nom des cibles** : `IOWorker`, `RegionFileStorage`, `RegionFile`, `RegionFileVersion`. Le constructeur de `RegionFileStorage` et la
  classe `IOWorker$PendingStore` sont rendus publics par le fichier d'accès.
- **Plafond du cache** : il vise une lambda du jeu (la tâche de l'écrivain), qui n'a pas de nom dans les correspondances : le Mixin
  donne son nom de développement et son nom du jeu livré.

### Repris de C2ME, visible même à un seul fil

- Le fil de stockage écrit les chunks en retard sur la demande : une lecture est servie depuis la mémoire, mais un autre programme qui lirait
  les fichiers pendant ce temps verrait l'ancienne version. Le jeu seul a le même retard avec son écrivain.
- `store` rend un futur déjà terminé : il ne dit pas que la donnée est sur disque (le jeu seul : si). `synchronize` le garantit.
- En cas d'erreur d'écriture, le chunk reste servi depuis la mémoire sans être réécrit (« TODO error retry » chez C2ME).
- Une écriture qui échoue (disque plein, erreur d'entrée-sortie) est journalisée et le chunk n'est pas réécrit, comme chez le jeu seul.
- `optschunkio.chunkDataCacheSoftLimit` / `chunkDataCacheLimit` ne bornent que l'écrivain du jeu (`rewriteschunkio` coupé) : avec le fil de
  stockage, la mémoire des écritures en attente n'est pas plafonnée (chez C2ME non plus). Les valeurs ne sont pas contrôlées l'une par
  rapport à l'autre : avec `chunkDataCacheLimit` < `chunkDataCacheSoftLimit` l'avertissement se répète.
- Couplage latent : le fil de stockage écrit la compression de `ChunkCompression.current()` ; le « stub » d'un chunk externe (plus de 255
  secteurs) prend celle du `RegionFile` (Mixin `MixinRegionFile`). Les deux suivent le même réglage ; si le Mixin ne s'appliquait pas
  avec `chunkStreamVersion` différent de -1, ces chunks deviendraient illisibles. Le rapport « mixins applied » du journal le montre.
- Fermeture : une fois `close()` commencé, une nouvelle lecture est annulée (`CancellationException`) ; une lecture ajoutée à l'instant
  où le fil finit de se vider peut rester sans réponse, et une écriture arrivée après la fermeture n'est pas écrite (`setChunkData` ne
  teste pas `closing`). Le jeu n'accède plus au stockage après `close()` ; `flush()` ne teste pas `closing` non plus. Comme chez C2ME.
- `writeFutures` est un `ObjectArraySet` : l'ajout et le retrait sont linéaires quand beaucoup d'écritures sont en attente en même temps.
  Chez C2ME aussi ; non mesuré comme un coût ici.
- Mesuré à l'E4 : au rechargement, `rewriteschunkio` actif est environ 9 % plus lent que coupé, et la lecture et
  l'écriture des régions coûtent environ le double de CPU ; `opts-chunkio` n'y ajoute rien de mesurable
  (voir `mesures.md`). Cause : le fil de stockage écrit au fil de l'eau, là où l'`IOWorker` du jeu attend un temps mort ;
  2,5 fois plus de chunks sont donc écrits pendant le chargement, pour le même total. Comme chez C2ME.

### Ajouts d'EriPerf au chargement (absents de C2ME)

- **Cartes de hauteur** : à la relecture, le jeu demande de calculer un ensemble de cartes vide, et descend quand même à
  travers l'air des 256 colonnes. `optschunkio.load` saute ce cas. Résultat identique : rien n'était écrit.
- **Comptage des palettes** : le jeu compte les blocs de chaque section relue dans une table de hachage, un accès par
  bloc ; un tableau fait le même compte pour les palettes d'au plus 256 entrées.
- **Chunks intacts** (`optschunkio.keepUnchangedChunks`, éteint par défaut) : le jeu réécrit tout chunk complet relu.
  Il n'est laissé sur disque que s'il a été lu à sa bonne place, avec sa lumière, sans conversion depuis une version
  plus ancienne, sans bloc-entité, sans entité héritée, sans structure de départ, sans donnée de mod (capacités), et
  qu'aucun autre mod n'écoute ni ne modifie la sauvegarde. Il est de nouveau marqué dès qu'un bloc ou la lumière
  change, qu'un tick en attente s'exécute, que le post-traitement enregistré est consommé, ou que le temps d'habitation
  augmente. Coût si c'est faux : un mod qui change les données d'un chunk sans le marquer perd ce changement.

## E5 : threading-chunkio

Ce que Forge ajoute au jeu (évènements publiés dans la lecture et l'écriture d'un chunk, capabilities) interdit de reprendre
le module tel quel : ce qui exécute du code de mods reste sur le fil du serveur.

### Pas porté

- `gc_free_serializer` : ne sert qu'avec `rewrites-chunk-serializer` (E9).
- `MixinChunkRegion` et l'attente différée avant le statut `FULL` : les points d'intérêt sont appliqués avant de rendre le chunk.
- `MixinSerializingRegionBasedStorage.update` : la colonne de points d'intérêt est remplie par la méthode du jeu (`readColumn`).
- Le contrôle « Already scheduled » (aide au débogage de C2ME) et `chunkToType` synchronisé (tout reste sur le fil du serveur).
- `ioSystem.recoverFromErrors`, et l'échec du chunk qui est le défaut de C2ME : sous Forge, un chunk en échec empoisonne sa
  sauvegarde, et l'arrêt du serveur peut boucler ou perdre les autres chunks. Comme le jeu seul, le chunk illisible est
  régénéré ; en plus, une ligne ERROR le dit et ses données sont copiées dans `<monde>/eriperf-unreadable-chunks/`.

### Porté autrement

- **Chargement** : au lieu de réécrire `scheduleChunkLoad`, le jeu garde ses étapes. La lecture du NBT en objets se fait sur les
  fils du mod ; son étape sur le fil du serveur reçoit le chunk déjà construit. Points d'intérêt, `AttachCapabilitiesEvent`,
  lecture des capabilities et `ChunkDataEvent.Load` sont faits à ce moment, dans l'ordre du jeu.
- **Sauvegarde au déchargement** : sont copiés sur le fil du serveur les blocs-entités, les capabilities, les ticks prévus,
  les structures et la lumière. `ChunkSerializer.write` tourne sur un fil du mod, puis la méthode `save` du jeu reprend sur le
  fil du serveur (évènement `ChunkDataEvent.Save`, écriture). `level.unload` attend ce moment : l'ordre Unload, Save, retrait
  des blocs-entités est celui du jeu, quelques millisecondes plus tard.
- **Un chargement attend la sauvegarde en cours du même chunk** (C2ME ne le fait pas et peut relire l'ancienne version).
  `/save-all flush` et l'arrêt attendent les sauvegardes en cours.
- **Raccord de terrain** : la recherche des vieux chunks est lancée au chargement, comme chez C2ME ; un chunk pour lequel elle
  n'a pas été lancée la fait à la demande comme le jeu, au lieu de répondre « non ».
- **Fil de l'écrivain du jeu** : chaque `IOWorker` a le sien ; avec `rewrites-chunkio`, aucun écrivain du jeu ne sert.

### Changements de comportement connus

- Un mod qui injecte du code dans `ChunkSerializer.read` ou `write` le verra s'exécuter sur un fil du mod, comme avec C2ME.
- Les pièces de structure d'un mod sont désormais relues hors du fil du serveur (leur écriture y reste).

## E6 : threading-worldgen et threading-lighting

### Pas porté

- `debug.StacktraceRecorder` et `MixinChunkRegion` : un outil de débogage de C2ME, éteint par défaut.
- `CurrentWorldGenState` : ne sert qu'aux optimisations d'accès aux chunks (E7).

### Porté autrement

- **Aucune méthode écrasée** : `ChunkStatus.generate` et `ChunkMap.schedule` sont enveloppés, les compteurs du mod et le
  `getOrScheduleFuture` d'E3 restent en place.
- **`SPAWN` une étape à la fois** (C2ME la lance en parallèle) : elle émet des évènements Forge d'apparition, que les mods
  reçoivent aujourd'hui un par un. Une étape ajoutée par un autre mod est traitée de même.
- **Chargement** : un `schedule(EMPTY)` demandé hors du fil du serveur y est renvoyé.
- **Annulation** : le `ChunkHolder` est laissé sur le chunk jusqu'au départ de l'étape, au lieu d'être passé d'une
  lambda à l'autre (leurs noms et l'ordre de leurs paramètres diffèrent entre le jeu de développement et le jeu livré).
- **`FULL` sans verrou ni place d'exécution** (C2ME garde les deux) : l'étape ne fait que passer la main au fil du
  serveur, et un mod qui demande un chunk voisin depuis un évènement de chargement gelait le serveur. La promesse se
  termine sur le fil du serveur, comme dans le jeu.
- **Lecture des chunks sur des fils à part** (module `rewrites-chunkio`) : les étapes de génération attendent ces
  lectures (raccord de terrain, structures) et pouvaient occuper tous les fils dont les lectures avaient besoin.
- **Ordonnanceur** : une étape dont les voisins sont pris est mise de côté et les suivantes passent ; C2ME arrête la
  distribution à cette étape. Une étape qui lève une exception rend ses chunks (chez C2ME ils restent pris).
- La file « une étape à la fois » remplace la bibliothèque `asyncutil`.
- Les étapes de lumière ne rendent plus de place d'exécution qu'elles n'ont pas prise (C2ME élargit sa limite à chacune).
- **Dépendances** : `threading-worldgen`, `threading-chunkio` et `threading-lighting` se coupent quand un correctif qui
  les protège est coupé. Chez C2ME les correctifs ne peuvent pas l'être. `fixes-worldgen-vanilla-bugs` reste
  désactivable : il ne protège aucun fil.

### Changements de comportement connus

- Les étapes de génération s'exécutent sur plusieurs fils à la fois : un mod qui ajoute une décoration, une structure ou un
  générateur non prévu pour cela peut échouer. `threadingworldgen.allowThreadedFeatures=false` remet les décorations une
  par une ; `threadingworldgen.enabled=false` rend la génération du jeu.
- Un évènement Forge émis pendant la génération peut être reçu sur plusieurs fils en même temps, y compris les
  évènements d'apparition des créatures de structures posées par les décorations ; seuls ceux de l'étape `SPAWN` restent
  un à un.

## E7 : opts-scheduling et opts-chunk-access

### Pas porté

- `ordering.player_move` : commenté dans C2ME, sa configuration ne charge rien.
- `Canary` et `Radium` réécrivent `ServerChunkCache.getChunk` : les deux Mixin d'EriPerf sur cette méthode passent
  devant (priorité 1100), faute de quoi le jeu ne démarre pas. La copie de la liste des distances à mettre à jour
  enveloppe l'appel au lieu de le rediriger, Canary le redirigeant aussi.
- Comme C2ME pour Lithium, `mods.toml` désactive `mixin.world.player_chunk_tick` de Radium (Canary n'a pas ce Mixin).

### Porté autrement

- **Le passage au chunk complet reste dans la file du jeu** (C2ME l'exécute tout de suite) : il émet `ChunkEvent.Load`, et
  un mod qui demande un chunk à ce moment-là rentrerait dans la mise à jour des tickets en cours. Les trois autres petites
  étapes et la mise en tick des entités sont exécutées tout de suite, comme dans C2ME, sans écraser de méthode.
- **Chunks à décharger** : une table ordonnée de fastutil remplace celle de C2ME, qui repose sur un `HashSet`.
- **Sauvegarde `ENHANCED`** : seules les écritures du drapeau « à sauvegarder » mettent un chunk en file (C2ME écoute aussi
  les lectures). `/save-off` arrête aussi cette sauvegarde, ce que C2ME ne fait pas. Un chunk qui change sans cesse
  est écrit 60 s après son premier changement (trois fois `autoSaveDelayMillis`) : C2ME ne l'écrit qu'à la sauvegarde
  complète. Le délai ne descend pas sous 10 s, l'intervalle que le jeu impose entre deux écritures d'un chunk.
- **Tâches pendant les ticks** : C2ME et le mod comptent l'intervalle depuis la fin de la tâche. Le mod plafonne en plus
  le temps qu'un tick y passe (`optsscheduling.midTickChunkTasksBudget`, 5 ms) : C2ME n'a pas de total, et un tick où
  les occasions sont nombreuses peut alors enchaîner les tâches tant qu'il en attend. Mesuré en vol sur serveur
  intégré : jusqu'à 1 757 tâches dans un tick, 75 ms sur 93.
- **Entités lues** : construites parmi les tâches de chunk comme dans C2ME, mais le `flush` du stockage des entités
  exécute celles qui attendent encore, comme le jeu le fait avec sa propre file. La boucle de sauvegarde de C2ME
  (`ITryFlushable`) n'est donc pas portée : `saveAll` du jeu se termine seul.
- **Chunk demandé depuis un autre fil** : un ticket est posé même si le chunk est déjà voulu par le jeu, qui peut y
  renoncer avant qu'il soit prêt. La liste des voisins d'une étape de génération n'est utilisée que pour le même monde
  (C2ME ne compare pas les dimensions). Voisin présent mais pas assez avancé : la réponse est « absent » si la demande
  ne veut pas le créer (C2ME attend, et peut ne jamais finir) ; sinon la demande part quand même, avec une ligne
  d'avertissement au journal.
- **Ticket d'une demande pendant l'arrêt** : gardé, comme celui que le jeu pose pour ces demandes. C2ME le laisse
  retirer à chaque tour de l'arrêt : la demande échoue, et depuis une étape de génération l'arrêt ne finit plus.
- **Mod `dimthread`** : `optsscheduling.midTickChunkTasks` est coupé.

### Changements de comportement connus

- **Tâches de chunk pendant les ticks : coupées par défaut**, à l'inverse de C2ME. Mesuré en vol sur un monde
  pré-généré, serveur dédié avec un autre mod installé (5 passes par réglage, entrelacées, médianes) : sans elles, tick
  médian 21,5 ms et 99e centile 46 ms ; avec elles plafonnées à 5 ms, 27,4 et 60 ms. En terrain neuf, les compteurs de
  terrain sont à égalité et le tick est un peu plus court sans elles (99e centile 31 ms contre 37).
  `optsscheduling.midTickChunkTasks = true` les remet : des tâches de chunk s'exécutent alors au milieu des ticks
  d'entités, de blocs et de chunks, et un tick peut durer plus longtemps pendant que des chunks arrivent. Ce que les
  couper peut coûter, non mesuré : sur un serveur dont les ticks sont pleins, des chunks qui arrivent plus tard.
- **Déchargement : étalé comme dans le jeu**, à l'inverse de C2ME qui décharge tout dans le tick. Mesuré au rechargement
  sur serveur dédié : les ticks les plus lents passaient de 54 à 78 ms avec le déchargement de C2ME, au même débit.
  `optsscheduling.unloadAllAtOnce = true` le remet ; la sauvegarde du mode `VANILLA` (20 chunks par tick au plus) ne
  s'arrête alors plus quand le tick est en retard. Coût si c'est faux : des chunks gardés un peu plus longtemps en
  mémoire.
- En mode `ENHANCED`, un chunk est écrit quand il n'a plus changé depuis 20 s et que le serveur a du temps libre. Un
  serveur qui n'en a jamais n'écrit qu'aux déchargements et aux sauvegardes complètes (tous les 6000 ticks, soit
  5 minutes à 20 ticks par seconde).

## E8 : notickvd et client-uncapvd

### Pas porté

- `NoTickChunkSendingInterceptor` (un point d'accroche qui répond toujours « oui »), `MixinPlayerManager` (vide), le
  filtre de sauvegarde (désactivé dans C2ME) et l'ordonnanceur `noThreadScheduler`, jamais alimenté.
- Le curseur de Sodium : porté à E10 pour son équivalent Forge, Embeddium (voir plus bas).

### Lumière des chunks lointains

Un chunk lointain est envoyé dès qu'il est complet, et il ne ticke pas : d'après le code du jeu, une lumière calculée
après l'envoi ne lui est pas diffusée. Comparaison des niveaux de lumière entre serveur et client, aux bords des chunks
envoyés (détail dans `mesures.md`) : les écarts ne sont pas plus fréquents qu'avec le jeu seul, mais de nature
différente (il manque de la lumière de bloc, là où le jeu seul en garde un niveau de trop). La correction n'est donc pas
jugée nécessaire. `notickvd.ensureChunkCorrectness=true` renvoie le chunk quand il entre dans la distance de simulation
(effet sur ces écarts non essayé).

### Porté autrement

- **Un anneau de plus** : les chunks lointains sont chargés jusqu'à la distance de vue + 1, comme le fait le jeu. C2ME
  s'arrête à la distance de vue ; le client ne dessinant un chunk que si ses voisins sont là, on voyait un chunk de
  moins qu'avec le jeu seul (mesuré sur le portage sans cet anneau : 84 chunks sur 7 873 manquaient à vue 48).
- **Positions des joueurs** : le fil de calcul tient sa propre liste au lieu de lire celle du jeu pendant que le fil du
  serveur la modifie.
- **Envoi** : l'envoi au tick est retiré sans écraser la méthode. Avec `ensureChunkCorrectness`, le second envoi ne
  redit pas `ChunkWatchEvent.Watch` aux mods. En mode de compatibilité, un joueur parti entre-temps n'est pas servi.
- `simulation` et `vue` sont redirigées par des injections annulables, sans `@Overwrite`.
- **Curseur du client** : changé avant la lecture des options. C2ME le change après : d'après l'ordre du code, une
  distance au-delà de 32 ne serait pas gardée d'un lancement à l'autre.
- **Simulation plus grande que la vue** : les tickets des joueurs s'arrêtent à la plus petite des deux, comme avec le
  jeu seul. C2ME les pose jusqu'à la distance de simulation : baisser la vue n'allège alors plus le serveur.
- **Ce qui ticke** : le second suivi de distances du jeu (`TickingTracker`) est gardé. C2ME le remplace par un suivi
  vide et se fie au niveau du chunk : un chunk demandé par un ticket simple (`addTicket`, comme le font des mods pour
  charger sans faire ticker) se met alors à ticker, entités comprises à partir du niveau 31. Ici, comme dans le jeu
  seul, seuls les tickets des joueurs, les tickets de région et les chunks forcés font ticker.
- **Fil de calcul** : il reçoit les actions du serveur par lots d'un tick. Un joueur qui change de chunk ne peut pas
  être vu parti sans être arrivé, ce qui ferait lâcher tous ses chunks lointains.
- **Ticks forcés (propre à Forge)** : un ticket de ce genre sur un chunk seulement chargé n'y fait rien apparaître,
  comme avec le jeu seul.
- La formule du plafond ne tient pas compte des JVM OpenJ9.

### Défauts connus de C2ME, repris tels quels

- Un chunk est envoyé dès qu'il est chargé. Une structure de mod dont un bloc-entité n'est créé qu'au premier tick ne
  le montre qu'au renvoi du chunk.

## E9 : rewrites-chunk-serializer

Éteint par défaut (`rewriteschunkserializer.enabled=true` l'allume) : C2ME le dit expérimental et le laisse éteint.
Demande `rewrites-chunkio`. Incompatible avec `architectury`, comme chez C2ME. Il sert à toutes les sauvegardes de
chunk, y compris celles faites sur les fils du mod au déchargement (`threading-chunkio`), comme chez C2ME.

### Porté autrement

- **Écrit directement** : l'en-tête, les sections (palettes, biomes, lumière), les blocs-entités, les entités et les
  masques de creusement des proto-chunks, les post-traitements et les cartes de hauteur. Le reste (`blending_data`,
  `below_zero_retrogen`, `UpgradeData`, ticks, structures, `ForgeCaps`) est construit par le jeu puis recopié : rare, ou
  façonné par Forge et les mods.
- C2ME écrit les données de mise à niveau sous le nom `upgrade_data`, que le jeu ne relit pas ; ici `UpgradeData`.
- La clé `C2ME` que C2ME ajoute à chaque chunk n'est pas écrite.
- **Données de mods** : ce chemin ne construit pas la balise qu'attend `ChunkDataEvent.Save` et n'envoie pas
  l'évènement. Le module garde donc le sérialiseur du jeu, et le dit au journal avec la raison, quand :
  - un autre mod écoute `ChunkDataEvent.Save` (vu dans le bus de Forge, à chaque sauvegarde) ;
  - un autre mod a un Mixin dans `ChunkSerializer` ou `ChunkStorage`, ou sur la méthode `save` de `ChunkMap`.
  Dans un modpack où un mod écoute cet évènement, le module ne fait donc rien.
- Un fournisseur de capability qui lève une exception perd ses seules données, comme avec le jeu.

### Limites

Ne sont pas vus : un mod qui modifie le bytecode sans Mixin, un Mixin qui n'ajoute rien qu'à l'initialisation d'une
classe, et un changement des codecs par lesquels le jeu écrit les états de bloc ou les biomes.

## E10 : compatibilité

- **Une étape une par une, au choix** (`threadingworldgen.oneAtATime`, propre à EriPerf) : C2ME ne sait remettre en file
  que les décorations (`allowThreadedFeatures`). Un mod qui ne supporte pas le parallélisme à une autre étape
  obligeait à couper toute la génération parallèle. Coût si c'est faux : un réglage inutile.
- **Curseur d'Embeddium** : le plafond de 32 chunks de sa page de réglages est remplacé par celui du mod, comme C2ME
  le fait pour Sodium. L'accroche n'est pas obligatoire (`require = 0`) : une version d'Embeddium qui nommerait sa
  méthode autrement garde sa limite, sans erreur. Essayé avec Embeddium 0.3.31 : le curseur montait à 45 sur la
  machine d'essai, la distance de simulation restant à 32.
