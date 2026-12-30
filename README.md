# Caddio

Liste de courses Android en forme de ticket de caisse.

## Fiche projet

| | |
|---|---|
| Stack | Kotlin 2.2, Jetpack Compose, sans WebView ni serveur |
| applicationId | `fr.caddio.app.essai` (APK distribué pour l'instant, affiché « Caddio »), `fr.caddio.app` (réservé à l'app définitive) |
| Android | minSdk 26, targetSdk 36 |
| Workflow | `.github/workflows/android.yml` : tests, APK en artifact, puis Release si le `versionName` est nouveau, à chaque push sur `main` ou `claude/**` |
| Version | `versionName` à la main dans `app/build.gradle.kts`, `versionCode` = numéro du run GitHub Actions |
| Données | tickets et tickets enregistrés dans `files/tickets.json`, écriture atomique (`TicketStore.kt`) |
| Partage | photo PNG du ticket dans `cache/partage`, via FileProvider (`TicketPicture.kt`) |
| Signature essai | `app/essai.keystore`, clé publique réservée à `fr.caddio.app.essai` |
| Signature principale | à définir. Le build `release` lit `CADDIO_KEYSTORE`, `CADDIO_STORE_PASSWORD`, `CADDIO_KEY_ALIAS` et `CADDIO_KEY_PASSWORD` |

## Commandes

```bash
./gradlew testDebugUnitTest
```

```bash
./gradlew assembleEssai
```

Les tests d'écran déposent leurs captures dans `app/build/captures`.

Police Martian Mono sous licence SIL OFL (`app/src/main/assets/martian_mono_OFL.txt`).
