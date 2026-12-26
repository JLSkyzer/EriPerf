# Génération rapide

Une option, **désactivée par défaut**, qui génère le terrain neuf un peu plus vite en échange d'un terrain un peu
différent de celui du jeu.

## L'activer

- **En solo** : à la création du monde, onglet « Monde », bouton « Génération rapide (EriPerf) ».
- **Sur un serveur dédié** : avant de créer le monde, `fastworldgen.newWorlds = true` dans `config/eriperf.toml`.
  Cette clé donne aussi la position de départ du bouton en solo.

Le choix se fait **à la création du monde et ne se change plus**. Il est écrit dans le dossier du monde
(`eriperf-worldgen.properties`) : ne pas modifier ni supprimer ce fichier, et le garder avec les sauvegardes. Un monde
existant reste un monde normal.

## Ce qui change

Le jeu calcule la forme du terrain sur des cellules de 4 blocs de large ; ce mode prend des cellules de 8 blocs.
Comparaison avec un monde normal de même graine, sur 5184 chunks d'une seule zone (26/12/2026) :

| | Monde rapide contre monde normal |
|---|---|
| Hauteur du terrain | 87 % des colonnes à 1 bloc près, 5,6 % à plus de 4 blocs (arbres compris ; entre deux lancements normaux : 96 % et 2 %) |
| Sous y = 48 : air des grottes | − 4,4 % |
| Sous y = 48 : eau | − 4,6 % |
| Sous y = 48 : minerais | + 0,9 % |
| Structures | les mêmes 33, à 1 bloc près en hauteur |

À l'œil, en vue de dessus, la différence est à peine visible.

## Ce que cela rapporte

Environ **10 % de chunks neufs en plus par seconde** (mesuré entre 11 et 14 % sur un mini PC à 8 cœurs, serveur
dédié, avec de la charge extérieure : ordre de grandeur, pas une valeur à la décimale). Rien ne change au rechargement.

## Limites

- Seul l'Overworld est concerné (normal, grands biomes, amplifié). Le Nether et l'End restent ceux du jeu. Un monde
  plat ou un générateur propre à un mod n'est pas concerné, et le journal le dit.
- Essayé avec le terrain du jeu seul. Les grands biomes, l'amplifié et les mods de terrain (Terralith...) n'ont pas
  été essayés.
- **Retirer le mod** : le monde s'ouvre toujours, mais les chunks nouveaux sont générés normalement ; des marches
  peuvent apparaître à la frontière avec le terrain déjà là. Même chose avec `-Deriperf.disabled=true` ou
  `base.enabled = false`.
