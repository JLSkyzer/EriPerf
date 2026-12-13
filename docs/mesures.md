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

## Pas encore mesuré

Solo (client et serveur intégré) ; variation sur des zones choisies pour leurs structures.
