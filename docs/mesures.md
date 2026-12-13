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

## Pas encore mesuré

Solo (client et serveur intégré), variation du jeu contre lui-même.
