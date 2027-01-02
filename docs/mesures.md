# Mesures

## Bases, serveur dédié (13/12/2026)

Point de départ, **sans aucune optimisation** : le mod ne fait encore qu'écrire une ligne au démarrage.

- Machine : Ryzen 7 5800X (8 cœurs, 16 processeurs logiques), 32 Go, Windows 11, SSD SATA. PC au repos.
- Minecraft 1.20.1, Forge 47.4.23 (environnement de développement), Java 17.0.21, G1.
- Serveur dédié sans client, monde normal, graine `4815162342`, view-distance 12, `sync-chunk-writes=true`.
- Outil : `tools/bench.ps1` (modes `gen` puis `reload` sur le même monde). Chauffes non comptées.
- Débit d'un lancement : total des chunks mesurés divisé par le total des secondes mesurées.

| Situation | Mémoire | Passage 1 | Passage 2 | Par passe (min à max) | Tick p95, pire passe |
|---|---|---|---|---|---|
| Génération de terrain neuf (22 368 chunks) | 4 Go | 73,7 chunks/s | 77,1 chunks/s | 65 à 80 | 13 à 20 ms |
| Rechargement (44 736 chunks) | 4 Go | 605 chunks/s | 593 chunks/s | 519 à 697 | 75 à 80 ms |
| Génération de terrain neuf | 8 Go | 82,0 chunks/s | 80,1 chunks/s | 76 à 83 | 12 à 16 ms |
| Rechargement | 8 Go | 695 chunks/s | 683 chunks/s | 603 à 795 | 101 à 115 ms |

Lecture :

- À 4 Go, on retrouve les chiffres de départ du cahier des charges (génération 56 à 84, rechargement 540 à 740).
- De 4 à 8 Go : environ + 7 % en génération (sous le seuil de 10 %, donc pas concluant) et + 15 % au rechargement.
- **Au rechargement, 100 % des chunks relus sont réécrits** sur disque alors que rien ne les modifie.
- Objectifs recalculés sur les bases à 8 Go (environ 81 et 689 chunks/s) : génération × 2,5 ≈ 200 ;
  rechargement × 1,4 ≈ 965.

Limites : les fichiers relus venaient d'être écrits (disque « chaud ») ; aucun client ; aucun autre mod.
Une compilation d'un autre projet a chevauché le tout début du premier lancement à 4 Go : sa première passe mesurée
(65 chunks/s) est plus basse que les suivantes (75 à 80), et son total sous-estime peut-être un peu le débit.

## Bases, mini PC : serveur dédié et solo (13/12/2026)

Deuxième banc d'essai, pour mesurer sans occuper le PC de travail. Toujours **sans aucune optimisation**. Ses chiffres
ne se comparent qu'entre eux, pas à ceux du Ryzen 7 5800X ci-dessus.

- Machine : Ryzen 7 PRO 6850U (processeur de portable, 8 cœurs, 16 processeurs logiques), puce graphique intégrée
  Radeon, 28 Go utilisables, Windows 11, mode d'alimentation « utilisation normale ». Des services web au repos tournent
  à côté (0 à 23 % de processeur relevés avant chaque lancement).
- Même version, même graine, mêmes outils ; `-Xmx8G`, trois lancements par situation. En solo, le client ouvre une
  fenêtre (1280 × 720) dans la session Windows et rend avec la Radeon (OpenGL 4.6, pas en logiciel).

| Situation | Passage 1 | Passage 2 | Passage 3 | Écart | Par passe (min à max) | Tick p95 |
|---|---|---|---|---|---|---|
| Serveur, génération (22 368 chunks) | 73,7 | 70,5 | 72,0 | 4,5 % | 67 à 77 | 14 à 16 ms |
| Serveur, rechargement (44 736 chunks) | 571 | 540 | 508 | 13 % | 422 à 743 | 50 à 135 ms |
| Solo, génération | 51,5 | 44,1 | 55,7 | 26 % | 29 à 56 | 36 à 42 ms |
| Solo, rechargement | 71 | 94 | 100 | 41 % | 61 à 138 | 49 à 51 ms |

Débits en chunks/s. Aucune passe rejetée.

| Solo, images par seconde | Passage 1 | Passage 2 | Passage 3 |
|---|---|---|---|
| Pendant la génération : moyenne (1 % les plus lentes) | 164 (25) | 176 (28) | 212 (28) |
| Pendant le rechargement | 190 (66) | 222 (67) | 245 (73) |

Lecture :

- **La génération sur serveur est la seule mesure assez stable pour juger un gain de 10 %** sur cette machine.
- **Le solo ne l'est pas encore.** Le débit et les images par seconde montent d'un lancement au suivant ; le passage 2
  en génération contient en plus une passe isolée à 29 chunks/s (206 s au lieu d'environ 110). Cause non identifiée.
  Il faudra plus de passages, ou trouver la cause, avant de comparer avec et sans le mod.
- Au rechargement en solo, le débit est environ 6 fois plus bas que sur le serveur dédié, alors que le processeur
  n'est occupé qu'à 3,4 cœurs et que le tick p95 reste à 50 ms : il semble limité par le rythme des ticks plutôt que
  par le calcul (non vérifié).
- Un monde généré là avant les décorations est identique, au bloc près, à deux mondes du PC principal de même graine.

## Variation du jeu contre lui-même (13/12/2026)

Avant de comparer le mod au jeu, on compare le jeu à lui-même : mêmes graine et rectangle (64 × 64 chunks), ordres de
demande et nombres de fils différents, aucune optimisation. Outil : `tools/bench.ps1 -Mode window`, puis
`gradlew compareWorlds`.

| Dimension | Avant les décorations (`CARVERS`) | Monde terminé (`FULL`) |
|---|---|---|
| Overworld | identique | blocs : jusqu'à 987 368 différents (3 434 chunks) ; biomes et structures égaux |
| Nether | 2 cellules de biome et 19 blocs différents | blocs : jusqu'à 1 437 131 ; les mêmes 2 cellules de biome |
| End | identique | blocs : jusqu'à 1 337 (14 chunks) ; biomes et structures égaux |

Causes relevées :

- **Décoration** : arbres, poches de minerai et grottes luxuriantes débordent sur les chunks voisins, leur résultat
  dépend de l'ordre de génération.
- **Biomes à égalité** (Nether) : la recherche de biome du jeu garde le dernier résultat de chaque fil
  (`Climate.RTree`), qui tranche entre deux biomes à égalité. Cause probable : les deux cellules oscillent entre deux
  valeurs d'un lancement à l'autre.
- **Structures** : le drapeau « spawner posé » (`hps`) d'un puits de mine est écrit pendant la décoration.

Conséquences sur la comparaison :

- Avant les décorations, elle reste exacte au bloc près : une valeur qu'aucune référence n'a produite échoue. Le
  Nether demande plusieurs références (avec 3, chacun des 4 mondes essayés passe contre les 3 autres).
- Sur le monde terminé, la tolérance position par position est le bruit mesuré entre références : un défaut
  dispersé passe inaperçu (sur la graine 2, la marge entre la tolérance et l'écart ordinaire du candidat est d'environ
  **150 000 blocs** dans l'Overworld et **200 000** dans le Nether). La comparaison avant décorations est la vraie
  garantie pour le terrain.
- Un défaut **systématique** est attrapé par le recensement, qui compte les blocs de chaque état et les blocs-entités
  de chaque forme : le compte du candidat doit rester dans l'intervalle des références, à une marge près (pour un
  état : `max(128, 3 × étendue, 14 × √compte)`). Vérifié : le minerai de diamant changé en émeraude échoue, alors que
  la comparaison position par position l'acceptait. Aucun faux échec sur les mondes du jeu seul relevés ici ; la
  marge est réglée sur ces mêmes mondes (deux graines, une zone).
- Toutes les données d'un chunk sont comparées, sauf `LastUpdate` et `InhabitedTime` : post-traitements, masques de
  grottes et ticks programmés (sans leur délai restant), et toute clé inconnue, strictement égale.
- Un monde enregistré puis relu se compare avec `--snapshot EXACT` à une seule référence : tout est strict, lumière,
  entités entières et délais des ticks compris. Essayé sur une copie ; pas encore sur un monde relu puis réécrit par
  le jeu.

**Condition d'emploi sur le monde terminé** : les références doivent comprendre un monde généré avec la même sorte
d'ordre de demande que le candidat (l'ordre par défaut, ou un ordre mélangé). En retirant tour à tour chaque monde
des quatre du jeu seul, le monde à l'ordre par défaut échoue contre trois ordres mélangés (jusqu'à 10 % au-dessus de
la tolérance en blocs) ; les mondes à ordre mélangé passent, sauf un cas dans le Nether, sur une cellule de biome à
égalité que les trois autres n'avaient pas. Ces échecs sont à tort ; la tolérance n'est pas élargie pour autant.

