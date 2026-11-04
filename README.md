# LyricsMod

Mod Fabric solo client per Minecraft 26.1, 26.1.1, 26.1.2, 26.2 e 26.3 (Java 25).
Mostra nel mondo, parola per parola, il testo della canzone in riproduzione.
I testi arrivano da [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) e [LRCLIB](https://lrclib.net).
La mod le interroga entrambe e preferisce i tempi per parola. Se il brano ha solo i tempi per riga, quelli delle parole sono stimati.

## Sistemi supportati

- **Windows:** qualsiasi player che usa i controlli multimediali di sistema (Spotify, browser e altri).
- **macOS:** Spotify e Apple Music. Al primo avvio macOS chiede il permesso di controllare il player: va concesso.

Il jar è lo stesso per entrambi. `test-media.bat` e `test-media.sh` verificano il rilevamento senza avviare Minecraft.

## Compilare

Su Mac o Linux: `./build.sh` (serve un JDK 25, su Mac `brew install --cask temurin@25`).

Su Windows: doppio clic su `build.bat`. I jar finiscono in `dist/`, i log in `logs/`.
Lo script scarica Gradle (e un JDK 25 se non ne trova uno) in `%LOCALAPPDATA%\LyricsModBuild`.

## Installare

Copia in `mods/` il jar della tua versione e la Fabric API corrispondente.

## Menu e comandi

Tasto `K` (modificabile nei controlli) oppure `/lyrics menu`: posizione, stile, colori, font, grandezza, tilt e tempo.
Con il menu aperto, se non c'è un testo in riproduzione, compare un'anteprima.

- `/lyrics`: stato
- `/lyrics on` / `off`
- `/lyrics reload`: ricerca di nuovo il testo
- `/lyrics offset <ms>`: valori positivi anticipano il testo

## Cinematiche AFK

Con "Cinematiche AFK" attivo (scheda Posizione) i testi restano visibili durante le inquadrature di mod come AFK Cinematics.
Non serve alcuna dipendenza: la mod riconosce la camera cinematica dal suo comportamento.

## Testi mancanti

Crea `config/lyricsmod/lyrics/Artista - Titolo.lrc` (o `Titolo.lrc`): il file ha la precedenza su LRCLIB.

## Test della logica

`tests/CoreTests.java` non dipende da Minecraft: compila il package `core` con il test ed eseguilo con `java`.

## Font inclusi

Anton, Bebas Neue, Bangers e Poppins (SIL Open Font License 1.1), Permanent Marker (Apache 2.0).
Le licenze sono in `src/main/resources/assets/lyricsmod/font/licenses`.
