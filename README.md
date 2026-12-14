# Game Hive

Tous les jeux du téléphone dans une seule grille, pour les lancer depuis un seul endroit.
Appli Android en français, en Material You ou dans le thème miel du logo, sans connexion
Internet ni dépendance (≈ 125 Ko).

- **Détection automatique** des jeux installés (catégorie « jeu » d’Android). En option,
  aussi les applis faites avec un moteur de jeu (Unity, Unreal, Godot…) mal classées.
- **Mise à jour seule** après une installation ou une désinstallation.
- **Ajout et retrait** à la main de n’importe quelle appli (bouton « Ajouter »).
- **Dossiers** pour ranger les jeux (Émulation, Gacha, RPG…), avec aperçu des icônes.
- **Recherche** par nom (accents ignorés, Entrée lance le premier résultat) ;
  **tri** A→Z, Z→A, joués récemment ou installés récemment.
- **Icônes** : celles du système, à thème Material You (Android 13+) ou d’un pack d’icônes
  ADW/Nova installé. Android ne laisse pas une appli lire les icônes choisies par le
  lanceur : choisissez le même pack que lui pour avoir les mêmes.
- Appui long sur un jeu : Jouer, Ranger, Retirer, Infos, Désinstaller.

Aucun compte, aucune publicité.

## Installation

- **F-Droid** (mises à jour automatiques) : Game Hive est dans le même dépôt que
  [Still](https://github.com/DeepWaters82/Still), [Andromate](https://github.com/DeepWaters82/Andromate)
  et [Caféine](https://github.com/DeepWaters82/Cafeine). Dans F-Droid, Réglages › Dépôts › **+**,
  coller l’adresse ci-dessous (ou l’ouvrir sur le téléphone), puis chercher Game Hive :
  `https://deepwaters82.github.io/Still/repo?fingerprint=BA48D774196C0C67E27DDC17EAAD0447BCB0E9DF7DEE97B56AC3B19058BA8ED1`
- **Obtainium** : ajouter `https://github.com/DeepWaters82/GameHive` ;
- ou télécharger le dernier APK dans les [Releases](https://github.com/DeepWaters82/GameHive/releases).

Android 10 ou plus récent.

**Signature** : APK signés avec la clé de Game Hive. Empreinte SHA-256 du certificat :
`89:92:ba:91:77:24:77:65:e9:b9:ff:9a:57:f3:ee:4d:d1:ac:77:e7:e9:a5:90:11:36:f8:25:3b:31:5a:4d:ef`.

## Autorisations

- **Voir les applis installées** (déclaré par `<queries>`) : trouver les jeux et les packs d’icônes.
- **Demander la désinstallation** : bouton Désinstaller (Android demande toujours confirmation).

Aucune autorisation Internet.

## Compiler

JDK 21 et SDK Android (API 36), Gradle 9.3.1 :

```
gradle assembleRelease
```

L’APK release est signé avec la clé de l’auteur si `%USERPROFILE%\.android-keys\gameshive.properties`
existe (créé par `tools/creer-cle.ps1`) ; sinon avec la clé de débogage.

## Licence

[GPL-3.0](LICENSE)
