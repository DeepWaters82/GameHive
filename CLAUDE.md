# CLAUDE.md — Game Hive

**Game Hive** (appelé Games Hive jusqu’à la 0.1.0 ; dossier et paquet `gameshive` gardés pour ne pas changer d’identifiant) : lanceur de jeux Android. Regroupe tous les jeux du téléphone dans une grille Material You, avec recherche, tri, ajout/retrait manuel et dossiers. Interface en français. Aucun compte, aucune publicité, **aucune autorisation Internet**.

## Principes

- Même approche que `Still/` : **Kotlin + vues du framework uniquement**, aucune dépendance (ni AndroidX, ni Compose), interface construite en code (pas de layouts XML). APK release ≈ 125 Ko. Ne pas ajouter de bibliothèque sans le demander.
- Couleurs : réglage **Material You** (Android 12+, activé par défaut) = couleurs du système (`res/values-v31`, `values-v34`) ; désactivé, ou avant Android 12 = **thème miel** du logo (`honey.xml` dans `values` et `values-night`, primaryContainer #F7A21B, texte presque noir dessus). `Pal` choisit (`dynamicColors`) ; les activités appellent `applyHoney()` avant `super.onCreate` (style `HoneyOverlay` : fond de fenêtre, accent). Changer le réglage recrée les Réglages, et l’écran principal se recrée à son retour. Tout passe par `Pal`, jamais de couleur en dur.
- Logo (0.2.0) : hexagone miel en bandes horizontales, manette noire à croix et boutons miel, sur fond presque noir (`ic_launcher_fg/bg/mono`, vecteurs redessinés d’après l’image fournie par l’utilisateur).
- Seule autorisation : `REQUEST_DELETE_PACKAGES` (bouton Désinstaller). Visibilité des paquets par `<queries>` (MAIN/LAUNCHER et actions des packs d'icônes ADW/Nova/Apex).

## Fichiers (`app/src/main/java/io/github/deepwaters82/gameshive/`)

| Fichier | Rôle |
|---|---|
| `Library.kt` | `App`, `Folder`, `Prefs` (préférences `settings`), `Library` : liste des applis lanceables (`LauncherApps`), détection des jeux (`category == CATEGORY_GAME` ou `FLAG_IS_GAME`, et en option le moteur de jeu repéré dans l'APK : libunity, libil2cpp, libUE4, godot, cocos, yoyo, gdx, defold, solar2d, renpy ; résultat en cache `engine_cache` par `lastUpdateTime`). Ajoutés/retirés à la main et dossiers (JSON) dans les préférences `library`, dernières parties dans `played`. `LauncherApps.Callback` → rechargement 300 ms après une installation ou une désinstallation ; aussi à chaque `onResume` |
| `Icons.kt` | Icônes : `system` (icône du système, forme et thème de l'appareil), `themed` (monochrome Material You, Android 13+), `pack:<paquet>` (pack ADW/Nova : `appfilter.xml`, iconback/mask/upon/scale). Cache `LruCache` + 2 fils ; `Icons.version` change à chaque changement de style ou de couleurs |
| `Tiles.kt` | Grille : `TileView` (icône + nom, enfoncement animé), `FolderArt` (aperçu 2×2 des 4 premiers jeux), `TileAdapter`, `columnsFor` (~86 dp par colonne, 3 minimum), `launchGame` (révélation depuis l'icône) |
| `MainActivity.kt` | Écran principal : titre et compte, barre de recherche (sans accents, Entrée lance le premier résultat), bouton de tri, menu ⋮, grille (dossiers puis jeux hors dossier ; en recherche : tout ce qui correspond), bouton « Ajouter » qui se replie au défilement. Feuilles : jeu (Jouer, Ranger, Sortir du dossier, Retirer, Infos, Désinstaller), dossier, tri, menu |
| `FolderPanel.kt` | Dossier ouvert : carte par-dessus un voile. Animation (0.2.0) en « transformation de conteneur » : un seul avancement `t` (0 = confondue avec l’aperçu du dossier, 1 = ouverte) règle position, taille découpée (`outlineProvider` + `clipToOutline`), coins, couleur (secondaryContainer → containerHigh), contenu et voile ; le contenu grandit avec la carte (zoom : échelle = max des rapports largeur/hauteur, l’autre sens découpé) ; ouverture `Motion.emphasizedDecel` 450 ms, fermeture `Motion.closing` (0.4, 0, 0.2, 1) 330 ms jusqu’à l’aperçu (la courbe d’ouverture jouée à l’envers traîne puis se jette sur l’aperçu : vérifié image par image) (`MainActivity.folderTile`, relu à la fermeture), interrompable. Titre à toucher pour renommer, + pour choisir les jeux |
| `Sheets.kt` | `Sheet` (feuille du bas, bord à bord jusque sous la barre de navigation en Android 11+), dialogues `askName` (suggestions Émulation, Gacha, RPG…), `confirm`, `pickGames` (choix multiple) |
| `ManageActivity.kt` | « Ajouter ou retirer des jeux » : toutes les applis avec un interrupteur, filtres Toutes / Dans Games Hive / Autres applis. `Screen` = base des écrans secondaires |
| `SettingsActivity.kt` | Réglages : style d'icônes, colonnes (Auto, 3–7), noms des jeux, détection par moteur, à propos |
| `Ui.kt` | `Pal`, `Motion`, aides de vues, boutons, `M3Switch`, `fold()` (minuscules sans accents) |

## Compiler

Comme Still : JDK 21 de `%LOCALAPPDATA%\Android\jdk21`, Gradle 9.3.1 hors ligne, AGP 9.1.1, Kotlin forcé en 2.4.21.

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Android\jdk21"
& "$env:LOCALAPPDATA\Android\gradle-9.3.1\bin\gradle.bat" --offline assembleRelease
Copy-Item app\build\outputs\apk\release\app-release.apk dist\GameHive-<version>.apk
```

**Signature** : clé de l’utilisateur `%USERPROFILE%\.android-keys\gameshive-release.jks` + `gameshive.properties` (alias `gamehive`, `CN=Game Hive`), créée par lui avec `tools/creer-cle.ps1` (ne jamais lire ni afficher le mot de passe). Empreinte SHA-256 : `8992ba9177247765e9b9ff9a57f3ee4dd1ac77e7e9a5901136f8253b315a4def`. Les installations signées avec la clé de débogage (0.1.0, 0.2.0 de test) doivent être désinstallées avant (dossiers et réglages perdus) : demander avant. Monter `versionCode`/`versionName` à chaque livraison.

## Points d'attention

- Android ne laisse pas une appli lire les icônes **du lanceur** de l'utilisateur : on propose l'icône du système, l'icône à thème, ou le même pack d'icônes que le lanceur.
- **GridView** : dans `TileAdapter.getView`, ne jamais remplacer les `LayoutParams` d'une vue recyclée, seulement changer leur hauteur. Les remplacer efface le drapeau `forceAdd` que GridView met sur l'enfant mesuré d'avance : il est alors rattaché sans être attaché à la fenêtre, et ses `invalidate` se perdent (icônes qui n'apparaissent pas dans l'aperçu des dossiers ou la recherche).
- Kotlin : `else @Suppress("…") { … }` crée un lambda annoté qui ne s'exécute jamais. Mettre `@Suppress` sur une fonction à part.
- `setOnScrollListener` appelle `onScroll` tout de suite : garder `setFabExtended` protégé (`::fabLabel.isInitialized`).
- Vérifier une animation : `adb shell screenrecord --time-limit 4 /data/local/tmp/x.mp4` pendant les touchers, puis images une à une avec le ffmpeg de Screenpresso (`%LOCALAPPDATA%\Learnpulse\Screenpresso\FFmpeg\ffmpeg.exe -i x.mp4 -vsync 0 …`, ~90 images/s sur le Nothing ; ne pas rééchantillonner à 30 images/s, ça trompe) et planche avec le filtre `tile`.
- Avant chaque toucher par adb, vérifier que Game Hive est au premier plan (`dumpsys activity activities | grep topResumedActivity`) : le téléphone peut servir à autre chose en même temps.
- Tests sur téléphone (Pixel 10a, Android 17) : lancer par `am start -n io.github.deepwaters82.gameshive/.MainActivity`, captures dans `/data/local/tmp/` (jamais `/sdcard/`), `MSYS_NO_PATHCONV=1` dans Git Bash. Le téléphone se verrouille vite : demander avant de passer `svc power stayon true`, et remettre `false` après.

## Publication (0.2.0, 2026-12-14)

- Dépôt public https://github.com/DeepWaters82/GameHive (GPL-3.0, branche `main`, identité locale `DeepWaters82` + adresse noreply). `dist/` et les clés ne sont pas suivis.
- Livrer une version : monter `versionCode`/`versionName`, ajouter `fastlane/metadata/android/<langue>/changelogs/<versionCode>.txt`, compiler, vérifier la signature (`apksigner verify --print-certs`), copier dans `dist`, commit + étiquette `v<version>` + push, `gh release create v<version> dist\GameHive-<version>.apk --repo DeepWaters82/GameHive` (notes en français), puis `gh workflow run fdroid.yml --repo DeepWaters82/Still` (sinon le cron quotidien la prend). Publier demande l'accord de l'utilisateur.
- **F-Droid** : dans le dépôt de Still (« Still, Andromate, Caféine et Game Hive », `https://deepwaters82.github.io/Still/repo`), voir `APPS` dans `Still/.github/workflows/fdroid.yml` et `Still/fdroid/metadata/io.github.deepwaters82.gameshive.yml`.
- Captures (`fastlane/.../images/phoneScreenshots/1-5.png`, mêmes images dans les deux langues) : Pixel 10a, grille, dossier Émulation, menu d’un jeu, grille et réglages en thème miel. Elles montrent les vrais jeux du Pixel (accord de l’utilisateur).
- Gradle depuis Git Bash échoue (« Unable to establish loopback connection ») : compiler depuis PowerShell. Lancer l’appli par `am start -n io.github.deepwaters82.gameshive/.MainActivity`, pas `monkey`.
