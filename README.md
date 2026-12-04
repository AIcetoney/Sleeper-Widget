# Sleeper Widget

Personal Android home-screen widgets for Sleeper fantasy football.

- **Sleeper Matchups**: every league's score and win chance, one line each (a 2-column grid on tablets).
- **Sleeper My Team**: one league at a time, your starters against your opponent's slot by slot. Arrows switch leagues.

Tap a league to open it in the Sleeper app. Tap the time to refresh.

## How it updates

Scores refresh every 15 minutes during NFL game windows and roughly twice a day otherwise. The player list downloads once a week and projections every 3 hours.

Win % is calculated here, not taken from Sleeper: expected final score = points so far + projected points still to come, with uncertainty for every player yet to play. Projections and the game schedule come from Sleeper endpoints that aren't in its official docs, so they could change without notice.

## Install and updates

**Download the latest APK:** https://github.com/AIcetoney/Sleeper-Widget/releases/latest/download/sleeper-widget.apk

Open that link on the phone, then open the downloaded file to install or update.

Every push to `main` builds a signed APK on GitHub Actions and publishes it as a release. Install [Obtainium](https://github.com/ImranR98/Obtainium) on the phone and add this repo's URL to get updates automatically.

Signing uses four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. If a build fails, the last 400 lines of its log are saved on the `ci-logs` branch.

Personal, non-commercial use of the Sleeper API.
