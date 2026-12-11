<p align="center"><img src="src/main/resources/assets/numbfedelyrics/icon.png" width="96" alt="Numbfede's Lyrics icon"></p>

# Numbfede's Lyrics

The lyrics of the song you are listening to, word by word, inside your Minecraft world.

Client-side Fabric mod for Minecraft **26.1, 26.1.1, 26.1.2, 26.2 and 26.3** (Java 25). Works on **Windows** and **macOS**.

**[⬇ Download the latest release](https://github.com/numbfede/LyricsMod/releases/latest)**

## Features

- **Bouncy words:** every word pops in on the beat, scattered across the screen, with 19 colour palettes and 7 fonts.
- **Presets:** Bouncy, Cinematic, Minimal, Karaoke, PvP and Floor, one click away.
- **Keeps up with you:** sprinting or flying, the lyrics never lag behind.
- **Avoids walls and mobs:** a word that would end up inside a block or a creature moves closer and looks the same on screen.
- **Battle words:** hit a mob or a player and the lyrics arc around their head.
- **Stay in the world or lie on the floor:** words can stay where they appear, standing or flat on the ground.
- **Now playing card:** cover art, title, artist and progress. Drag it anywhere and resize it with the mouse wheel.
- **Demo song:** try every style without a music player.
- **Cinematic cameras:** lyrics stay visible during camera mods such as AFK Cinematics.

Lyrics come from [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) and [LRCLIB](https://lrclib.net). The mod asks both and prefers word-timed lyrics.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.18.4 or newer for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for the same version in your `mods` folder.
3. From the [latest release](https://github.com/numbfede/LyricsMod/releases/latest), download the jar whose name ends with your version (for example `+mc26.3.jar`) and put it in `mods`.

Upgrading from LyricsMod 1.6 or older: remove the old `lyricsmod-*.jar`. Your settings and saved lyrics are imported automatically.

## Supported players

- **Windows:** any player that uses the system media controls (Spotify, browsers and more), cover art included.
- **macOS:** Spotify and Apple Music. The first time, macOS asks for permission to control the player: allow it.

If the player gives no cover art, the mod looks it up in the iTunes catalogue.

## Menu and commands

Press `K` (rebindable) or type `/lyrics menu`. The panel has four tabs: Look, Position, World and Widget. The ⇄ button moves it to the other side of the screen.

| Command | What it does |
| --- | --- |
| `/lyrics` | Status |
| `/lyrics on` / `off` | Turn the lyrics on or off |
| `/lyrics demo` | Play the demo song |
| `/lyrics reload` | Search the lyrics again |
| `/lyrics offset <ms>` | Positive values show the lyrics earlier |

## Missing lyrics

Create `config/numbfedelyrics/lyrics/Artist - Title.lrc` (or `Title.lrc`). A local file takes priority over the online sources.

## Building from source

- macOS or Linux: `./build.sh` (needs JDK 25).
- Windows: double-click `build.bat`. It downloads Gradle, and a JDK 25 if none is found.

Jars end up in `dist/`. GitHub Actions builds every push for all versions. When `mod_version` in `gradle.properties` changes on `main`, it publishes the release with the jars attached, using `.github/release-notes/v<version>.md` as notes.

`tests/CoreTests.java` checks the logic without Minecraft: compile the `core` package together with it and run it with `java`.

## License

[MIT](LICENSE). The bundled fonts, Anton, Bebas Neue, Bangers and Poppins (SIL Open Font License 1.1) and Permanent Marker (Apache 2.0), keep their own licences, in `src/main/resources/assets/numbfedelyrics/font/licenses`.