- Demander les chunks **dans le même ordre** ne suffit pas : deux générations identiques de l'Overworld diffèrent
  encore de 630 772 blocs (3 041 chunks). Aucune comparaison stricte du monde terminé n'est donc possible en
  régénérant. Pour les optimisations de lecture et d'écriture, relire un monde enregistré reste comparable au bloc
  près (rien n'est régénéré).

### Deuxième graine (2718281828)

Même rectangle, mêmes outils : 4 mondes terminés et 4 avant décorations, pour l'Overworld et le Nether.

| Dimension | Avant les décorations (chacun contre les 3 autres) | Monde terminé (1 contre 3 références) |
|---|---|---|
| Overworld | les 4 identiques | conforme : 1 295 017 blocs différents, 1 448 348 tolérés ; biomes et structures égaux |
| Nether | les 4 conformes (des cellules de biome diffèrent entre références) | conforme : 2 563 393 blocs différents, 2 767 342 tolérés |

Limites : deux graines, une seule zone, sans zone choisie pour ses structures.

## Vérification en une commande (13/12/2026)

`tools/check-world.ps1` enchaîne les étapes ci-dessus. Essayée sur la seconde machine, sur les trois dimensions, avant
les décorations et sur monde terminé, avec le mod (qui ne change encore rien) contre trois références sans lui.

- Cinq cas sur six conformes au premier passage. Le sixième (Nether terminé) a **échoué à tort** sur une seule cellule
  de biome : à cet endroit deux biomes sont à égalité (`nether_wastes` ou `crimson_forest` selon le lancement), et les
  trois références étaient tombées sur le même.
- Les biomes étant fixés avant les décorations, les références de l'autre instantané comptent maintenant aussi, **pour
  les biomes seulement** (option `--biome-ref`). Le même monde passe. Le risque d'un échec à tort de cette sorte
  baisse, il ne disparaît pas.
- Trois mondes abîmés exprès sont refusés : eau changée en pierre (avant décorations), minerai de diamant changé en
  émeraude (monde terminé, vu par le recensement), biome du Nether changé.

## Jar sur un serveur Forge de production (13/12/2026)

Jar construit (`eriperf-forge-1.20.1-0.1.0.jar`) posé dans un serveur Forge 47.4.23 installé par l'installeur
officiel, sans environnement de développement.

- Avec le mod : chargé, Mixin appliqué (ligne « EriPerf: mixins applied », donc la table des noms de production est
  bonne), démarrage et arrêt propres, aucune ligne ERROR ni FATAL.
- Avec `-Deriperf.disabled=true` : chargé, Mixin non appliqué, aucune ligne ERROR ni FATAL.

Cet essai ne mesure aucun débit et ne compare pas le monde.

## E1 : monde, serveur de production et coût du socle (15/12/2026)

Mod d'E1 (`5780566`) : configuration, modules, compteurs, commande `/eriperf`. Aucun calcul n'est changé ni mis en
parallèle. Mini PC, Forge 47.4.23, Java 17.0.21.

- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations et terminé, contre les références sans
  le mod : **6 cas sur 6 conformes**. MixinExtras est bien active en développement (première ligne
  « Initializing MixinExtras » des journaux).
- **Serveur Forge de production** (installé par l'installeur officiel, jar construit) : monde neuf, relu, puis mod
  désactivé par `-Deriperf.disabled=true` : trois démarrages et arrêts propres, aucune ligne ERROR ni FATAL ;
  929 chunks générés, 15 743 étapes terminées, aucune restée ouverte ; au rechargement, 929 chunks lus du disque et
  1047 écritures sur 1068 sont des réécritures.

**Coût en débit** : serveur dédié, `-Xmx8G`, essais seuls sur la machine, trois paires sans et avec le mod, ordre
inversé à la deuxième. Sans le mod : `BENCH_WITHOUT_MOD=true`, et le journal ne porte pas « mixins applied ».

| chunks/s, un nombre par lancement | Sans le mod | Avec le mod | Écart des moyennes |
|---|---|---|---|
| Génération, tous les lancements | 38,9 · 39,2 · 39,7 | 40,1 · **35,1** · 39,4 | -2,7 % |
| Génération, sans le lancement perturbé | 38,9 · 39,2 · 39,7 | 40,1 · 39,4 | +1,2 % |
| Rechargement | 405,7 · 410,3 · 415,2 | 406,2 · 399,2 · 427,8 | +0,2 % |

**Aucun coût mesurable.** Les lancements non perturbés d'un même cas s'écartent d'environ 2 % en génération et 7 % au
rechargement : un coût plus petit que cela ne se verrait pas.

Le lancement à 35,1 est écarté à la lecture des relevés, après coup : à son premier passage la machine était chargée à
77 % dont 19 % par le jeu (ailleurs : 26 à 29 % de charge, dont 23 à 26 % pour le jeu), et le jeu n'a obtenu que 3,0
cœurs au lieu de 4,0. La cause extérieure n'est pas identifiée. `tools/bench.ps1` ne rejette pas un tel passage : à
corriger avant de mesurer le premier gain.

## E2 : monde et gain des quatre modules d'optimisation (15/12/2026)

Mod d'E2 (`17951e2`) : `opts-math`, `opts-worldgen-general`, `opts-worldgen-vanilla`, `opts-allocs`. Mini PC, Forge
47.4.23, Java 17.0.21, serveur dédié, `-Xmx8G`, essais seuls sur la machine (verrou sensible).
Aucun calcul n'est encore mis en parallèle.

- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations et terminé, contre les références sans
  le mod : **6 cas sur 6 conformes**. Chaque monde candidat a appliqué les 18 Mixins (rapport « mixins applied: 18 of
  18 » lu dans les six journaux). La zone comparée n'a pas été choisie pour contenir de l'abîme profond ou des nappes
  de lave : la réécriture des nappes est aussi vérifiée par lecture du code du jeu (voir `ecarts-c2me.md`).
- **Serveur Forge de production** (jar construit) : monde neuf puis relu, 18 Mixins sur 18 appliqués, aucune ligne
  ERROR ni FATAL.

**Gain** : le mod avec les quatre modules coupés (`BENCH_ERIPERF`, « sans ») contre le mod complet (« avec »), trois
paires, ordre inversé à la deuxième. Le CPU par chunk est celui des fils de génération (`Worker-Main`) : cœurs moyens
× secondes ÷ chunks.

| Génération | Sans les quatre modules | Avec les quatre modules | Écart des moyennes |
|---|---|---|---|
| chunks/s, un nombre par lancement | 39,6 · 40,0 · 39,9 | 43,2 · 42,5 · 43,6 | **+8,1 %** |
| CPU de génération par chunk (ms) | 89,7 · 89,0 · 89,2 | 85,9 · 86,3 · 85,6 | **-3,8 %** |
| Rechargement, chunks/s | 431,8 · 412,9 · 409,9 | 418,5 · 413,8 · 409,3 | -1,0 % (bruit) |

Aucune des trois paires ne se recouvre : l'écart entre lancements d'un même cas est d'environ 1 %, le gain en est
bien distinct. Le débit gagne plus que le CPU ne baisse ; l'écart n'est pas expliqué (le ramasse-miettes n'a pas été
relevé). Au rechargement, un passage par cas a été rejeté pour charge extérieure (6 et 7 % de la machine) mais compté
dans la moyenne : l'écart de -1,0 % est dans le bruit.

**Quel module** : un lancement par module, les trois autres coupés, comparé à la moyenne « sans » (génération).

| Module seul | chunks/s | Écart | CPU par chunk (ms) | Écart |
|---|---|---|---|---|
| `opts-math` | 39,7 | -0,4 % | 89,7 | +0,4 % |
| `opts-worldgen-general` | 39,5 | -0,8 % | 89,7 | +0,4 % |
| `opts-worldgen-vanilla` | 39,5 | -0,9 % | 89,8 | +0,6 % |
| `opts-allocs` | 43,0 | **+7,9 %** | 86,0 | **-3,7 %** |
| `opts-allocs`, sans ses étiquettes NBT | 43,2 | +8,4 % | 87,2 | -2,3 % |

**Tout le gain mesuré vient de `opts-allocs`**, et pas de ses étiquettes NBT : il reste le texte des identifiants, les
règles de surface, `MaterialRuleList` et le `BitSet` des filons, sans que la mesure les sépare. Les trois autres
modules ne se distinguent pas du bruit sur cette machine et cette zone : un gain de l'ordre de 1 % ne se verrait pas.
Un seul lancement par module : ces lignes donnent un ordre de grandeur, pas une moyenne.

Le rejet des passages perturbés par une charge extérieure (corrigé pour E2, voir le lancement écarté d'E1) a servi :
aucun passage de génération n'a été rejeté, la charge extérieure maximale relevée est de 4 %.

## E3 : monde, serveur de production et coût des quatre modules `fixes-*` (16/12/2026)

Mod d'E3 : `fixes-chunkio-threading-issues`, `fixes-general-threading-issues`, `fixes-worldgen-threading-issues`,
`fixes-worldgen-vanilla-bugs`. Mini PC, Forge 47.4.23, Java 17.0.21, serveur dédié, `-Xmx8G`, essais seuls sur la
machine (verrou sensible). Aucun calcul n'est encore mis en parallèle : les trois premiers modules ne protègent que
contre un partage entre fils qui n'existe pas encore.

- **Serveur Forge de production** (jar construit, structures forcées dans un monde neuf : forteresse, manoir,
  monument, igloo, cabane de sorcière, villages, avant-postes, bastion, portail en ruine, ville de l'End ; un
  villageois et un `item_display` invoqués ; monde relu) : aucune ligne ERROR ni FATAL ; **49 Mixins sur 50
  appliqués** ; 20 champs rendus volatils (rapport « fields made volatile: 20 », les noms de production SRG sont bien
  trouvés). Le Mixin `MixinDataFixerType` ne s'applique pas sous Forge (la classe `Type` de DFU n'est pas
  transformée ; cause non établie, voir `ecarts-c2me.md`) : sans effet tant qu'aucun calcul n'est parallèle. Deux
  « Failed to place structure » de la commande d'essai, structures non identifiées, non étudiés.
- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations et terminé, quatre modules actifs
  (`vanilla-bugs` compris : « 13 chunk status ranges instead of 12 » dans les journaux) contre les références sans le
  mod : **6 cas sur 6 conformes** (départs et références de structures : 0 chunk différent ; biomes : 0 ; blocs : le
  bruit connu entre références). Le passage avec `vanilla-bugs` coupé seul n'a pas pu être fait (un autre
  Minecraft tournait, code 3) et n'a pas été relancé : le passage actif étant conforme, il n'apprend rien de plus sur
  le monde.

**Changement de comportement de `vanilla-bugs`** : la table des plages de statut de chunk reçoit `STRUCTURE_STARTS`
(13 plages au lieu de 12) : l'étape des références de structures a besoin des départs jusqu'à 8 chunks, mais la
table du jeu s'arrête une entrée trop tôt et le dernier anneau reçoit `empty`. Conséquence : chaque portée de ticket
grandit d'un cran et un anneau de chunks de plus est chargé autour d'une zone générée. Dans la zone comparée
(64 × 64 chunks, trois dimensions) il n'a produit aucune différence mesurable. Il se coupe seul
(`fixesworldgenvanillabugs.enabled`), de même que `enforceSafeWorldRandomAccess` (voir README).

**Coût** : le mod avec les quatre modules coupés (« sans ») contre le mod complet (« avec »), et le mod sans seulement
`vanilla-bugs` (« sansbugs »). Trois lancements par cas, 22 368 chunks générés et 44 736 relus par lancement, aucun
rejeté, charge extérieure maximale 3 % (5 % au rechargement). Cœurs de génération : CPU par chunk des fils `Worker-Main`.

| Génération | Sans | Sans bugs vanilla | Avec |
|---|---|---|---|
| chunks/s, un nombre par lancement | 43,4 · 43,2 · 44,0 | 42,3 · 42,5 · 41,9 | 42,6 · 42,8 · 43,4 |
| Moyenne | 43,5 | 42,2 (-3,0 %) | 42,9 (-1,4 %) |
| CPU par chunk (ms), moyenne | 85,4 | 86,9 (+1,8 %) | 86,7 (+1,5 %) |

| Rechargement | Sans | Avec | Écart |
|---|---|---|---|
| chunks/s | 411,0 · 409,4 · 404,6 | 395,2 · 407,2 · 401,0 | -1,8 % |
| CPU par chunk (ms), moyenne | 2,2 | 2,3 | +4,3 % |

**Coût faible, de l'ordre de 1 à 2 % en génération et d'environ 2 % au rechargement, à la limite de ce que la mesure
distingue.** Les lancements d'un même cas s'écartent de 1 à 2 % ; les plages « sans » et « avec » se recouvrent en
génération (43,4 dans les deux) et au rechargement. Le sens est constant sur les trois lancements (CPU plus haut,
débit plus bas) mais l'ampleur n'est pas établie. `vanilla-bugs` n'est pas en cause : le cas où il est seul coupé est
plus lent que le cas complet, ce qui montre le bruit de la mesure plutôt qu'un effet. Le coût attendu (volatils,
vérifications de fil, structures synchronisées) ne rapporte rien à un seul fil : il se justifie quand la génération
sera parallèle (E4 et suivants).

