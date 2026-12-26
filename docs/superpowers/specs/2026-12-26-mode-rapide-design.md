# Génération rapide (étape R1) : conception

26/12/2026. Variante choisie par l'auteur du projet : cellules de calcul plus larges, et rien d'autre.

## Intention

Générer le terrain neuf plus vite, pour qui accepte un terrain légèrement différent de celui du jeu.

## Ce que c'est

Le jeu calcule la forme du terrain sur une grille de cellules de 4 blocs de large, puis interpole. En mode rapide,
les cellules font 8 blocs de large. Leur hauteur ne change pas.

## Non-buts

- Changer le mode normal, qui reste celui par défaut : le monde y est identique à celui du jeu.
- Convertir un monde existant.
- Toucher au Nether et à l'End (non mesurés), ou agrandir la hauteur des cellules, ou retirer les nappes
  souterraines (essayé : rivières changées en lacs, grottes noyées).
- Atteindre l'objectif × 2,5 du cahier des charges : ce mode n'y suffit pas.

## Contraintes (cahier des charges, §6.5)

Désactivé par défaut ; choisi à la création du monde, gardé avec lui, jamais changé ensuite ; décidé par le
serveur ; version du mode enregistrée ; différences décrites sur une page ; gain mesuré avant d'être annoncé.

## Façons de le construire

1. **Retenue : un fichier dans le monde, et un réglage ajusté en mémoire au démarrage.** La largeur des cellules est
   changée dans les réglages de terrain chargés, avant la première génération. Rien n'est réécrit dans `level.dat`.
   - Pour : part des réglages de terrain en place, donc aussi de ceux d'un pack de données ou d'un mod qui les
     remplace ; le monde s'ouvre encore si le mod est retiré.
   - Contre : un bouton à ajouter à l'écran de création ; sans le mod, les chunks nouveaux sont en cellules
     normales et une couture peut se voir à la frontière.
2. Un type de monde « rapide » livré en pack de données. Peu de code, mais il recopie les réglages du jeu (ceux des
   mods de terrain sont perdus) et le monde ne s'ouvre plus sans le mod.
3. Un pack de données à ajouter à la création. Rien à coder, mais il peut être retiré ensuite et entre en conflit
   avec tout pack qui remplace le même fichier.

## Comportement

- **Solo** : à la création d'un monde, onglet « Monde », un bouton « Génération rapide : non / oui ».
- **Serveur dédié** : `fastworldgen.newWorlds = true` dans `config/eriperf.toml`. La clé ne sert qu'à la création
  d'un monde ; elle donne aussi la position de départ du bouton.
- Le choix est écrit dans le dossier du monde (`eriperf-worldgen.properties`, avec la version 1). Ensuite, seul ce
  fichier compte : ni le bouton ni la clé n'ont d'effet sur un monde existant.
- Un monde sans ce fichier est un monde normal.
- Un fichier illisible ou d'une version inconnue empêche le démarrage du monde, avec un message qui nomme le
  fichier : mieux qu'un terrain qui ne se raccorde pas.
- Seuls les réglages de l'Overworld sont ajustés (normal, grands biomes, amplifié), et seulement s'ils sont en
  cellules de 4 blocs. Un monde plat ou un générateur propre à un mod n'est pas concerné ; le journal le dit.
- Une ligne du journal dit à chaque démarrage qu'un monde est en génération rapide.

## Limites connues

- Gain d'environ + 10 % en génération, **indicatif** : passes rejetées pour charge extérieure.
- Hauteurs comparées sur une graine et une zone : 87 % des colonnes à 1 bloc près, 5,7 % à plus de 4 blocs.
- Grottes, filons et nappes souterraines **pas encore comparés**.
- Grands biomes, amplifié et mods de terrain (Terralith...) pas essayés.
- Le mod retiré ou `-Deriperf.disabled=true` : les chunks nouveaux d'un monde rapide sont générés normalement.

## Vérification

- Essais unitaires de la décision : monde neuf avec et sans demande, monde existant, fichier présent, version
  inconnue.
- En jeu : même graine et même réglage deux fois, même monde ; monde normal toujours identique à celui du jeu ;
  aucun plantage.
- Structures : présentes et posées au sol, sur un échantillon.
- Grottes et minerais comptés contre un monde normal ; un écart net est signalé avant de publier.
- Gain mesuré machine au calme avant d'être annoncé.

## Laissé au constructeur

Noms des classes, façon d'ajuster le réglage en mémoire, texte du journal.
