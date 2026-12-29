# BG Tracker

Assistant pour les Champs de bataille de Hearthstone, sur Android, Windows et Mac. Projet personnel, gratuit, non officiel, licence GPL-3.0. L'utilisateur final est un joueur : textes courts, simples, en français, avec une version anglaise.

## Où est quoi

- `src/fr/perso/bgtracker/` : l'appli, commune à Android, Windows et Mac.
  - Lecture : `Hs` (accès aux journaux), `GameTracker` (journal → état de la partie), `Recorder`, `History`, `Scan` (balayage des fichiers du jeu).
  - Conseils : `Engine` (meilleur tour), `Advisor` (choix), `Tavern` (montée), `Lobby`, `Graph` (synergies), `Counters`, `Powers` (effet des pouvoirs et des sorts), `Engine.Aim` (objectif de croissance, affiché par `goal` dans `OverlayService`), `SimView` (pont vers le simulateur).
  - Après la partie : `Coach` (bilan), `Replay`, `ReplayActivity`, `Review`, `Session` (journée et cote), `Rating` (saisie et courbe).
  - Affichage : `OverlayService` (panneau, pastilles), `Dots` (étiquettes sur les cartes), `Home`, `MainActivity`, `Ui`, `Screen`.
  - Autres : `Lang` (anglais), `Sync` et `Near` (synchro), `Update`, `Direct` et `Adb` (débogage sans fil).
- `mac/` : `rt/` réécrit `android.*` en Java2D, `src/` remplace quelques fichiers d'Android, `pkg.py` fabrique le paquet depuis Linux.
- `win/` : version Windows. Elle reprend `mac/rt` et `mac/src` ; `mac/rt/mac/Win.java` appelle Windows, `Win.ON` dit si on y est, `Screen` suit la fenêtre du jeu, `rt/` contient la découverte réseau, `app/` le lanceur C et l'installateur NSIS.
- `sim/` : simulateur de combat BG Sim (C++ → wasm) et scripts qui fabriquent les fichiers de `assets/`.
- `lang/*.txt` : traductions. `docs/` : page GitHub Pages. `test/` : bancs d'essai.

## Compiler et tester

- Android : `sh build.sh` → `dist/BGTracker.apk`. Paquets Ubuntu en tête du fichier. Faire d'abord `unset _JAVA_OPTIONS JAVA_TOOL_OPTIONS`.
- Mac : `sh mac/compile.sh <dossier>` pour les classes, `mac/prepare.sh` puis `mac/pkg.py` pour le `.pkg`.
- Windows : `win/prepare.sh <dossier>` puis `python3 win/build.py <dossier> <sortie.exe>`, depuis Linux. `Ui.MAC` veut dire « ordinateur », `Ui.WIN` Windows seulement.
- Traductions : `python3 sim/en.py` refait `assets/en.tsv`.
- Tests : classes `test/*Test.java` avec un `main`, à lancer sur PC avec `android.jar` et le JSON d'Android dans le classpath. Ceux qui rejouent une partie demandent un vrai `Power.log`, jamais publié.

## Règles de code

- Android : Java 8 sans lambda ni référence de méthode (`dalvik-exchange` ne les accepte pas). Compilé avec le SDK 23, cible 36, minimum 26 : une API plus récente passe par réflexion.
- Remplacer un fichier : toujours `Stats.swap`, jamais `File.renameTo`, qui échoue sous Windows quand la cible existe.
- Pas de XML d'interface : tout est créé en Java avec `Ui`. Pas de réseau ni de lecture de fichier sur le fil d'affichage.
- Toute modification dans `src/` doit aussi compiler avec `mac/compile.sh`. Si une méthode d'Android manque dans `mac/rt`, l'ajouter.
- Tout texte affiché s'écrit en français dans le code, et sa traduction dans `lang/` : `français => anglais`, `{}` pour les parties variables.
- Téléphone et tablette n'ont pas la même disposition de jeu : `phone()` dans `OverlayService`, constantes `P_…` dans `Dots`.
- Le journal annonce des choses avant qu'elles soient à l'écran : `ChoiceCardMgr` dit quand un choix est vraiment visible.
- Un nouveau pouvoir ou sort s'ajoute dans `Powers` ; sans entrée, il reçoit une note prudente. `test/BiasTest` mesure la part de sorts, serviteurs, montées et pouvoirs conseillés sur des parties enregistrées.
- Après un patch du jeu, `sim/patch.py` liste les cartes changées : relire celles marquées ENGINE dans `sim/bgsim.cpp`, où des valeurs sont écrites en dur, puis `sim/build.sh` et copier `sim.js` et `bgsim.wasm` dans `assets/`.
- Un conseil faux est pire que pas de conseil. Dans le doute, l'appli se tait ou dit que c'est une estimation.

## Publier une version

1. Même numéro dans `Update.java` (`VERSION`) et `AndroidManifest.xml` (`versionName`), et `versionCode` + 1.
2. Notes dans `NOTES.md`, en français puis en anglais.
3. Compiler Android, Windows et Mac, lancer les tests, mettre `docs/` à jour si l'usage change.
4. Pousser sur `main`. Le propriétaire lance lui-même Actions > Publier une version.

## À ne jamais faire

- Publier `perso.keystore`, le secret `CLE_SIGNATURE`, un journal de partie, un pseudo ou une capture montrant des joueurs.
- Changer la clé de signature : les applis installées refuseraient la mise à jour.
- Modifier la mémoire ou les fichiers du jeu au-delà des lignes de journal ajoutées par `Hs.prepare`, ou jouer à la place du joueur.
- Afficher une donnée que le journal ne donne pas, comme la cote (MMR) des adversaires.