## E4 : disque, aller-retour, arrêt brutal et coût de `rewrites-chunkio` et `opts-chunkio` (16/12/2026)

Mod d'E4 : `rewrites-chunkio` (fil de stockage de C2ME, remplace `IOWorker` pour le stockage des chunks, des entités
et des points d'intérêt) et `opts-chunkio` (compression, écriture synchrone, plafond de cache ; coupés par défaut sauf
le plafond de cache). Mini PC, Forge 47.4.23, Java 17.0.21, serveur dédié, `-Xmx8G`, essais de mesure seuls sur la
machine (verrou sensible). Un seul fil de génération travaille encore à la fois : le fil de stockage ne gagne rien
avant le calcul parallèle des étapes suivantes, ce qui est mesuré ici est donc son **coût**.

**Serveur Forge de production** (jar construit ; 3 dimensions, 9 fils de stockage : chunks, entités et points
d'intérêt de chaque dimension) : **46 Mixins sur 57 appliqués**, tous ceux d'E4 compris (`rewriteschunkio` : six,
`optschunkio.cache.MixinIOWorker` : un) ; les deux Mixins de compression et d'écriture synchrone sont coupés par
défaut et ne sont donc pas appliqués. Aucune ligne grave dans aucun essai ci-dessous.

- **Aller-retour contre le jeu** (monde A fait par le jeu seul ; B relu et complété avec le mod, C relu et complété
  par le jeu seul, D et E relus une seconde fois) : aucun fichier de région illisible, aucune ligne grave.
  Les mondes B et C diffèrent de 119 chunks, D et E de 89, surtout des entités et des ticks ; deux lancements du
  **jeu seul** depuis le même départ diffèrent de 116 chunks (`bruit`). Les écarts du mod sont donc dans le bruit
  du jeu, mais ce n'est pas une preuve d'égalité exacte.
- **Aller-retour déterministe** (`RealWorldRoundTripTest`, sur le monde A, 6 654 chunks dans 7 dossiers de région) :
  chaque chunk lu par le fil de stockage est égal (NBT) à celui du lecteur de région du jeu ; réécrit par un second
  fil de stockage, vidé, puis relu, il l'est encore. Rejoué avec le jar corrigé après relecture : réussi.
- **Arrêt brutal** (processus tué en cours de génération, monde de départ A, puis redémarrage et relecture) : 7 cas,
  5 avec le mod et 2 témoins avec le jeu seul, arrêtés à des instants échelonnés (de 0 à 952 chunks écrits en plus).
  **0 fichier illisible, 0 ligne grave** à l'arrêt comme après le redémarrage, dans les 7 cas.

  | Cas | Chunks écrits en plus | Chunks de A perdus | Chunks de A altérés |
  |---|---|---|---|
  | Mod 1 · 2 | 0 · 15 | 0 · 0 | 0 · 0 |
  | Mod 3 · 4 · 5 | 418 · 927 · 930 | 4 · 8 · 3 | 621 · 613 · 623 |
  | Jeu seul 6 · 7 | 14 · 952 | 0 · 7 | 0 · 620 |

  Quelques chunks du monde de départ sont perdus ou altérés après un arrêt brutal **avec le jeu seul aussi**
  (7 et 620 sur le témoin 7) : la génération réécrit les chunks de bordure des voisins et le processus meurt entre
  deux écritures. Le mod ne fait pas pire que le jeu sur ce point, sans qu'on puisse affirmer qu'il fasse mieux ou
  pareil à l'unité près (7 cas seulement).
- **Options** (copie du monde A, un lancement chacune) : `rewriteschunkio.enabled=false`, `chunkStreamVersion=1`
  (gzip : les nouveaux chunks sont écrits en gzip, les anciens restent en zlib), `chunkStreamVersion=3` (sans
  compression), `hideSyncDiskWrites=true`, plafonds de cache réduits avec `rewriteschunkio.enabled=false` : cinq
  essais, 0 ligne grave, 0 fichier illisible.
- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations (`CARVERS`) et terminé (`FULL`),
  `fixes-worldgen-vanilla-bugs` coupé comme au contrôle d'E3 (le seul module d'E3 qui change le monde, voir plus haut)
  contre les mêmes références sans le mod : **6 cas sur 6 conformes** (bruit connu entre références).

**Coût** : le mod avec `rewriteschunkio` et `optschunkio` coupés (« sans ») contre le mod aux réglages par défaut
(« avec »). Trois lancements par cas, 22 368 chunks générés et 44 736 relus par lancement ; charge extérieure
maximale 7 % en génération et 6 % au rechargement. Deux passes ont dépassé le seuil de rejet (une en génération « sans »,
une au rechargement « avec ») : elles sont incluses dans le total de leur lancement, et le sens ne change pas si on les
écarte. Des passes isolées ont été interrompues par la charge d'autres sessions du mini PC et les lancements manquants
ont été rejoués plus tard ; l'ordre des cas n'est donc pas strictement tourné d'une manche à l'autre.

| Génération | Sans | Avec | Écart |
|---|---|---|---|
| chunks/s, un nombre par lancement | 43,1 · 41,3 · 42,6 | 43,3 · 43,1 · 42,6 | +1,6 % |
| Moyenne | 42,3 | 43,0 | |
| CPU par chunk (ms), moyenne | 86,5 | 82,5 | -4,5 % |

| Rechargement | Sans | Avec | Écart |
|---|---|---|---|
| chunks/s, un nombre par lancement | 386,2 · 395,8 · 400,1 | 376,3 · 367,1 · 369,7 | **-5,9 %** |
| Moyenne | 394,1 | 371,0 | |
| CPU par chunk (ms), moyenne | 2,3 | 2,3 | +0,6 % |

