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

## Licences

MIT (`LICENSE`). Le travail repris de C2ME est sous MIT, Copyright (c) 2021-2024
ishland (`NOTICE`, `licenses/C2ME-MIT.txt`).
