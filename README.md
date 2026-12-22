# StreakProof

Habit streaks you prove with a photo, checked by a vision model **on your phone**. No server, no account.

> Early development: photo verification is not in the app yet.

- Kotlin + Compose Multiplatform, Material 3 Expressive. Android 12+ first.
- Planned model: Gemma 4 E2B through LiteRT-LM, then Gemini Nano on supported phones.

## Build

Builds run on GitHub Actions only when asked:

- push a version tag: `git tag v0.1.0 && git push origin v0.1.0` publishes a Release with the APK
- or Actions > Build APK > Run workflow

Locally (JDK 21 and Android SDK needed): `./gradlew :androidApp:assembleDebug`

## License

Apache-2.0. Project skeleton based on [Kotlin/KMP-App-Template](https://github.com/Kotlin/KMP-App-Template).