**Génération : pas de coût mesurable** (+1,6 % de débit, plages qui se recouvrent, le CPU par chunk plus bas de 4,5 %
est plutôt le bruit que l'effet du module : le fil de stockage ne s'exécute pas dans les fils de génération mesurés).
**Rechargement : environ 6 % plus lent**, plages qui ne se recouvrent pas (386–400 contre 367–376 chunks/s), alors que
le CPU par chunk des fils de génération ne bouge pas.

**Module en cause : `rewriteschunkio`** (17/12/2026). Trois manches de plus, rechargement seul, les trois cas relisant
chacun une copie du même monde, généré une fois avec les deux modules coupés, ordre tourné d'une manche à l'autre.

| Rechargement (chunks/s) | Les deux coupés | `rewriteschunkio` seul coupé | Les deux actifs |
|---|---|---|---|
| Manche 4 | 378,8 (deux passes rejetées) | 400,3 | 364,4 |
| Manche 5 | 403,6 | 399,3 | 356,1 |
| Manche 6 | 388,7 | 396,0 | 367,0 |
| Moyenne | 390,4 | 398,5 | 362,5 |

Couper `rewriteschunkio` seul rend tout le débit : **-9 %** avec lui, plages qui ne se recouvrent pas (356–367 contre
396–400 chunks/s, aucune passe rejetée dans ces deux colonnes). `opts-chunkio` ne coûte rien de mesurable ici
(398,5 contre 390,4 avec les deux coupés). L'écart est plus grand que dans les trois premières manches (-5,9 %), où
chaque cas relisait un monde qu'il avait lui-même généré ; la raison de cette différence n'est pas établie.

CPU par groupe de fils sur ces trois manches :

| Par chunk relu | `rewriteschunkio` coupé | Actif |
|---|---|---|
| Lecture et écriture des régions (`IO-Worker` ; `EriPerf worker` et `storage`) | 1,5 ms | 3,2 ms |
| Fil principal | 2,3 ms | 2,5 ms |

Le fil principal tourne à 0,9 cœur dans les deux cas.

**Ce qui a été écarté** (17/12/2026). Trois manches de rechargement sur le même monde, ordre tourné, moyennes :

| Réglage | chunks/s | CPU disque par chunk |
|---|---|---|
| Actuel (7 fils, priorité juste sous la normale) | 366 | 3,21 ms |
| 2 fils (`threads.count=2`) | 364 (trois passes rejetées) | 3,00 ms |
| 7 fils à priorité normale (ligne d'essai, non gardée) | 373 | 3,15 ms |
| `rewriteschunkio` coupé | 397 | 1,53 ms |

Ni le nombre de fils ni leur priorité n'expliquent l'écart. La priorité normale est à peine devant (361–379 contre
364–368) : les plages se recouvrent, ce n'est pas compté comme un gain. Un enregistrement JFR écarte aussi le
ramasse-miettes (moins de pauses avec le module) et l'attente des points d'intérêt (0,3 s sur 68 s).

**Mécanisme : le module écrit pendant le chargement ce que le jeu écrit plus tard.** Lectures et écritures des
fichiers de région comptées par JFR (`jdk.FileRead` et `jdk.FileWrite`, seuil nul), un rechargement par cas ; des
passes y ont été rejetées pour charge externe, ce qui change les durées plus que les comptes.

| Chunks de terrain écrits | `rewriteschunkio` coupé | Actif |
|---|---|---|
| Pendant les passes mesurées | 22 926 | 57 216 |
| Sur tout l'enregistrement | 98 400 | 98 274 |

Le travail total est le même (les lectures aussi : 98 485 contre 98 360). Mais l'`IOWorker` du jeu écrit à priorité
basse, quand aucune demande n'attend, alors que le fil de stockage sérialise, compresse et écrit au fil de l'eau,
entre deux lectures. Pendant une passe, il y a donc 2,5 fois plus de chunks à sérialiser et à compresser, en
concurrence avec le chargement. C2ME fait de même (`C2MEStorageThread.pollTasks`, même ordre) : ce n'est pas un défaut
du portage. En contrepartie, moins de chunks attendent en mémoire d'être écrits (non mesuré ici).

Ce banc relit une zone d'un trait puis s'arrête : le jeu y repousse ses écritures hors des passes. En exploration
continue, sans temps mort, l'écart pourrait être plus petit ; ce n'est pas mesuré.

## E5 : rechargement avec et sans `threading-chunkio` (23/12/2026)

Mini PC, seul sur la machine (verrou sensible), Forge 47.4.23, Java 17.0.21, serveur dédié, `-Xmx8G`, 7 fils de travail.
Chaque lancement relit, sans joueur, deux fois les quatre zones d'un même monde de départ recopié avant chaque fois
(44 736 chunks lus, tous réécrits au passage). Six lancements alternés, avec et sans le module
(`threadingchunkio.enabled=false`).

| Lancement | chunks/s | CPU par chunk (ms) | Tick moyen (ms) | Tick p95 (ms) |
|---|---|---|---|---|
| Avec, 1 · 2 · 3 | 851 · 912 · 890 | 8,4 · 7,5 · 7,9 | 27 · 27 · 27 | 145 · 141 · 141 |
| Sans, 1 · 2 · 3 | 340 · 343 · 348 | 9,4 · 9,5 · 9,6 | 23 · 23 · 22 | 99 · 88 · 79 |
| **Avec, total** | **884** | **7,9** | **27** | **142** |
| **Sans, total** | **344** | **9,5** | **23** | **88** |

- **Rechargement environ 2,6 fois plus rapide**, avec environ 17 % de CPU en moins par chunk. Sans le module, le jeu
  reconstruit chaque chunk relu sur le fil du serveur.
- **Les ticks sont plus longs pendant le chargement** (moyenne 27 ms contre 23, p95 142 contre 88) : 2,6 fois plus de
  chunks arrivent par seconde, et les étapes qui restent sur le fil du serveur (évènements, capabilities, passage en
  FULL) se concentrent d'autant. Le banc demande les chunks aussi vite que possible ; au rythme d'un joueur, l'effet
  sur les ticks n'est pas mesuré.
- Trois passes sur 48 ont été rejetées pour charge extérieure (7 % de la machine) : elles sont comptées, et les trois
  manches vont dans le même sens avec un écart bien plus grand que leur dispersion.
- Lecture seule d'un monde déjà généré : ce n'est pas un gain de génération.

## E6 : génération parallèle et fil de lumière (23/12/2026)

Mod d'E6 (`4e454a1`) : `threading-worldgen` et `threading-lighting`. Mini PC, Forge 47.4.23, Java 17.0.21, serveur
dédié, `-Xmx8G`, 7 fils de travail.

### Preuves que rien n'est cassé

- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations et terminé, `threads.count=7`. Cinq cas
  sur six conformes au premier passage. L'End terminé a échoué une fois (1 037 blocs différents, 979 tolérés ;
  recensement conforme), puis a été conforme deux fois sur deux (478 et 348). Un témoin avec `threading-worldgen` coupé
  donne 620 avec les mêmes chunks en exemple : bruit de l'ordre de décoration.
- **Une heure sur le serveur de production** (jar construit) : zones forcées et relâchées dans les trois dimensions,
  anciennes zones relues, sauvegardes forcées. 247 808 chunks neufs demandés, 33 792 relus, 68,8 chunks/s, pire attente
  d'une commande 7,5 s, arrêt propre, aucune ligne ERROR ni FATAL, aucune exception, aucune étape de génération restée
  ouverte. 116 avertissements « Can't keep up » : le banc charge 256 chunks d'un seul coup sur le fil du serveur.
- **Évènements Forge** (mod témoin, jar final, `-Xmx4G`, 3 fils) : capability attachée, `ChunkEvent.Load` et
  `ChunkEvent.Unload` reçus 25 201 fois chacun, les mêmes nombres qu'avant les corrections de la relecture.

### Débit : sans le mod, sans E6, mod complet

Trois manches, ordre tourné, essais seuls sur la machine (verrou sensible). « Sans E6 » : le mod avec
`threadingworldgen.enabled=false` et `threadinglighting.enabled=false`. Par lancement, 22 368 chunks générés et 44 736
relus.

| Génération (chunks/s) | Sans le mod | Sans E6 | Mod complet |
|---|---|---|---|
| Un nombre par lancement | 39,9 · 40,6 · 40,4 | 43,9 · 44,4 · 43,3 | 72,0 · 73,6 · 73,1 |
| **Total** | **40,3** | **43,9** | **72,9** |
| Cœurs occupés par le jeu | 4,1 | 4,2 | 7,6 |
| CPU par chunk, tous fils (ms) | 96 | 90 | 99 |
| Tick p95 médian (ms) | 18,5 | 21,4 | 22,0 |

| Rechargement (chunks/s) | Sans le mod | Sans E6 | Mod complet |
|---|---|---|---|
| Un nombre par lancement | 384 · 388 · 380 | 926 · 910 · 896 | 1 793 · 1 696 · 1 720 |
| **Total** | **384** | **910** | **1 735** |
| Cœurs occupés par le jeu | 2,8 | 6,9 | 9,2 |
| Tick p95 médian (ms) | 93 | 144 | **53** |

Lecture :

- **Génération : + 66 % avec E6**, soit 1,8 fois le jeu seul. Le processeur est le plafond : 7,6 cœurs occupés sur une
  machine qui en a 8 physiques. Le calcul par chunk coûte 10 % de plus qu'à un seul fil (cœurs partagés).
