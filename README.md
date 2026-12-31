# Cap

**Télécharger l'APK :** https://github.com/fgstein/cap/releases/download/latest/cap.apk
(mis à jour automatiquement à chaque push par GitHub Actions).

Application Android pour ne rien oublier : elle relance tant que ce n'est pas fait.

![Accueil](docs/screenshots/1_accueil.jpg) ![Objectifs](docs/screenshots/5_objectifs.jpg) ![Alarme](docs/screenshots/3_alarme.jpg) ![Réglages](docs/screenshots/4_reglages.jpg)

## Principe

- Une chose à faire est due dans la journée, ou à une heure précise.
- Dans la journée : rappel à 9 h, puis toutes les heures. À heure fixe : à l'heure dite, puis toutes les 30 min.
- Importante : alarme plein écran avec vibration, même en silencieux, puis toutes les 30 min.
- Chaque rappel propose « Fait », « +1 h » et « Demain ».
- Silence la nuit : 21 h - 8 h en semaine, minuit - 9 h les nuits de vendredi et samedi. Une heure choisie exprès sonne quand même.
- Récurrences : chaque jour, certains jours de la semaine ou chaque mois. « Fait » avance à la prochaine date, sans jamais créer de doublon.
- Objectifs : un nombre de fois par semaine avec le total des semaines réussies, ou rien à compter (« Être plus détendu »). Une notif le matin si un jour est choisi.
- Bouton dans le volet rapide avec le nombre de choses à faire. Dans la barre du haut, toutes les notifs portent ce nombre.
- Notif verte permanente pour les objectifs : un à la fois, elle change toutes les heures hors silence.
- Mode privé, par élément ou pour tout : notifs, alarme et widget n'affichent que le début des mots.
- Bilan du soir (21 h) : ce qui reste, et « Tout à demain » (annulable), aussi présent dans la notif du compteur.
- Note facultative sur une tâche, visible seulement quand on l'ouvre.
- Sauvegarde chaque jour dans un fichier au choix (téléphone ou Drive), et restauration.
- Compteur permanent en haut de l'écran, et widget à cocher.
- Fréquences et silence réglables. Aucun accès à Internet.

## Compiler

Prérequis : JDK 17+ et le SDK Android (plateforme 36), indiqué dans `local.properties` (`sdk.dir=...`).

```bash
./gradlew testDebugUnitTest   # tests
./gradlew assembleRelease     # APK : app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # captures d'écran dans app/build/ecrans
```

## S'y retrouver

- `Planner.kt` : quand rappeler (fréquences, silence), sans dépendance à Android
- `Recurrence.kt`, `Goal.kt`, `Privacy.kt` : prochaine date, semaines réussies, titres masqués
- `Reminders.kt` : toute modification passe par là, puis `refresh()` met à jour notifications, alarme, widget et prochain réveil
- `Notifs.kt`, `AlarmService.kt`, `CapWidget.kt` : ce que l'on voit et entend hors de l'appli
- `ui/` : les écrans

Police : Inter Tight, licence OFL (`licences/`).
