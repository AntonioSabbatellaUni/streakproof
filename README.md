# StreakProof

![StreakProof: habit streaks, proven by photo. Three screens: today's habits, a recognised photo with 12 days in a row, and the 16-week grid with photos.](docs/banner.png)

Take a photo of the habit you did. A vision model checks it **on your phone** and your streak grows. No server, no account.

> Early development.

- **Photo check:** it refuses photos that clearly show something else. It is not cheat-proof, and you can always mark a day by hand.
- **Any order:** do today's habits when you like.
- **Streaks:** a 16-week grid, current and best streak, and the photo and note of every day.
- **Your own habits:** any emoji, any weekdays. The five built-in habits are recognised better than custom ones.
- **Reminders** that repeat until the photo is taken.
- **Export and import** of habits and photos in one file.
- **Agents:** an optional MCP server on the phone lets Claude Code and others read streaks and add habits.
- **English and Italian.**

Needs Android 12 or later on a 64-bit ARM phone. The model is a 485 MB download, once, over Wi-Fi. Tested on a Pixel 9a only.

## How it works

Kotlin, Compose Multiplatform and Material 3 Expressive. The check is [EmbeddingGemma 2](https://huggingface.co/litert-community/embeddinggemma-2-740m-litert-lm) through MediaPipe DecisionMaker, asked which of about a dozen scenes the photo shows.

## Connect an agent

In the app: Today > Connect an agent > Turn on, then run the command it shows on your computer. Phone and computer must share a network or a VPN such as Tailscale. There is no server in between.

The agent can list habits, read history and notes, add and change habits. It cannot mark a day, delete habits or see photos. Every request needs the key shown in the app. Traffic on Wi-Fi is not encrypted, so use a network you trust or a VPN.

## Build

Builds run on GitHub Actions only when asked:

- push a version tag: `git tag v0.1.0 && git push origin v0.1.0` publishes a Release with the APK
- or Actions > Build APK > Run workflow

Locally (JDK 21 and Android SDK needed): `./gradlew :androidApp:assembleDebug`

## License

Apache-2.0. Project skeleton based on [Kotlin/KMP-App-Template](https://github.com/Kotlin/KMP-App-Template).