- **Rechargement : presque deux fois plus rapide qu'avec le mod sans E6, et 4,5 fois le jeu seul.** Les ticks pendant
  le chargement retombent à 53 ms au p95, contre 144 sans E6. Les deux modules d'E6 ne sont pas mesurés séparément.
- **Objectifs** : le débit au rechargement est largement atteint ; « 95 % des ticks sous 50 ms au rechargement » ne
  l'est pas encore tout à fait (53 ms) ; **« génération × 2,5 » n'est pas atteint** (× 1,8 sur cette machine).
- Les passes de rechargement du mod complet durent environ 3 secondes : elles sont courtes pour une mesure. Six de ses
  24 passes ont été rejetées pour charge extérieure (6 à 16 % de la machine, cinq dans la troisième manche) ; elles
  sont comptées, et les trois manches restent groupées à 6 % près. Aucune passe de génération n'a été rejetée.
- Les journaux montrent des lignes ERROR « setBlock in a far chunk » (`large_dripstone`, un même chunk) : elles
  viennent du jeu, présentes aussi sans le mod et dès le 15/12.

**À éclaircir** : le 13/12, le jeu seul générait à 70-74 chunks/s sur cette même machine, avec 52 ms de CPU par chunk ;
depuis le 15/12 il en coûte environ 89 ms (38 à 44 chunks/s), avec ou sans le mod. Cause inconnue. Les comparaisons
d'un même jour restent valables ; les débits absolus du mini PC ne disent rien de ce que la machine peut faire au mieux.

## E7 : opts-scheduling et opts-chunk-access (23/12/2026)

Mod d'E7 (`810b0ac`). Mini PC, Forge 47.4.23, Java 17.0.21, serveur dédié, `-Xmx8G`, 7 fils de travail.

### Preuves que rien n'est cassé

- **Monde** : `tools/check-world.ps1`, trois dimensions, avant les décorations et terminé, avec E7 actif par défaut :
  conformes.
- **Demandes de chunk depuis un autre fil** (mod témoin, jar final) : 16 demandes lointaines sur 16 servies, une
  demande posée pendant l'arrêt du serveur servie aussi, `ChunkEvent.Load` 25 226 fois pour la capability attachée,
  chargements et déchargements en même nombre (25 218), aucune donnée manquante, plus long intervalle entre deux ticks
  662 ms.
- **Serveur de production** (jar construit) : 256 porte-armures, arrêt puis `save-all flush` pendant un chargement,
  les 256 sont là après redémarrage ; un bloc posé survit à un arrêt brutal 45 s plus tard.

### Ticks et rechargement : sans E7, avec E7

Trois manches, ordre tourné, essais seuls sur la machine (verrou sensible). « Sans E7 » : le mod avec
`optsscheduling.enabled=false` et `optschunkaccess.enabled=false`. Par lancement, 22 368 chunks générés et 44 736 relus.

| Génération | Sans E7 | Avec E7 |
|---|---|---|
| Chunks/s, un nombre par lancement | 72,1 · 72,8 · 72,4 | 73,9 · 72,5 · 73,1 |
| **Chunks/s, total** | **72,5** | **73,2** |
| Tick moyen (ms) | 9,3 | **5,8** |
| Tick p95 médian (ms) | 21,1 | **3,4** |

| Rechargement | Sans E7 | Avec E7 |
|---|---|---|
| Chunks/s, un nombre par lancement | 1 714 · 1 839 · 1 726 | 1 702 · 1 781 · 1 781 |
| **Chunks/s, total** | **1 758** | **1 754** |
| Tick moyen (ms) | 21,8 | **13,4** |
| Tick médian, par manche (ms) | 18,3 · 17,0 · 18,5 | **2,9 · 2,4 · 2,3** |
| Tick p95 médian (ms) | **53** | 91 (par manche : 95 · 106 · 69) |

Lecture :

- **Génération : débit inchangé, ticks nettement plus courts** (p95 de 21 à 3,4 ms).
- **Rechargement : débit inchangé, mais le p95 se dégrade** (53 à 91 ms) alors que le tick moyen et le tick médian
  s'améliorent. Les ticks sont devenus très courts pour la plupart et plus longs pour les plus lents.
- **Cause principale : le déchargement non étalé**, porté de C2ME. Un essai de rechargement avec E7 complet moins le
  seul mixin `optsscheduling.unload` donne p95 médian 58 ms, tick moyen 14,6 ms, médian 3,7 ms, 1 741 chunks/s. Un seul
  lancement : la part exacte n'est pas établie. Le jeu étale les déchargements tant que le tick a du temps (et force
  au-delà de 2 000 en attente) ; C2ME les fait tous dans le tick. Le portage reste fidèle ; revenir à l'étalement est
  à décider (Bilan).
- L'objectif « 95 % des ticks sous 50 ms au rechargement » n'est pas atteint.
- Passes rejetées pour charge extérieure, comptées dans les totaux : 3 sur 24 en génération (toutes sans E7, première
  manche), 5 sur 24 au rechargement dans chaque cas.
- Les lignes ERROR des journaux sont les « setBlock in a far chunk » du jeu (`large_dripstone`), déjà vues en E6.

## E8 : distance de vue au-delà de 32 (23/12/2026)

Client solo avec fenêtre sur le mini PC, `-Xmx8G`, distance de simulation 6, même graine. Témoin : `ViewWitness`
(`BENCH_MODE=view`). La référence est le mod avec `notickvd.enabled=false` à la vue 32, son maximum : en lui demandant
48, le serveur en reste à 32.

| Au chargement | Sans `notickvd`, vue 32 | Avec, vue 48 (deux lancements) |
|---|---|---|
| Chunks attendus et surveillés | 3 653 sur 3 653 | 7 873 sur 7 873, deux fois |
| Envois en double, abandons sans envoi | 0 et 0 | 0 et 0 |
| Ticks du témoin jusqu'au calme | 1 194 | 2 171 et 2 203 |
| Points de lumière comparés | 58 448 | 125 968 |
| Écarts de lumière du ciel | 0 | 3 et 1 |
| Écarts de lumière de bloc | 152 (0,26 %) | 153 et 149 (0,12 %) |
| Écarts à portée de simulation | 0 | 0 |

- Sans `notickvd`, le client a un niveau de lumière de bloc de plus que le serveur (1 au lieu de 0) ; avec, il lui en
  manque (0 au lieu de 1 à 6). La comparaison est faite une fois le chargement calmé.
- Après téléportation : 7 873 sur 7 873. Le client porte bien 7 873 chunks.
- Simulation : les entités tickent près du joueur, pas au-delà de la distance de simulation ; un ticket à tick forcé et
  un `/forceload` tickent au loin.
- Vue plus courte que la simulation (4 pour 6), à 6 chunks du joueur : les entités ne tickent dans aucun des deux cas ;
  à la question « ce chunk est-il dans la portée de tick des blocs ? », le jeu seul répond oui et le portage non
  (voir `ecarts-c2me.md`).
- Monde des chunks générés : conforme (`CARVERS` et `FULL`, overworld).
- Jar sur un serveur Forge de production (`view-distance=48`, `simulation-distance=4`), sans joueur : démarrage, les sept
  Mixins `notickvd` appliqués, aucune ligne d'erreur. Cela ne prouve que leur application.
- Les ticks jusqu'au calme donnent un ordre de grandeur, pas une mesure de débit.

## E9 : rewrites-chunk-serializer (24/12/2026)

`rewriteschunkserializer.verify=true` : chaque chunk sauvegardé est sérialisé des deux façons et ce que le jeu relirait
est comparé. Pour une sauvegarde au déchargement, les octets comparés sont ceux écrits sur les fils du mod.

### Jar sur un serveur Forge de production

Trois dimensions forcées en chargement puis relâchées, sans autre mod.

| Passage | Comparés | Différents | Enregistrés en octets | dont hors du fil du serveur |
|---|---|---|---|---|
| Écriture avec le module | 7 084 | 0 | 7 084 | 5 478 |
| Relecture avec le module | 825 | 0 | 825 | 152 |

Entre les deux, le même monde relu **sans** le module : le coffre et son contenu, le générateur de monstres réglé et le
panneau sont là. Aucune ligne d'erreur sur les trois passages.

### Mondes des trois dimensions

Le mod de mesure écoute la sauvegarde des chunks : le module se retire, et les chunks sont comparés sans être enregistrés
en octets. Il attache une capability à chaque chunk, comparée avec le reste (`ForgeCaps`).

| Monde | Comparés | Différents | Changés pendant la comparaison | Temps sur le fil du serveur : jeu / octets |
|---|---|---|---|---|
| Overworld `CARVERS` | 16 848 | 0 | 1 | 8 387 / 6 369 ms |
| Overworld `FULL` | 17 125 | 0 | 2 | 10 250 / 8 224 ms |
| Nether `CARVERS` | 15 926 | 0 | 0 | 4 749 / 4 235 ms |
| Nether `FULL` | 17 132 | 0 | 0 | 6 069 / 5 371 ms |
| End `CARVERS` | 15 947 | 0 | 0 | 4 158 / 3 560 ms |
| End `FULL` | 17 161 | 0 | 0 | 4 155 / 3 459 ms |

- « Changés pendant la comparaison » : la lumière d'un chunk a bougé entre les deux sérialisations ; au second essai,
  elles concordent.
