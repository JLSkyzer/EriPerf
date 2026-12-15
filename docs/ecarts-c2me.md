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
