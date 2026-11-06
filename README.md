# Numbfede's Lyrics

Mod Fabric solo client per Minecraft 26.1, 26.1.1, 26.1.2, 26.2 e 26.3 (Java 25).
Mostra nel mondo, parola per parola, il testo della canzone che stai ascoltando.
I testi arrivano da [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) e [LRCLIB](https://lrclib.net).
La mod le interroga entrambe e preferisce i tempi per parola. Se il brano ha solo i tempi per riga, quelli delle parole sono stimati.

Fino alla 1.6 si chiamava LyricsMod. Le impostazioni e i testi salvati a mano vengono importati da soli al primo avvio.
Il vecchio jar `lyricsmod-*.jar` va tolto dalla cartella `mods`: se restano tutti e due, Fabric lo segnala all'avvio.

## Cosa fa

- **Bouncy:** le parole saltano fuori a tempo, sparse sullo schermo, con 19 palette di colori e 7 font.
- **Preset:** Bouncy, Cinematico, Minimal, Karaoke, PvP e Pavimento, da cambiare con un clic.
- **Tieni il passo:** anche correndo o volando il testo non resta indietro; solo la rotazione è ammorbidita.
- **Evita muri e mob:** se una parola finirebbe dentro un blocco o un'entità viene avvicinata, restando uguale a schermo.
- **Parole da battaglia:** quando colpisci un mob o un giocatore il testo gli gira attorno alla testa.
- **Fisse nel mondo o sul pavimento:** le parole possono restare dove compaiono, in piedi o stese a terra.
- **In riproduzione:** un riquadro con copertina, titolo, artista e avanzamento, da trascinare e ridimensionare.
- **Demo:** un brano dimostrativo per provare gli stili senza un player.
- **Cinematiche AFK:** i testi restano visibili durante le inquadrature di mod come AFK Cinematics, senza dipendenze.

## Sistemi supportati

- **Windows:** qualsiasi player che usa i controlli multimediali di sistema (Spotify, browser e altri), copertina compresa.
- **macOS:** Spotify e Apple Music. Al primo avvio macOS chiede il permesso di controllare il player: va concesso.

Se il player non dà la copertina, la mod la cerca sul catalogo di iTunes.
Il jar è lo stesso per entrambi. `test-media.bat` e `test-media.sh` verificano il rilevamento senza avviare Minecraft.

## Compilare

Su Mac o Linux: `./build.sh` (serve un JDK 25, su Mac `brew install --cask temurin@25`).

Su Windows: doppio clic su `build.bat`. I jar finiscono in `dist/`, i log in `logs/`.
Lo script scarica Gradle (e un JDK 25 se non ne trova uno) in `%LOCALAPPDATA%\LyricsModBuild`.

## Installare

Copia in `mods/` il jar della tua versione e la Fabric API corrispondente.

## Menu e comandi

Tasto `K` (modificabile nei controlli) oppure `/lyrics menu`. Il pannello ha quattro schede: Aspetto, Posizione, Mondo e Widget.
Il pulsante ⇄ sposta il pannello dall'altro lato dello schermo. Con il menu aperto, se non c'è un testo in riproduzione, gira il brano dimostrativo.
Il riquadro "in riproduzione" si trascina con il mouse; la rotella sopra il riquadro lo ingrandisce o lo rimpicciolisce.

- `/lyrics`: stato
- `/lyrics on` / `off`
- `/lyrics demo`: brano dimostrativo
- `/lyrics reload`: ricerca di nuovo il testo
- `/lyrics offset <ms>`: valori positivi anticipano il testo

## Testi mancanti

Crea `config/numbfedelyrics/lyrics/Artista - Titolo.lrc` (o `Titolo.lrc`): il file ha la precedenza su LRCLIB.

## Test della logica

`tests/CoreTests.java` non dipende da Minecraft: compila il package `core` con il test ed eseguilo con `java`.

## Font inclusi

Anton, Bebas Neue, Bangers e Poppins (SIL Open Font License 1.1), Permanent Marker (Apache 2.0).
Le licenze sono in `src/main/resources/assets/numbfedelyrics/font/licenses`.