- Les temps sont donnés à titre indicatif : les deux façons sont chronométrées sur le même chunk, à tour de rôle en
  premier. La balise du jeu doit encore être mise en octets par le fil de stockage, ce qui n'est pas compté. **Aucun
  gain de débit n'est mesuré.**

## E10 : avec un modpack (24/12/2026)

Mini PC, serveur dédié Forge 47.4.23, `-Xmx6G`, un modpack réel de 82 mods côté serveur (dont Create, Alex's Mobs,
ModernFix, FerriteCore, Saturn, Architectury). Quatre autres mods du pack, propres au client, ont été retirés : le serveur
dédié ne démarrait pas avec eux, avec ou sans EriPerf.

- **Démarrage** : le serveur démarre avec et sans le mod, avec les mêmes quatre erreurs venant de mods du pack, et
  aucune de plus. Tous les modules sont actifs, sauf `rewrites-chunk-serializer`, coupé par `architectury`.
- **Mondes** : même graine, quatre zones de 16 × 16 chunks dans l'Overworld, une dans le Nether, une dans l'End. Trois
  références sans le mod, trois mondes avec : réglages par défaut, `threadingworldgen.enabled=false` (témoin), et
  `threadingworldgen.oneAtATime=features`.
  - Biomes, débuts et références de structure, recensement des blocs : égaux ou dans la marge partout.
  - Blocs : dans le bruit des références partout, sauf une zone du monde `features` (12 701 différents pour 12 030
    tolérés). Une première série avait dépassé le bruit dans la même zone (10 454 pour 7 485) : le bruit entre
    références change d'une série à l'autre.
  - Ticks programmés (Nether) et cartes de hauteur (une zone) : quelques dépassements de 1 à 83 au-delà de la tolérance,
    dont un sur le témoin sans génération parallèle.
  - Autres données : la liste de positions qu'un mod du pack attache à chaque chunk change d'ordre, et parfois de
    contenu, d'une référence à l'autre.
- **Contrôle d'un écart systématique** : positions où les trois références ont un même bloc et les trois mondes avec
  EriPerf un même autre bloc : 4 598. Les neuf autres façons de couper ces six mondes en deux groupes de trois en
  donnent de 3 934 à 11 895. Rien ne distingue donc les mondes faits avec le mod.
- Aucun mod du pack n'a fait échouer une étape de génération en parallèle : aucune n'est à remettre en file pour lui.

