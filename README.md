<p align="center">
  <img src="docs/readme/banner.webp" width="100%" alt="cl0udly, OpenCode on your phone and computer">
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/github/v/release/mistqkw/cl0udly-mobile?include_prereleases&display_name=release&style=flat-square&labelColor=141413&label=release&color=4a7dfb" alt="Latest release"></a>
  <a href="../../releases"><img src="https://img.shields.io/github/downloads/mistqkw/cl0udly-mobile/total?style=flat-square&labelColor=141413&label=downloads&color=3fb98b" alt="Downloads"></a>
  <a href="../../stargazers"><img src="https://img.shields.io/github/stars/mistqkw/cl0udly-mobile?style=flat-square&labelColor=141413&label=stars&color=e0a33a" alt="Stars"></a>
  <img src="https://img.shields.io/badge/Android-8%2B-F0EEE6?style=flat-square&labelColor=141413" alt="Android 8+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-F0EEE6?style=flat-square&labelColor=141413" alt="GPL-3.0 license"></a>
</p>

<p align="center">
  <a href="../../releases/latest"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/download-dark.svg"><img src="docs/readme/buttons/download-light.svg" height="40" alt="Download"></picture></a>
  <a href="https://github.com/mistqkw/cl0udly-desktop"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/computer-dark.svg"><img src="docs/readme/buttons/computer-light.svg" height="40" alt="Computer version"></picture></a>
  <a href="https://almost.ink/en/download/cl0udly"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/website-dark.svg"><img src="docs/readme/buttons/website-light.svg" height="40" alt="Website"></picture></a>
  <a href="../../issues/new"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/bug-dark.svg"><img src="docs/readme/buttons/bug-light.svg" height="40" alt="Report a bug"></picture></a>
  <a href="https://github.com/sponsors/mistqkw"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/support-dark.svg"><img src="docs/readme/buttons/support-light.svg" height="40" alt="Support"></picture></a>
  <a href="https://almost.ink/en"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/readme/buttons/almost-dark.svg"><img src="docs/readme/buttons/almost-light.svg" height="40" alt="almost"></picture></a>
</p>

cl0udly runs a full OpenCode server on your Android phone. It unpacks Ubuntu 24.04 in proot (no root), starts `opencode serve` on the phone and gives it an app built for a touch screen. The agent writes and runs code, builds sites you can open right away, answers with charts and pictures, and can act on the phone itself. You don't need a computer, but you can connect to OpenCode on one too.

<p align="center">
  <a href="https://almost.ink/video/cl0udly-film.mp4">
    <img src="docs/readme/film.webp" width="100%" alt="The telephone that writes programs: a 1957 newsreel about cl0udly. Betty asks for a rocket game, Scout, Builder and Checker make it. Click to watch with sound">
  </a>
</p>

<p align="center">
  <img src="docs/readme/home.webp" width="24%" alt="Home with the cloud">
  <img src="docs/readme/chat-orchestra.webp" width="24%" alt="A big task: who worked on it and when">
  <img src="docs/readme/orchestra.webp" width="24%" alt="The orchestra: a conductor and its players">
  <img src="docs/readme/chat-game.webp" width="24%" alt="A game made in the chat">
</p>
<p align="center">
  <img src="docs/readme/chat-plot.webp" width="24%" alt="A reply with a graph">
  <img src="docs/readme/phone.webp" width="24%" alt="What the agent may do on the phone">
  <img src="docs/readme/menu.webp" width="24%" alt="The menu with chats">
  <img src="docs/readme/chess.webp" width="24%" alt="Chess with the cloud while the agent works">
</p>

## Download

The project's site: [almost.ink/en/download/cl0udly](https://almost.ink/en/download/cl0udly). cl0udly is made by [almost](https://almost.ink/en), a small family of apps.

