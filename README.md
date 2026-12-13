# EriPerf

Mod Forge 1.20.1 pour générer et charger les chunks plus vite.

**Portage non officiel** de [C2ME](https://github.com/RelativityMC/C2ME-fabric)
(Fabric) vers Forge. Ce projet n'est ni affilié aux auteurs de C2ME, ni approuvé
par eux.

## État

En construction. Le portage n'a pas commencé : ce dépôt ne contient pour l'instant
que le socle et les outils de mesure. Aucun gain de performance n'est annoncé.

## Construire

Java 17 requis.

```
./gradlew build
```

Le jar est produit dans `build/libs/`.

Après un clone, activer le contrôle des fichiers avant commit :

```
git config core.hooksPath tools/hooks
```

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
ishland (`NOTICE`, `licenses/C2ME-MIT.txt`).
