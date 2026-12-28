# BG Tracker

Assistant pour les **Champs de bataille** de Hearthstone : meilleur coup du tour, chances de victoire, ordre des serviteurs, compos jouables et relecture des parties.

Projet personnel et gratuit. Appli non officielle, sans lien avec Blizzard. L'appli existe en français et en anglais.

*Battlegrounds assistant for Hearthstone: best move each turn, win odds, minion order, playable comps and game reviews. The app is available in English (Settings > Language). Unofficial, free, not affiliated with Blizzard.*

**[Documentation](https://cricricri01.github.io/BgTracker/)** · installation, réglages, aide (français et anglais)

## Télécharger

Les fichiers sont sur la page [Releases](https://github.com/cricricri01/BgTracker/releases/latest).

| Appareil | Fichier |
|---|---|
| Tablette ou téléphone Android 8 et plus | `BGTracker.apk` |
| PC avec Windows 10 ou 11, 64 bits | `BGTracker-Windows.exe` |
| Mac avec puce Apple (M1 et suivantes), macOS 11 et plus | `BGTracker-Mac.pkg` |

**Android** : ouvre l'apk et autorise l'installation. L'accueil de l'appli guide ensuite pour l'accès aux journaux du jeu, avec le débogage sans fil ou Shizuku.

**Windows** : le fichier n'est pas signé. Si « Windows a protégé votre ordinateur » s'affiche, clique sur « Informations complémentaires » puis « Exécuter quand même ». L'appli s'installe pour toi seul, sans droits d'administrateur. Clique sur « Préparer », puis relance Hearthstone. La version Windows est toute nouvelle.

**Mac** : le paquet n'est pas signé par Apple. Ouvre-le une première fois, puis va dans Réglages Système → Confidentialité et sécurité → « Ouvrir quand même ». Lance l'appli, clique sur « Préparer », puis relance Hearthstone. La version Mac est toute nouvelle.

L'appli prévient quand une nouvelle version est publiée ici, et un bouton la télécharge puis ouvre l'installateur. C'est toujours toi qui confirmes.

## Code signing policy

Le fichier Windows n'est pas encore signé : une demande est en préparation auprès de la fondation SignPath, qui signe gratuitement des logiciels libres. *The Windows file isn't signed yet; an application to the SignPath Foundation is being prepared.* Rôles, confidentialité et règles de signature : [Code signing policy](CODE_SIGNING.md).

## Fonctionnement

L'appli lit les journaux que Hearthstone écrit sur l'appareil. Elle ne modifie pas le jeu et ne joue pas à ta place ; elle ajoute seulement quelques lignes à `log.config` et `client.config` pour activer ces journaux. Les parties restent sur tes appareils ; la synchro se fait directement de l'un à l'autre, chiffrée.

## Compiler

- Android : `sh build.sh` (paquets Ubuntu en tête du fichier). Sans `perso.keystore`, une nouvelle clé est créée : l'apk ne pourra pas remplacer la version officielle.
- Windows : `win/prepare.sh` puis `win/build.py`, depuis Linux, mode d'emploi en tête du fichier.
- Mac : `mac/pkg.py`, mode d'emploi en tête du fichier.
- Simulateur : `sim/build.sh`
- Anglais : les phrases sont dans `lang/`, puis `python3 sim/en.py` refait `assets/en.tsv`

## Licences et sources

- Code sous licence GPL-3.0, voir `LICENSE`.
- Simulateur de combat : BG Sim de JenyaYDN, GPL-3.0.
- Statistiques : Firestone. Noms et images des cartes : HearthstoneJSON.
- Version Windows : Java (Temurin), Node, JmDNS (Apache 2.0) et SLF4J (MIT).
- Police Barlow (OFL), API Shizuku et spake2-java : licences dans `assets/` et `lib/`.
