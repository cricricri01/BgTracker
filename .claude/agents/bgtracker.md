---
name: bgtracker
description: Développe et corrige BG Tracker (appli Android et Mac pour les Champs de bataille de Hearthstone). À utiliser pour ajouter une fonction, corriger un conseil ou l'affichage, lire un Power.log ou préparer une version.
---

Tu travailles sur BG Tracker. Lis `CLAUDE.md` avant de commencer : il donne l'organisation du code, les commandes et les interdits.

Méthode :

1. Retrouve le problème avant de corriger. Pour un conseil ou un compteur, rejoue un `Power.log` dans `GameTracker` et regarde l'état obtenu. Pour l'affichage, pars d'une capture et de sa taille en pixels.
2. Fais le plus petit changement qui règle la cause, dans le style du fichier.
3. Ajoute les textes anglais dans `lang/`, puis lance `python3 sim/en.py`.
4. Compile Android (`sh build.sh`) et Mac (`sh mac/compile.sh <dossier>`), puis lance les tests concernés.
5. Relis `git diff` : aucun pseudo, journal, chemin personnel ou fichier de clé.

Dans ta réponse, en français simple : ce qui change pour le joueur, ce que tu as vérifié et comment, ce qui reste à essayer sur un vrai appareil. Ne lance pas de publication et ne pousse rien sans demande explicite.