| Where | What you get | File |
|---|---|---|
| Android 8+, arm64 | The full app with its own OpenCode server on the phone | `cl0udly-mobile-<version>.apk` |
| Android, 32-bit (armv7) | Connects to OpenCode on a computer, no server on the phone | `cl0udly-mobile-<version>-armv7.apk.zip` |
| Windows, macOS, Linux | [cl0udly desktop](https://github.com/mistqkw/cl0udly-desktop/releases), the same app for the computer | `.msi`, `.dmg`, `.tar.gz` |

1. Download the APK from [Releases](../../releases/latest) and install it. Android asks to allow installs from this source.
2. On first launch the app downloads Ubuntu Base and OpenCode, so it needs internet and some free space.
3. Pick a model and start a chat. Later updates arrive inside the app.

## What it can do

**Chat like in Claude.** Replies type out smoothly, long ones split into cards at each heading (switch it in the chat's menu), and the agent's steps fold into one line you can open. When the agent asks something, a card pops up with numbered answers, your own answer by text or voice, and Skip.

**Charts and pictures.** Ask for a graph of your numbers or a drawing: line, bar and pie charts, math plots and SVG pictures are drawn right in the reply, with a small animation while they're being written.

**It uses the phone.** With the free Shizuku app the agent can run commands with the rights of ADB, read the screen and tap in other apps. Off by default; you allow every command that changes something, and the screen for one task at a time. If you don't want the questions, there is a switch for that. Your downloads, photos and documents can be opened to it too, with Android's own permission.

**Pictures.** Ask for a photo, a logo or a wallpaper: Pollinations draws them for free, or your own Google, OpenAI or OpenRouter key does.

**Artifacts.** Files the agent writes collect in one place. Pages and pictures run as soon as you open them; the code, full screen, the browser, Share and Downloads are in the menu. Sites the agent builds open in a live preview that reloads on every edit.

**An orchestra of agents.** cl0udly conducts and the players work side by side: one looks around, one builds, one checks. Give each a name, a role and a model, or let it pick them. The score in the chat shows who worked, when and for how long.

**Review what changed.** Every command, diff and thought is one tap away, command output shows while it runs, and after a task you keep or undo each edited file.

**Skills and commands.** Type `/` to pick a skill. Skills are ordinary `SKILL.md` folders, so the ones from Claude or ChatGPT import as they are, and the agent can write new ones.

**GitHub.** Sign in once with a device code. The agent can clone, commit, push and open pull requests as you, with your name and noreply email and no AI attribution.

**Phone tools.** Notifications, reminders, alarms, clipboard, camera, location, Downloads and Share, through an MCP server the app gives the agent. Each tool can be turned off.

**Any model.** OpenCode Zen and Go, the free models, GitHub Copilot, a key for any provider OpenCode supports, or your own server: Ollama, vLLM, LM Studio or anything that speaks the OpenAI or Anthropic API.

**Usage at a glance.** The 5-hour, weekly and monthly limits, and what fills the context window, from one ring in the top bar.

**Long tasks.** If Android stops the server in the middle of a task, the chat offers to continue, or the task continues by itself when the server is back. Progress can show on the lock screen with Allow and Deny right there.

**Your computer.** Scan a QR code to connect to OpenCode on your computer; chats and memory move between the phone and the computer on the same network.

**Memory.** The agent keeps what it learns about you in markdown files, sorted by topic, and you see and edit all of it.

**The cloud.** A small pixel cloud lives in the app: it acts out what the agent is doing, reacts to taps and petting, dresses up for holidays and has its own room with games. The new look is calm and paper-colored in light and dark; the old night sky with pixel clouds is still in Settings, along with other looks.

**Languages.** English, Russian, Brazilian Portuguese, Indonesian and Simplified Chinese. For any other, open Settings, Language and tap "Didn't find your language? Make it yourself": the agent translates the app in a chat, and the language appears in the list.

## How it works

- `runtime/` downloads and unpacks the rootfs and OpenCode and runs them through proot (from Termux, shipped as `libproot.so` in `jniLibs`). `ServerService` is a foreground service that keeps the server alive.
- `api/` is a REST and SSE client for OpenCode 1.x.
- `data/` holds chat state, the model catalog, usage, memory, skills, GitHub sign-in, the phone MCP server (`PhoneBridge`), translations, backup and updates.
- `ui/` is the Compose app. Looks live in `ui/theme/Looks.kt`, the chart and picture blocks in `ui/components/RichBlocks.kt`.
- `tools/connect-qr.sh` starts OpenCode on a computer and prints the QR code for the app.
- `tools/promo/` has the scripts for the promo videos and banners.

OpenCode is pinned to 1.19.6 (`RuntimeController.OC_VERSION`), the version the app is tested against.

`targetSdk` is 28 on purpose: from 29 on, Android doesn't allow running binaries from the app's data folder, and proot needs that (Termux does the same). That is also why the app ships as an APK and not through Google Play.

## Build

```
./gradlew :app:assembleDebug
```

JDK 21 is required. Release builds are made by GitHub Actions when a `v*` tag is pushed (`.github/workflows/release.yml`).

## Contributing

Bugs and ideas go to [Issues](../../issues). Translations live in `app/src/main/assets/i18n/` as plain tab-separated files, one per language, so fixing a line is a small pull request. New built-in languages are not added, because the app can make them itself.

This is a beta and there are bugs. It's mostly tested on a Pixel; reports from other phones help a lot.

## Support

cl0udly is free and stays free, with nothing locked for sponsors. If it helps you, you can support it on [GitHub Sponsors](https://github.com/sponsors/mistqkw). Test phones come first: every release is checked on one Pixel.

## License

cl0udly is free software under the GNU GPL, version 3 or later (see [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md)). You can use, change and share it; if you share your own version, its source has to be open under the same license. The names cl0udly and almost, the logo and the mascot are not part of that, so a fork needs its own name and icon. Versions up to v0.0.4 beta-3 came out under MIT.

cl0udly is an unofficial client and is not affiliated with the OpenCode developers. "OpenCode" is the name of their project (MIT). The app includes proot and libtalloc from Termux (GPL-2.0 / LGPL-3.0), whose sources are in the Termux project, and downloads Ubuntu Base 24.04 and OpenCode on first launch; those keep their own licenses. Provider icons come from [@lobehub/icons](https://github.com/lobehub/lobe-icons) (MIT); the logos belong to their owners. Fonts: [typ0](https://github.com/mistqkw/typ0), our own, Source Serif 4 and JetBrains Mono, all SIL OFL 1.1.

<p align="center"><sub>made by <a href="https://almost.ink/en">almost</a></sub></p>
