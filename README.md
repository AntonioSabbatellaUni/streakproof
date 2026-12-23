# StreakProof

![StreakProof: habit streaks, proven by photo. Three screens: today's habits, a recognised photo with 12 days in a row, and the 16-week grid with photos.](docs/banner.png)

**Ticking a box is too easy.** Most habit apps believe whatever you tap, so the streak ends up measuring taps, not habits.

StreakProof asks for a photo instead. Make the bed, take the picture, the streak grows. If you forget, it keeps reminding you.

A simple app: no account, no server, no ads. The photo is checked on your phone and stays there.

**[Download the APK](https://github.com/AntonioSabbatellaUni/streakproof/releases/latest)** · Android 12 or later · Tested on Pixel

## Good to know

- The first start downloads a 485 MB model, once.
- The check is light: it refuses photos that clearly show something else. You can always mark a day by hand, and it shows as such.
- Uninstalling deletes your photos. Export a backup first.
- English and Italian.

<details>
<summary>Connect an agent (MCP)</summary>

Today > Connect an agent > Turn on, then run the command it shows on your computer. Phone and computer must share a network or a VPN such as Tailscale.

The agent can read habits, streaks and notes, and add or change habits. It cannot mark a day, delete habits or see photos. Wi-Fi traffic is not encrypted, so use a network you trust or a VPN.

</details>

<details>
<summary>How it works</summary>

Kotlin, Compose Multiplatform and Material 3 Expressive. The check is [EmbeddingGemma 2](https://huggingface.co/litert-community/embeddinggemma-2-740m-litert-lm) through MediaPipe DecisionMaker, asked which of about a dozen scenes the photo shows.

</details>

## Build

Builds run on GitHub Actions only when asked:

- push a version tag: `git tag v0.1.0 && git push origin v0.1.0` publishes a Release with the APK
- or Actions > Build APK > Run workflow

Locally (JDK 21 and Android SDK needed): `./gradlew :androidApp:assembleDebug`

## License

Apache-2.0. Project skeleton based on [Kotlin/KMP-App-Template](https://github.com/Kotlin/KMP-App-Template).
