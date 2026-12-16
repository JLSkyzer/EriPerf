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