Non essayé : le client avec le pack entier (seul Embeddium 0.3.31 l'a été, voir `ecarts-c2me.md`) et une partie jouée.

### Canary et Radium (24/12/2026)

Serveur de production, sans le pack, Canary 0.3.3 puis Radium 0.12.4.

- **Premier essai : le serveur plantait au démarrage** avec l'un comme avec l'autre. Ces mods réécrivent `getChunk`, où
  EriPerf injecte avec la même priorité. Corrigé (voir `ecarts-c2me.md`) : les deux démarrent sans erreur.
- **Mondes** : même graine, mêmes six zones que ci-dessus, neuf mondes : trois références du jeu seul, Canary seul, Radium
  seul, EriPerf avec Canary, EriPerf avec Radium, et deux fois EriPerf seul. Biomes, structures et recensement : égaux ou
  dans la marge partout. Blocs au-delà du bruit des trois références :

  | Monde | Dépassements (blocs différents / tolérés) |
  |---|---|
  | Canary seul | aucun |
  | Radium seul | 10 351 / 10 150 |
  | EriPerf + Canary | 11 253 / 10 700, 10 136 / 9 921, 86 962 / 81 378 (Nether) |
  | EriPerf + Radium | 10 404 / 10 150, 12 554 / 10 700 |
  | EriPerf seul (1) | 10 768 / 10 150 |
  | EriPerf seul (2) | 12 860 / 10 150, 91 968 / 81 378 (Nether) |

  Canary et Radium n'ajoutent donc pas d'écart : EriPerf seul dépasse autant ou plus. Des cartes de hauteur et des ticks
  programmés d'une zone dépassent aussi, avec ou sans EriPerf.
- **Écart systématique** : positions où les quatre mondes avec EriPerf ont un même bloc et les cinq sans un même autre :
  1 710. C'est la 9e coupe sur les 126 façons de couper ces neuf mondes en quatre et cinq (médiane 528, maximum 4 261) :
  un effet léger, surtout des poches de roche (diorite, andésite, granite) et du feuillage, donc l'ordre dans lequel les
  chunks voisins sont décorés.

## Bilan : sans le mod, avec le mod (24/12/2026)

Mini PC, `-Xmx8G`, mod complet aux réglages par défaut contre le jeu seul, trois manches, ordre tourné, essais seuls sur
la machine. Serveur : 22 368 chunks générés et 44 736 relus par lancement ; solo : les mêmes, avec un client. Moyenne des
manches, passes écartées pour charge extérieure non comptées.

| Débit (chunks/s) | Sans le mod | Avec le mod | Rapport |
|---|---|---|---|
| Serveur, génération | 40,0 | 73,0 | × 1,8 |
| Serveur, rechargement | 374 | 1 723 | × 4,6 |
| Solo, génération (deux manches avec le mod) | 56,3 | 82,2 | × 1,5 |
| Solo, rechargement | 257 | 1 145 | × 4,5 |

| Ticks les plus lents (p95, ms) | Sans le mod | Avec le mod | Avec le mod, déchargement étalé remis |
|---|---|---|---|
| Serveur, génération | 20 | 4,6 | non mesuré |
| Serveur, rechargement | 93 | 78 (69 à 89) | 54 (51 à 59), 1 729 chunks/s |
| Solo, génération | 33 | 23 | non mesuré |
| Solo, rechargement | 58 | 69 | non mesuré |

« Déchargement étalé remis » : le Mixin `optsscheduling.unload.MixinChunkMap` (qui supprime l'étalement) retiré d'une copie jetable.

Depuis ce bilan, le déchargement étalé est le réglage par défaut (`optsscheduling.unloadAllAtOnce = false`) : les autres
chiffres « avec le mod » ci-dessus ont été mesurés avec le déchargement de C2ME.

| Solo, images par seconde : moyenne (1 % les plus lentes) | Sans le mod | Avec le mod |
|---|---|---|
| Pendant la génération | 209 (28) | 205 (41) |
| Pendant le rechargement | 220 (48) | 159 (29) |

Le rechargement avec le mod dure 4,5 fois moins longtemps : la baisse d'images y est plus forte, mais plus courte.

Face aux objectifs du cahier des charges (fixés sur le Ryzen 7 5800X ; ici, seuls les rapports se comparent) :

| Objectif | Résultat sur le mini PC |
|---|---|
| Même monde | conforme : overworld, Nether et End, avant décorations et monde terminé (refait le 25/12) |
| Génération × 2,5 | **non atteint** : × 1,8 (serveur), × 1,5 (solo). Le processeur est plein (7,6 cœurs sur 8 le 23/12) |
| Rechargement × 1,4 | atteint : × 4,6 |
| Rechargement : 95 % des ticks sous 50 ms | **non atteint** : p95 à 78 ms (54 avec le déchargement étalé remis) |
| Aucune donnée perdue | essais d'aller-retour et d'arrêt brutal d'E4 et E9 |

Réserves : en solo, 1 passe sur 8 à 1 sur 2 a été écartée selon le cas (charge extérieure de 9 à 15 % avec le mod, origine
non identifiée) ; la troisième manche solo n'a aucune passe de génération retenue avec le mod (79,2 chunks/s avec elles).
Aucune mesure sur le Ryzen 7 5800X.

## Joueur qui se déplace, en solo (25/12/2026)

Ce que voit et subit un joueur : `tools/bench.ps1 -Side solo -Mode walk`. Le joueur, en spectateur à vue 12, reste
30 s immobile, vole 45 s à 32 blocs/s, 20 s à 100 blocs/s, saute de 4 000 blocs, puis reste immobile. Chaque monde est
parcouru une fois neuf, puis relancé. Mini PC (processeur de portable à 8 cœurs, puce graphique intégrée), `-Xmx8G`,
G1. « Trous » : part des colonnes de la vue absentes autour du joueur, en moyenne sur l'étape.

Charge extérieure au jeu de 6 à 24 % pendant ces passages, au-dessus du seuil du banc (8,5 %) qui les marque
« rejetés » : ce sont des ordres de grandeur. Les images par seconde ne se comparent vraiment qu'à vue égale, puisqu'un
jeu qui n'affiche pas le terrain dessine moins, donc plus vite.

### Avec Embeddium des deux côtés (deux manches : première / seconde)

Images par seconde moyennes, puis 1 % les plus lentes, puis trous. Embeddium 0.3.31 n'est pas livré avec EriPerf.

| Étape | Sans le mod | Avec le mod |
|---|---|---|
| Neuf, 32 blocs/s | 543 / 551 fps, 84 / 76, 26 / 27 % | 345 / 345 fps, 85 / 84, 0,4 / 0,1 % |
| Neuf, 100 blocs/s | 1172 / 1185 fps, 136 / 137, 94 / 94 % | 1148 / 1155 fps, 216 / 235, 73 / 72 % |
| Neuf, saut : vue complète | 27,2 / 27,2 s | 11,0 / 11,4 s |
| Relu, 32 blocs/s | 355 / 359 fps, 94 / 92, 0 % | 394 / 405 fps, 125 / 134, 0 % |
| Relu, 100 blocs/s | 1117 / 1135 fps, 232 / 213, 64 / 64 % | 708 / 704 fps, 126 / 122, 48 / 48 % |
| Relu, saut : vue complète | 3,6 / 3,2 s | 2,0 / 1,8 s |
| Immobile, après le trajet | 502 à 513 fps, 181 à 224 | 503 à 515 fps, 191 à 219 |

- Terrain neuf à 32 blocs/s : mêmes 1 % lents, le terrain reste affiché. La moyenne est plus basse (345 contre 543)
  parce qu'environ deux fois plus de terrain est dessiné (540 sections contre 250).
- À 100 blocs/s sur terrain neuf, cette machine ne suit ni avec ni sans le mod.
- Relu à 100 blocs/s : le mod charge plus de terrain (80 sections contre 30), avec moins d'images par seconde.

### Sans mod de rendu (une manche, 24/12)

| Étape | Sans le mod | Avec le mod |
|---|---|---|
| Immobile (début / fin), fps | 221 / 238 | 213 / 227 |
| Neuf, 32 blocs/s : fps, 1 %, trous | 288, 41, 27 % | 96, 21, 3 % |
| Neuf, saut : vue complète | 25,2 s | 12,2 s |
| Relu, 32 blocs/s : fps, 1 %, trous | 122, 23, 0 % | 133, 26, 0 % |
| Relu, 100 blocs/s : fps, trous | 968, 64 % | 291, 45 % |
| Relu, saut : vue complète | 3,3 s | 2,3 s |

**Sans Embeddium, voler sur du terrain neuf coûte nettement plus d'images par seconde avec le mod** (96 contre 288,
1 % lents 21 contre 41) : le moteur de rendu du jeu maille tout le terrain que le mod fournit en plus. Un profil de ce
vol montre que le mod alloue plus (116 Go contre 70 Go en 45 s), mais que la part de la génération du monde baisse
(13 Go contre 24 Go) et que celle du rendu côté client monte (86 Go contre 31 Go) ; les images lentes viennent des
pauses du ramasse-miettes (26 pauses contre 16). Avec `threads.count = 3` : 171 fps, mais 20 % de trous, et le saut
redevient aussi lent que sans le mod.

### Essais écartés

- **ZGC** (`-XX:+UseZGC`, Java 17) : images par seconde divisées par deux, même à l'arrêt (219 contre 438). À ne pas
  conseiller sur ce genre de machine.
- Lever la limite de 4 chunks en cours par les tickets des joueurs (32 puis 256) : moins de trous sur terrain déjà
  généré, mais moins d'images par seconde, et un saut plus lent sur terrain neuf. Retiré.

## Plafond de chargement (25/12/2026)

`loading.chunksPerSecond` plafonne les chunks demandés autour des joueurs : les tickets de joueur et ceux de
`notickvd`. Même scénario `walk`, avec Embeddium, mêmes réglages de machine ; une manche par plafond (deux pour
« rapide » et aucune nouvelle sans le mod : ces chiffres sont ceux de la manche de la nuit précédente).

| Étape | Sans le mod | Rapide | Freiné (150) | Très freiné (60) |
|---|---|---|---|---|
| Neuf, 32 blocs/s : fps, 1 % | 551, 76 | 345 à 352, 84 à 97 | 344, 93 | 397, 100 |
| Neuf, 32 blocs/s : trous | 27 % | 0,1 à 0,2 % | 0,1 % | 6,6 % |
| Neuf, saut : vue complète | 27,2 s | 11,2 à 11,4 s | 12,2 s | 13,1 s |
| Relu, saut : fps, 1 % | 866, 169 | 641 à 643, 90 à 99 | 700, 158 | 774, 191 |
| Relu, saut : vue complète | 3,2 s | 1,8 à 2,0 s | 3,6 s | 7,4 s |

- Freiné ne change presque rien au vol ; il adoucit les à-coups après un saut sur terrain déjà généré.
- Très freiné rend des images par seconde au prix d'un terrain plus lent à apparaître ; il reste devant le jeu seul sur
  terrain neuf, et derrière lui sur terrain déjà généré.
- Aucun plafond ne donne à la fois les images du jeu seul et le terrain du mod : les images en moins en vol viennent
  surtout du terrain affiché en plus.
- Limiter plutôt le nombre de chunks en cours par les tickets de joueur (2, puis 1, à la place de 4) ne freine presque
  pas : essayé et écarté.

## Raccourci des nappes, loin au-dessus du sol (25/12/2026)

Profil de génération (serveur dédié, JFR, mod actif) : `computeSubstance` des nappes et ce qu'il appelle prennent
environ 23 % du calcul des fils de fond. La hauteur préliminaire du terrain, un temps suspectée, ne pèse presque rien
une fois isolée (0,1 %).

Le raccourci (voir `docs/ecarts-c2me.md`) répond « de l'air » dès que les cellules autour du bloc ont toutes le même
niveau de fluide. Mesure sur le mini PC, serveur dédié, mod actif, 8 Go, terrain neuf, quatre passes par lancement
(20 736 chunks), les deux lancements à la suite, aucune passe rejetée :

| Génération | Débit | Par passe |
|---|---|---|
| Sans le raccourci | 73,3 chunks/s | 72,2 à 74,6 |
| Avec le raccourci | **83,7 chunks/s (+ 14 %)** | 82,4 à 85,3 |

Une première version, fausse sur un indicateur (voir `docs/ecarts-c2me.md`), avait donné + 17 % sur deux lancements
par réglage ; elle n'est pas comptée. Un seul lancement par réglage pour la version retenue. Gain attendu seulement à
la génération de l'Overworld : le Nether et l'End n'ont pas de nappes.

Le même jour, deux profils d'après-midi ont donné 128 chunks/s sans le raccourci, contre 73 à 75 à tous les autres
moments : cause non trouvée. On ne compare que des lancements faits à la suite.

## Chunks intacts non réécrits (26/12/2026)

`optschunkio.keepUnchangedChunks`, rechargement d'un monde sur le mini PC, serveur dédié, mod actif, 8 Go, deux
lancements par réglage, alternés et à la suite (moyennes des passes non rejetées, 5 à 7 par lancement) :

| Rechargement | Débit | Chunks réécrits | Cœurs occupés |
|---|---|---|---|
| Option éteinte | 1 712 et 1 751 chunks/s | 100 % | 9,0 et 8,9 |
| Option allumée | **2 046 et 2 003 chunks/s (+ 17 %)** | 7,7 et 7,6 % | 6,2 et 6,7 |

Les chunks encore réécrits contiennent surtout des blocs-entités ou un départ de structure, ou ont vu leur lumière
arriver après leur mise en monde (environ 1 %). Un premier essai qui exigeait aussi l'absence de ticks et de
post-traitement en attente réécrivait encore 99 % des chunks. Pas mesuré : un monde joué (coffres et fours plus
nombreux), et le gain seul des deux allègements de lecture, actifs dans les deux colonnes.

Sauvegarde vérifiée à part, option allumée, sur un serveur de développement arrêté puis relancé : les trois blocs
posés dans des chunks relus sont retrouvés, un temps d'habitation augmenté seul est relu, un chunk voisin intact
n'est pas réécrit (214 chunks réécrits sur 2 151 stockés).

## Hauteur du sol partagée entre chunks (26/12/2026)

`optsworldgenvanilla.shareSurfaceHeights`, profils de génération (serveur dédié, JFR, mod actif, 8 Go, mini PC),
passes mesurées, part des échantillons des fils de fond :

| | Sans le partage | Avec |
|---|---|---|
| `preliminarySurfaceLevel` | 3,7 % | **0,6 %** |
| `getAquiferStatus` (qui l'appelle) | 3,9 % | 0,7 % |
| `computeSubstance` | 10,4 % | 7,7 % |

Soit environ 3 % du calcul de génération. Aucun gain de débit n'est annoncé : il est sous les 10 % en dessous
desquels une mesure de débit ne veut rien dire, et les passes du second profil ont été rejetées (charge extérieure
de 11 à 20 %). Un seul profil de chaque côté. Monde conforme sur les trois dimensions.

## Pas encore mesuré

Solo sur le Ryzen 7 5800X ; variation sur des zones choisies pour leurs structures ; `threads.count` au-delà de la
formule ; génération parallèle sur le Ryzen 7 5800X.

Le gain de `rewrites-chunk-serializer` sur les débits : le mod de mesure écoute la sauvegarde des chunks, le module se
retire donc pendant les mesures.

## Génération rapide : cellules deux fois plus larges (26/12/2026)

Mini PC (Ryzen 7 PRO 6850U), serveur dédié, 8 Go, génération de terrain neuf, deux lancements de chaque, alternés.

| Monde | Lancement 1 | Lancement 2 |
|---|---|---|
| Normal | 85,2 chunks/s | 85,8 chunks/s |
| Rapide | 97,3 chunks/s | 95,5 chunks/s |

Soit + 11 à + 14 % ; 7,4 cœurs occupés dans les deux cas. Moyennes sur **toutes** les passes : la plupart ont été
rejetées pour 6 à 7 % de charge extérieure, à lire comme un ordre de grandeur. Différences de terrain :
`docs/generation-rapide.md`.

## Un modpack de 300 mods, serveur dédié (27/12/2026)

Mini PC (Ryzen 7 PRO 6850U), Forge 47.4.20, 8 Go, environ 310 jars dont plusieurs mods de génération et de structures
(TerraBlender, ModernFix, Starlight compris). Trois mods purement client retirés des deux cas. Prégénération par Chunky,
même graine, **un seul lancement de chaque**, machine réservée à la mesure.

| Dimension | Chunks | Sans EriPerf | Avec EriPerf | Rapport |
|---|---|---|---|---|
| Overworld | 10 201 | 466 s (22 chunks/s) | 151 s (68 chunks/s) | × 3,1 |
| Nether | 1 681 | 51 s | 10 s | × 5,1 |
| End | 1 681 | 42 s | 8 s | × 5,3 |
| Lune (dimension moddée) | 1 681 | 50 s | 22 s | × 2,3 |
| Total | 15 244 | 609 s | 191 s | × 3,2 |

- Les zones de moins d'une minute sont chronométrées à la seconde près : leur rapport est approximatif.
- Structures dans les chunks communs : 177, 3, 10 et 6 départs, les mêmes avec et sans ; dans l'Overworld, un seul
  chunk a des pièces différentes (une épave échouée). Spawners et coffres à butin à moins de 1 % près.
- Lignes d'erreur et d'avertissement du serveur : les mêmes ensembles d'erreurs, autant d'avertissements.
- Aucun client essayé pendant ces mesures.

### Le même pack côté client, en solo (27/12/2026)

EriPerf 0.1.0, 313 fichiers dans `mods/`, dont Oculus, Embeddium, ModernFix, Starlight, SmoothChunk et DimThread.
Monde normal créé, puis environ 5 minutes de jeu automatisé.

- Aucun plantage, aucune erreur du mod au journal, aucune trace d'accès entre fils.
- Un seul avertissement venu d'un fil du mod : `Tried to access a block entity before it was created`, une fois.
  Cause non établie ; absent des essais serveur, avec comme sans le mod.
- Zone de départ : 22,9 s avec, 23,6 s sans, un lancement de chaque : pas de gain mesurable.
- Pas essayé : shaders allumés, vol au loin, autres dimensions, longue partie, rechargement d'un monde.
- Ensuite, avec le même pack, la création de monde a échoué (`Couldn't place player in world`), de façon
  intermittente : `ConcurrentModificationException` dans la génération des réservoirs d'Immersive Petroleum.
  Sur un serveur avec ce mod et Immersive Engineering, deux fils y entraient à la fois (3 mondes sur 3) ; depuis la
  0.1.1, un seul (3 sur 3).
- Côté client avec la 0.1.1 : 20 mondes créés avec Immersive Petroleum présent, aucun refus du joueur (essai rapporté,
  pas refait ici).

## Nombre de fils et vol très rapide (29/12/2026)

Mini PC (Ryzen 7 PRO 6850U, 8 cœurs), serveur dédié de développement avec 7,2 Go de tas et son client sur la même
machine, terrain neuf (graine 2812202609), véhicule d'un autre mod à 350 blocs par seconde, distance de vue 10.
EriPerf 0.1.4, réglages par défaut sauf `threads.count`. Enregistrement JFR ; une à deux passes par réglage.

| Fils de calcul | Colonnes finies par seconde | Temps processeur des fils par colonne | Tick p99 | Charge de la machine |
|---|---|---|---|---|
| 6 (défaut ici) | 41,2 et 39,6 | 130 et 134 ms | 27 et 35 ms | 75 % |
| 8 | 43,5 et 40,5 | 153 et 169 ms | 33 et 39 ms | 85 % |
| 12 | 38,6 et 37,3 | 208 et 224 ms | 52 et 63 ms | 92 à 95 % |

- À 6 fils, ils sont occupés à plus de 90 % pendant le vol ; le fil du serveur (0,5 cœur), la lumière (0,2) et
  l'ordonnanceur (0,05) ne le sont pas.
- Au-delà de 6, chaque fil avance moins vite : 8 reste dans le bruit, 12 fait moins bien et allonge les ticks.
- Temps des fils, première passe à 6 fils : relief (`noise`) 46 %, surface 14 %, calcul de bruit dont l'étape n'est
  pas dans la pile 10 %, décors 5,5 %, carvers 2 %, le reste 22 %.
- La compilation JIT prenait encore 2 à 3 cœurs pendant le vol (serveur démarré depuis une minute environ) : un
  serveur chaud n'a pas été mesuré, ni une machine sans le client.

## Modules propres : fluides, bloc porteur, tirages au hasard, nom des armures (02/01/2027)

Mini PC (Ryzen 7 PRO 6850U), Forge 47.4.20, serveur dédié et client sur la même machine, EriPerf 0.1.4 publiée contre la
même avec ces modules, 14 autres mods d'optimisation des deux côtés (Embeddium, Canary, ServerCore, ModernFix, Starlight, AI
Improvements...). Scène fixe : machines de redstone, élevage, monstres, village, champs, vols. Quatre passages de
14 minutes dans l'ordre avant, après, après, avant ; 281 s mesurées à chaque fois, enregistrement JFR.

| Part du fil du serveur | Avant | Après |
|---|---|---|
| Recherche des fluides autour des entités | 5,5 et 5,0 % | 2,7 et 2,8 % |
| Bloc porteur | 3,1 et 2,8 % | 2,1 et 1,8 % |
| Tirages au hasard des chunks | 6,1 et 5,6 % | 4,3 et 5,2 % |
| Mémoire allouée pendant la mesure | 26,2 et 26,5 Go | 22,0 et 21,7 Go |

| Part du fil d'affichage | Avant | Après |
|---|---|---|
| Nom de la texture des armures | 1,9 et 1,5 % | 0,3 et 0,5 % |
| Sa part de la mémoire allouée | 7,4 et 6,6 % | 0,5 et 0,5 % |

| Tick moyen (ms) | Avant | Après | Écart |
|---|---|---|---|
| Vol, terrain connu | 28,0 et 29,3 | 26,3 et 26,4 | -8 % |
| Vol, terrain neuf | 30,2 et 30,1 | 27,5 et 28,3 | -7 % |
| Champs | 22,9 et 23,6 | 21,6 et 22,7 | -5 % |
| Village | 19,8 et 22,2 | 20,3 et 19,8 | -4 % |
| Décor | 15,2 et 16,3 | 15,2 et 15,1 | -4 % |
| Élevage | 17,2 et 19,3 | 18,0 et 17,8 | -2 % |
| Interfaces | 19,9 et 22,4 | 21,0 et 21,3 | 0 % |
| Machines | 30,9 et 34,1 | 33,0 et 32,3 | 0 % |
| Combat | 20,9 et 24,8 | 22,4 et 23,9 | +1 % |
| Moyenne des neuf scènes | 22,8 et 24,7 | 22,8 et 23,1 | -3 % |

- Deux passages identiques diffèrent de 8 % en moyenne avant, de 1 % après : seuls les deux vols sortent nettement de
  cet écart. Le reste est à lire comme « pas plus lent ».
- La moyenne d'images par seconde ne change pas de façon mesurable.
- La mémoire compte les relevés JFR du fil du serveur, sans le premier, qui porte tout le passé du fil.

Vérification (`debug.verifyShortcuts`, le calcul du jeu refait à côté de chaque raccourci) : deux essais, l'un dans la
scène ci-dessus avec de l'eau, de la lave et des barrières posées et retirées sans cesse, l'autre avec environ 310 mods
de contenu. **Aucune différence.**

| Comparaisons, au moins | Scène, serveur | Scène, client | 310 mods, serveur | 310 mods, client |
|---|---|---|---|---|
| Fluides | 21 millions | 10 000 | 2 millions | 10 000 |
| Bloc porteur | 5 millions | 10 000 | 10 000 | 10 000 |
| Tirages au hasard | 34 millions | sans objet | 49 millions | sans objet |

Le journal écrit le compte à 10 000 puis à chaque million. Le nom de la texture des armures n'est pas comparé en jeu :
seuls ses tests unitaires le couvrent.

## Particules d'ambiance, et un essai écarté (02/01/2027)

Même machine, même scène et même ordre de passage que la section précédente. Avant et après sont le même jar, les deux
réglages essayés coupés ou actifs.

| Part du fil d'affichage | Avant | Après |
|---|---|---|
| Recherche du biome pour les particules d'ambiance | 2,6 et 2,8 % | 0,8 et 1,0 % |
| Tri des entités visibles (essai écarté) | 14,3 et 14,5 % | 14,5 et 15,0 % |

La moyenne d'images par seconde ne change pas de façon mesurable : 440,9 et 448,8 avant, 442,6 et 445,8 après.

**Écarté : tester la boîte d'une entité contre le champ de vision avant de lire le reste de l'entité.** Aucune différence
avec le jeu sur 76 millions d'entités écartées, mais aucun gain. Le temps n'est pas dans le calcul : il est dans l'attente
de la mémoire à la première lecture de chaque entité, et cette lecture a seulement changé de place. Gagner là demanderait
d'écarter des groupes entiers d'entités sans les lire une par une.

Vérification des particules d'ambiance (`debug.verifyShortcuts`) :

| Comparaisons, au moins | Scène, avec trois biomes du Nether posés | 310 mods |
|---|---|---|
| Biomes évités | 8 millions, 0 différence | 9 millions, 0 différence |
