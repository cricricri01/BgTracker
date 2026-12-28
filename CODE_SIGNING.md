# Code signing policy

*Politique de signature du code. En français plus bas.*

**Status:** the Windows installer is not signed yet. The project is applying to the SignPath Foundation open source program. If it is accepted, Windows releases will use: free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org). The publisher shown by Windows will then be "SignPath Foundation".

## What is signed

Only `BGTracker-Windows.exe` and the program files built from this repository. Third-party files shipped with the app (Java runtime, Node.js, JmDNS, SLF4J) come from their official distributions and are not signed in the name of this project.

## How releases are built

Releases are built by GitHub Actions from this public repository, with [`release.yml`](.github/workflows/release.yml). The Java and Node.js downloads have fixed versions and checksums. Files built on a personal computer are never signed.

## Team roles

| Role | Who |
|---|---|
| Author, reviewer | [@cricricri01](https://github.com/cricricri01) |
| Approver | [@cricricri01](https://github.com/cricricri01) |

Changes proposed by anyone else are reviewed before they are merged. Every signing request is approved by hand. Accounts with access to the repository or to SignPath must use multi-factor authentication.

## Privacy policy

- No account, no ads, no analytics. The project has no server.
- Games, settings and logs stay on the user's devices.
- The app downloads public data from Firestone (`static.zerotoheroes.com`) and HearthstoneJSON (`api.hearthstonejson.com`, `art.hearthstonejson.com`), and checks for new versions on GitHub (`api.github.com`). It sends no game data. Like any website, these services see the IP address that makes the request.
- Syncing is optional. It happens directly between the user's own paired devices on the local network, and it is encrypted.

## Changes made to the computer

The installer works for the current user only, without administrator rights, and adds an uninstaller. When the user clicks "Prepare", the app adds a few lines to Hearthstone's `log.config` and `client.config` to turn on the game's own logs. If Windows protects that folder, it asks the user first. These lines stay after uninstalling and are harmless; they can be deleted by hand.

## Report a problem

Open an [issue](https://github.com/cricricri01/BgTracker/issues) if a signed file looks wrong or breaks this policy.

---

## En français

L'installateur Windows n'est pas encore signé. Le projet demande la signature gratuite de la fondation SignPath, réservée aux logiciels libres. Si elle est acceptée, Windows affichera « SignPath Foundation » comme éditeur. Seuls les fichiers compilés par GitHub à partir de ce dépôt public seront signés, et chaque signature sera validée à la main par @cricricri01.

L'appli n'a ni compte, ni publicité, ni statistiques d'usage. Tes parties restent sur tes appareils. Elle télécharge des données publiques (Firestone, HearthstoneJSON) et vérifie les nouvelles versions sur GitHub.
