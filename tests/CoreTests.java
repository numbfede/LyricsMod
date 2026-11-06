import dev.numbfede.lyricsmod.core.AmllIndex;
import dev.numbfede.lyricsmod.core.BattleLayout;
import dev.numbfede.lyricsmod.core.DemoSong;
import dev.numbfede.lyricsmod.core.ImageScaler;
import dev.numbfede.lyricsmod.core.SmartDepth;
import dev.numbfede.lyricsmod.core.WidgetPlacement;
import dev.numbfede.lyricsmod.core.CinematicDepth;
import dev.numbfede.lyricsmod.core.CinematicDetector;
import dev.numbfede.lyricsmod.core.DisplayOptions;
import dev.numbfede.lyricsmod.core.LrcParser;
import dev.numbfede.lyricsmod.core.LyricLine;
import dev.numbfede.lyricsmod.core.LyricsChooser;
import dev.numbfede.lyricsmod.core.LyricsTimeline;
import dev.numbfede.lyricsmod.core.LyricsfileParser;
import dev.numbfede.lyricsmod.core.PlaybackClock;
import dev.numbfede.lyricsmod.core.ScatterLayout;
import dev.numbfede.lyricsmod.core.TrackQuery;
import dev.numbfede.lyricsmod.core.TtmlParser;
import dev.numbfede.lyricsmod.core.WordAnimator;
import dev.numbfede.lyricsmod.core.WordGroups;

import java.util.List;

/** Test senza dipendenze della logica che non tocca Minecraft. */
public final class CoreTests {
    private static int checks;

    public static void main(String[] args) {
        lrc();
        enhancedLrc();
        lyricsfile();
        timeline();
        clock();
        query();
        animation();
        ttml();
        amllIndex();
        chooser();
        scatter();
        groups();
        palettes();
        cinematic();
        cinematicDepth();
        battle();
        demo();
        smartDepth();
        images();
        widget();
        System.out.println("OK: " + checks + " controlli");
    }

    private static void lrc() {
        List<LyricLine> lines = LrcParser.parse("""
                [ar:Someone]
                [offset:+100]
                [00:01.50]uno due tre
                [00:04.5]quattro cinque
                [00:06.123]
                [00:08.00][00:20.00]ritornello qui
                [00:10.00]dopo
                testo senza tempo
                """, 30_000);
        eq(5, lines.size(), "righe LRC, compresi i timestamp multipli e senza righe vuote");
        eq(1600L, lines.get(0).startMs(), "offset e centesimi");
        eq(4600L, lines.get(1).startMs(), "decimi di secondo");
        eq(6223L, lines.get(1).endMs(), "fine da riga vuota con millesimi");
        eq(3, lines.get(0).words().size(), "parole stimate");
        check(lines.get(0).words().get(0).startMs() == 1600, "prima parola sull'inizio riga");
        long previous = -1;
        for (LyricLine.LyricWord word : lines.get(0).words()) {
            check(word.startMs() >= previous && word.endMs() >= word.startMs(), "tempi crescenti");
            check(word.endMs() <= lines.get(0).endMs(), "parole dentro la riga");
            previous = word.startMs();
        }
        eq("ritornello", lines.get(4).words().get(0).text(), "timestamp multipli ordinati");
        eq(0, LrcParser.parse("", 0).size(), "LRC vuoto");
        eq(0, LrcParser.parse(null, 0).size(), "LRC nullo");
    }

    private static void enhancedLrc() {
        List<LyricLine> lines = LrcParser.parse("[00:10.00]<00:10.00>alfa <00:10.50>beta <00:11.25>gamma", 0);
        eq(3, lines.get(0).words().size(), "parole enhanced");
        eq("beta", lines.get(0).words().get(1).text(), "testo enhanced");
        eq(10_500L, lines.get(0).words().get(1).startMs(), "tempo enhanced");
        eq(11_250L, lines.get(0).words().get(1).endMs(), "fine enhanced");
    }

    private static void lyricsfile() {
        String yaml = """
                version: '1.0'

                metadata:
                  title: 'Titolo'
                  artist: 'Artista'
                  duration_ms: 200000

                lines:
                  - text: 'L''alba chiara'
                    start_ms: 1000
                    end_ms: 3000
                    words:
                      - text: 'L''alba '
                        start_ms: 1000
                        end_ms: 1800
                      - text: 'chiara'
                        start_ms: 1800
                        end_ms: 3000
                  - text: "senza parole"
                    start_ms: 4000
                    end_ms: 5000

                plain: |
                  L'alba chiara
                  senza parole
                """;
        List<LyricLine> lines = LyricsfileParser.parse(yaml);
        eq(2, lines.size(), "righe lyricsfile");
        eq("L'alba", lines.get(0).words().get(0).text(), "apostrofo YAML");
        eq(1800L, lines.get(0).words().get(1).startMs(), "tempo parola lyricsfile");
        eq(3000L, lines.get(0).endMs(), "fine riga non sovrascritta dalle parole");
        eq(2, lines.get(1).words().size(), "stima se mancano le parole");
        eq(0, LyricsfileParser.parse("version: '1.0'\nplain: x").size(), "senza lines");
        eq(0, LyricsfileParser.parse("lines:\n  - text: 'x'\n    start_ms: abc").size(), "documento invalido");
    }

    private static void timeline() {
        LyricsTimeline timeline = new LyricsTimeline(LrcParser.parse(
                "[00:01.00]<00:01.00>uno <00:02.00>due\n[00:03.00]<00:03.00>tre\n[00:30.00]fine\n", 40_000));
        check(timeline.at(500) == null, "niente prima della prima riga");
        eq(1, timeline.at(1000).revealedWords(), "prima parola");
        eq(2, timeline.at(2100).revealedWords(), "seconda parola");
        check(timeline.at(1090).activeWordProgress() > 0.4f && timeline.at(1090).activeWordProgress() < 0.6f, "animazione parola");
        eq(1f, timeline.at(1900).activeWordProgress(), "animazione conclusa");
        eq("tre", timeline.at(3000).line().words().get(0).text(), "cambio riga");
        check(timeline.at(3000).previous() != null, "riga precedente vicina");
        check(timeline.at(20_000) == null, "pausa strumentale");
        check(timeline.at(30_000).previous() == null, "riga precedente lontana");
        check(timeline.at(90_000) == null, "fine brano");
    }

    private static void clock() {
        PlaybackClock clock = new PlaybackClock();
        clock.update(10_000, 200_000, 1_000_000, true, 1_000_500);
        eq(10_500L, clock.positionAt(1_000_500), "campione recente");
        eq(11_500L, clock.positionAt(1_001_500), "estrapolazione");
        clock.update(10_000, 200_000, 1_000_000, true, 1_002_000);
        eq(12_000L, clock.positionAt(1_002_000), "campione ripetuto non azzera");
        clock.update(12_500, 200_000, 1_003_000, false, 1_003_000);
        eq(12_500L, clock.positionAt(1_009_000), "pausa");
        clock.update(12_500, 200_000, 1_003_000, true, 1_010_000);
        eq(12_500L, clock.positionAt(1_010_000), "ripresa senza nuovo campione non salta");
        eq(13_500L, clock.positionAt(1_011_000), "riparte dopo la ripresa");

        PlaybackClock future = new PlaybackClock();
        future.update(5_000, 100_000, 9_000_000, true, 1_000_000);
        eq(5_000L, future.positionAt(1_000_000), "orario futuro ignorato");

        PlaybackClock jitter = new PlaybackClock();
        jitter.update(10_000, 200_000, 1_000_000, true, 1_000_000);
        jitter.update(11_060, 200_000, 1_001_000, true, 1_001_000);
        eq(12_000L, jitter.positionAt(1_002_000), "piccolo ritardo ignorato");
        jitter.update(40_000, 200_000, 1_002_000, true, 1_002_000);
        eq(40_000L, jitter.positionAt(1_002_000), "salto nel brano applicato");

        PlaybackClock noTimeline = new PlaybackClock();
        noTimeline.update(0, 0, 0, true, 2_000_000);
        noTimeline.update(0, 0, 0, true, 2_000_500);
        eq(1_000L, noTimeline.positionAt(2_001_000), "senza posizione conta dal rilevamento");
        noTimeline.update(0, 0, 0, false, 2_002_000);
        eq(2_000L, noTimeline.positionAt(2_009_000), "pausa senza posizione");
        noTimeline.update(0, 0, 0, true, 2_010_000);
        eq(3_000L, noTimeline.positionAt(2_011_000), "ripresa senza posizione");
    }

    private static void query() {
        eq("Song", TrackQuery.cleanTitle("Song (Official Video)"), "rumore tra parentesi");
        eq("Song (Live)", TrackQuery.cleanTitle("Song (Live) [4K]"), "conserva le altre parentesi");
        eq("Artist", TrackQuery.cleanArtist("Artist - Topic"), "canale Topic");
        List<TrackQuery.Candidate> candidates = TrackQuery.candidates("Artist - Song (Official Video)", "ArtistVEVO");
        eq(2, candidates.size(), "due candidati");
        eq("Song", candidates.get(1).track(), "titolo da Artista - Titolo");
        eq("Artist", candidates.get(1).artist(), "artista da Artista - Titolo");
        eq(0, TrackQuery.candidates("Song", "").size(), "senza artista non si cerca");

        List<TrackQuery.Candidate> feat = TrackQuery.candidates("Song (feat. Other)", "Main, Other");
        eq(new TrackQuery.Candidate("Song (feat. Other)", "Main, Other"), feat.get(0), "prima i metadati originali");
        eq(new TrackQuery.Candidate("Song", "Main"), feat.get(1), "poi senza featuring");
        eq("Song", TrackQuery.candidates("Song ft. Other", "Main").get(1).track(), "featuring senza parentesi");
        eq("Main", TrackQuery.firstArtist("Main & Other"), "primo artista con &");
        eq("Main", TrackQuery.firstArtist("Main x Other"), "primo artista con x");
        eq("Maxwell", TrackQuery.firstArtist("Maxwell"), "x dentro il nome non separa");
        eq("Song Main", TrackQuery.freeText("Song (Official Video)", "Main, Other"), "ricerca libera");
    }

    private static void animation() {
        WordAnimator.Look start = WordAnimator.look(DisplayOptions.Style.PUNCHY, DisplayOptions.Palette.NEON, 1, 5000, 0, true, 0);
        check(start.scale() > 2f, "entra grande");
        eq(0f, start.alpha(), "entra trasparente");
        check(start.yOffset() < -4f, "cade dall'alto");
        WordAnimator.Look bounce = WordAnimator.look(DisplayOptions.Style.PUNCHY, DisplayOptions.Palette.NEON, 1, 5000, 210, false, 0);
        check(bounce.scale() < 1f, "rimbalza sotto la dimensione finale");
        WordAnimator.Look settled = WordAnimator.look(DisplayOptions.Style.PUNCHY, DisplayOptions.Palette.NEON, 1, 5000, 2000, false, 0);
        check(Math.abs(settled.scale() - 1f) < 0.01f, "si assesta");
        eq(1f, settled.alpha(), "piena opacita");
        check(Math.abs(settled.rotationDeg()) <= 1.6f, "resta poca inclinazione");
        eq(start.rgb(), settled.rgb(), "colore stabile per parola");
        check(start.rgb() != WordAnimator.look(DisplayOptions.Style.PUNCHY, DisplayOptions.Palette.NEON, 2, 5000, 0, true, 0).rgb(), "parole colorate diversamente");
        WordAnimator.Look clean = WordAnimator.look(DisplayOptions.Style.CLEAN, DisplayOptions.Palette.NEON, 1, 5000, 1000, true, 0);
        eq(1f, clean.scale(), "sobrio senza zoom");
        eq(0xFFFFFF, clean.rgb(), "sobrio bianco");
        for (DisplayOptions.Palette palette : DisplayOptions.Palette.values()) {
            int rgb = palette.color(-3, 123456);
            check(rgb >= 0 && rgb <= 0xFFFFFF, "colore valido " + palette);
        }
    }

    private static void ttml() {
        String sample = """
                <tt xmlns="http://www.w3.org/ns/ttml"><head><metadata><text for="L1">non contare</text></metadata></head>
                <body dur="03:34.618"><div begin="00:06.011" end="00:27.990">
                <p begin="00:06.000" end="00:08.000" ttm:agent="v1"><span begin="00:06.000" end="00:06.500">Hel</span><span begin="00:06.500" end="00:07.000">lo</span> <span begin="1:00.5" end="1:01">rock &amp; roll</span><span ttm:role="x-translation" xml:lang="it">traduzione</span><span ttm:role="x-bg" begin="00:07.5" end="00:08"><span begin="00:07.5" end="00:08">coro</span></span></p>
                <p begin="10.5" end="12"><span begin="10.5" end="11">spazio </span><span begin="11" end="12">dentro</span></p>
                <p begin="20" end="22"><span begin="20" end="21">\u6211</span><span begin="21" end="22">\u4eec</span></p>
                <p begin="30" end="31"></p>
                </div></body></tt>""";
        TtmlParser.Parsed parsed = TtmlParser.parse(sample);
        eq(214_618L, parsed.durationMs(), "durata da body");
        eq(3, parsed.lines().size(), "riga vuota scartata");
        List<LyricLine.LyricWord> first = parsed.lines().get(0).words();
        eq(2, first.size(), "traduzione e seconde voci escluse");
        eq("Hello", first.get(0).text(), "sillabe unite");
        eq(6_000L, first.get(0).startMs(), "inizio dalla prima sillaba");
        eq(7_000L, first.get(0).endMs(), "fine dall'ultima sillaba");
        eq("rock & roll", first.get(1).text(), "entita decodificate");
        eq(60_500L, first.get(1).startMs(), "minuti senza zero iniziale");
        eq(2, parsed.lines().get(1).words().size(), "spazio dentro lo span separa");
        eq(10_500L, parsed.lines().get(1).startMs(), "soli secondi");
        eq(2, parsed.lines().get(2).words().size(), "CJK separato per carattere");
        eq(0, TtmlParser.parse("<tt></tt>").lines().size(), "senza body");
        eq(0, TtmlParser.parse(null).lines().size(), "nullo");
    }

    private static void amllIndex() {
        AmllIndex index = new AmllIndex(List.of(
                new AmllIndex.Entry(List.of("Canción Uno", "Song One"), List.of("Àrtist"), "old.ttml", "a"),
                new AmllIndex.Entry(List.of("Altro"), List.of("Other / Àrtist"), "other.ttml", ""),
                new AmllIndex.Entry(List.of("Canción Uno", "Song One"), List.of("Àrtist"), "new.ttml", "b")));
        eq("new.ttml", index.find("Song One", "Artist").file(), "revisione piu recente e accenti ignorati");
        eq("new.ttml", index.find("cancion uno (Official Video)", "ARTIST, Guest").file(), "alias e primo artista");
        eq("other.ttml", index.find("Altro", "Artist").file(), "artista in un elenco");
        check(index.find("Song One", "Sconosciuto") == null, "artista diverso");
        check(index.find("Song Two", "Artist") == null, "titolo diverso");
    }

    private static void chooser() {
        List<LyricLine> lines = LrcParser.parse("[00:10.00]uno due", 0);
        LyricsChooser.Option word = new LyricsChooser.Option("AMLL", lines, true, 200_000);
        LyricsChooser.Option line = new LyricsChooser.Option("LRCLIB", lines, false, 0);
        eq("AMLL", LyricsChooser.choose(List.of(line, word), 200_000).source(), "parola per parola vince");
        eq("LRCLIB", LyricsChooser.choose(List.of(line), 200_000).source(), "riserva");
        LyricsChooser.Option otherVersion = new LyricsChooser.Option("AMLL", lines, true, 260_000);
        eq("LRCLIB", LyricsChooser.choose(List.of(otherVersion, line), 200_000).source(), "versione diversa scartata");
        LyricsChooser.Option firstWord = new LyricsChooser.Option("A", lines, true, 0);
        LyricsChooser.Option secondWord = new LyricsChooser.Option("B", lines, true, 0);
        eq("A", LyricsChooser.choose(List.of(firstWord, secondWord), 200_000).source(), "a parita vince la prima");
        check(LyricsChooser.choose(List.of(), 200_000) == null, "nessun testo");
        LyricsChooser.Option tooLong = new LyricsChooser.Option("X", LrcParser.parse("[10:00.00]oltre", 0), false, 0);
        check(LyricsChooser.choose(List.of(tooLong), 200_000) == null, "testo oltre la fine del brano");
    }

    private static void scatter() {
        float areaW = 380;
        float areaH = 170;
        for (int run = 0; run < 3000; run++) {
            java.util.Random random = new java.util.Random(run);
            float[] widths = new float[1 + random.nextInt(run % 10 == 0 ? 30 : 10)];
            for (int i = 0; i < widths.length; i++) {
                widths[i] = run % 50 == 0 ? 900 : 5 + random.nextInt(70);
            }
            List<ScatterLayout.Placement> first = ScatterLayout.place(widths, areaW, areaH, 12, run);
            eq(first, ScatterLayout.place(widths, areaW, areaH, 12, run), "stessa riga, stesse posizioni");
            eq(widths.length, first.size(), "tutte le parole");

            float previousRight = Float.NEGATIVE_INFINITY;
            float previousY = Float.NEGATIVE_INFINITY;
            float maxRight = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < first.size(); i++) {
                ScatterLayout.Placement p = first.get(i);
                float half = widths[i] * p.size() / 2f;
                check(p.centerX() - half >= -areaW / 2f - 0.01f && p.centerX() + half <= areaW / 2f + 0.01f, "dentro in larghezza");
                check(Math.abs(p.centerY()) <= areaH / 2f + 30f, "dentro in altezza");
                if (p.centerX() - half >= previousRight - 0.01f) {
                    check(true, "ordine da sinistra a destra");
                } else {
                    // Nuova passata: riparte da sinistra piu in basso.
                    check(p.centerX() < previousRight, "ritorno a capo");
                }
                boolean coversCrosshair = Math.abs(p.centerX()) < half && Math.abs(p.centerY()) < 12 * p.size() / 2f;
                check(!coversCrosshair, "mirino libero");
                previousRight = p.centerX() + half;
                previousY = p.centerY();
                maxRight = Math.max(maxRight, previousRight);
            }
        }
        eq(0, ScatterLayout.place(new float[0], areaW, areaH, 12, 1).size(), "riga vuota");
        for (int run = 0; run < 2000; run++) {
            java.util.Random random = new java.util.Random(run);
            float[] widths = new float[1 + random.nextInt(7)];
            for (int i = 0; i < widths.length; i++) {
                widths[i] = 5 + random.nextInt(60);
            }
            List<ScatterLayout.Placement> full = ScatterLayout.place(widths, 460, 200, 12, run, 1_000_000f, 1_000_000f);
            double sin = Math.sin(Math.toRadians(8.5));
            double cos = Math.cos(Math.toRadians(8.5));
            for (int i = 0; i < full.size(); i++) {
                ScatterLayout.Placement p = full.get(i);
                double w = widths[i] * p.size();
                double h = 12 * p.size();
                check(Math.abs(p.centerY()) + (h * cos + w * sin) / 2 <= 100.5, "parola storta dentro in altezza");
                check(Math.abs(p.centerX()) + (w * cos + h * sin) / 2 <= 230.5, "parola storta dentro in larghezza");
            }
        }
        List<ScatterLayout.Placement> words = ScatterLayout.place(new float[]{30, 30, 30, 30, 30}, areaW, areaH, 12, 42);
        float spread = 0;
        for (ScatterLayout.Placement p : words) {
            spread = Math.max(spread, Math.abs(p.centerY()));
        }
        check(spread > 15, "parole davvero sparse in verticale");
    }

    private static void groups() {
        eq(new WordGroups.Group(0, 7), WordGroups.current(20, 1, 7), "primo gruppo");
        eq(new WordGroups.Group(0, 7), WordGroups.current(20, 7, 7), "fine primo gruppo");
        eq(new WordGroups.Group(7, 14), WordGroups.current(20, 8, 7), "nuovo gruppo alla parola successiva");
        eq(new WordGroups.Group(14, 20), WordGroups.current(20, 20, 7), "ultimo gruppo");
        eq(new WordGroups.Group(0, 4), WordGroups.current(8, 4, 7), "gruppi equilibrati");
        eq(new WordGroups.Group(4, 8), WordGroups.current(8, 5, 7), "secondo gruppo equilibrato");
        eq(new WordGroups.Group(0, 5), WordGroups.current(5, 5, 7), "riga corta intera");
        eq(new WordGroups.Group(0, 0), WordGroups.current(0, 0, 7), "riga vuota");
        for (int words = 1; words < 60; words++) {
            for (int max = 1; max < 13; max++) {
                for (int revealed = 1; revealed <= words; revealed++) {
                    WordGroups.Group group = WordGroups.current(words, revealed, max);
                    check(group.to() - group.from() <= max, "mai oltre il massimo");
                    check(revealed - 1 >= group.from() && revealed - 1 < group.to(), "contiene la parola attiva");
                }
            }
        }
        List<ScatterLayout.Placement> shifted = ScatterLayout.place(new float[]{40, 40, 40}, 300, 150, 12, 9, 60f, -30f);
        for (int i = 0; i < shifted.size(); i++) {
            ScatterLayout.Placement p = shifted.get(i);
            boolean coversCrosshair = Math.abs(p.centerX() - 60f) < 40 * p.size() / 2f && Math.abs(p.centerY() + 30f) < 12 * p.size() / 2f;
            check(!coversCrosshair, "mirino libero con area spostata");
        }
    }

    private static void palettes() {
        long now = 1_793_733_523_127L; // Orario reale: con valori così grandi il vecchio calcolo dava sempre lo stesso colore.
        DisplayOptions.Palette rainbow = DisplayOptions.Palette.RAINBOW;
        java.util.Set<Integer> byWord = new java.util.HashSet<>();
        for (int word = 0; word < 8; word++) {
            byWord.add(rainbow.color(word, now));
        }
        check(byWord.size() == 8, "arcobaleno: ogni parola ha un colore diverso");
        java.util.Set<Integer> byTime = new java.util.HashSet<>();
        for (int step = 0; step < 8; step++) {
            byTime.add(rainbow.color(0, now + step * 500L));
        }
        check(byTime.size() == 8, "arcobaleno: il colore scorre nel tempo");
        eq(rainbow.color(3, now), rainbow.color(3, now + 4000), "ciclo di 4 secondi");
        for (DisplayOptions.Palette palette : DisplayOptions.Palette.values()) {
            for (int word = -2; word < 30; word++) {
                for (long time : new long[]{0, 1, now, now + 1999, Long.MAX_VALUE}) {
                    int rgb = palette.color(word, time);
                    check(rgb >= 0 && rgb <= 0xFFFFFF, "colore valido " + palette);
                }
            }
        }
        for (DisplayOptions.Palette palette : List.of(DisplayOptions.Palette.AURORA, DisplayOptions.Palette.LAVA_FLOW, DisplayOptions.Palette.OCEAN_FLOW)) {
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (int step = 0; step < 20; step++) {
                seen.add(palette.color(0, now + step * 200L));
            }
            check(seen.size() > 5, "animazione " + palette);
        }
    }

    private static void cinematic() {
        CinematicDetector orbit = new CinematicDetector();
        long t = 0;
        check(!orbit.update(10, 5, 10, 5, 0, true, t), "prima persona normale");
        for (int i = 1; i <= 8; i++) {
            orbit.update(10 + i * 20, 15, 10, 5, 3.5, true, t += 100);
        }
        check(orbit.isActive(), "camera che orbita con giocatore fermo");
        for (int i = 0; i < 5; i++) {
            orbit.update(10, 5, 10, 5, 0, true, t += 100);
        }
        check(!orbit.isActive(), "uscita dalla cinematica");

        CinematicDetector turning = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 40; i++) {
            float player = i * 25f;
            check(!turning.update(player - 12f, 0, player, 0, 0, true, t += 16), "rotazione veloce del giocatore");
        }

        CinematicDetector thirdPerson = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 40; i++) {
            check(!thirdPerson.update(50, 10, 50, 10, 4, true, t += 50), "terza persona");
        }
        CinematicDetector front = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 40; i++) {
            check(!front.update(230, -10, 50, 10, 4, true, t += 50), "terza persona frontale");
        }
        CinematicDetector wrap = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 40; i++) {
            check(!wrap.update(359f, 0, 1f, 0, 0, true, t += 50), "angolo a cavallo di 360");
        }

        CinematicDetector otherEntity = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 10; i++) {
            otherEntity.update(0, 0, 0, 0, 0, false, t += 100);
        }
        check(otherEntity.isActive(), "camera su un'altra entita");

        CinematicDetector far = new CinematicDetector();
        t = 0;
        for (int i = 0; i < 10; i++) {
            far.update(0, 0, 0, 0, 12, true, t += 100);
        }
        check(far.isActive(), "camera lontana");

        CinematicDetector brief = new CinematicDetector();
        t = 0;
        brief.update(0, 0, 0, 0, 0, true, t);
        brief.update(90, 0, 0, 0, 0, true, t += 100);
        brief.update(0, 0, 0, 0, 0, true, t += 100);
        check(!brief.isActive(), "scatto breve ignorato");
    }

    private static void cinematicDepth() {
        eq(6f, CinematicDepth.target(6, 2), "primo piano: testo dietro al giocatore");
        eq(6f, CinematicDepth.target(6, 4.5f), "appena fuori dal corpo");
        eq(7f, CinematicDepth.target(6, 5.5f), "si sposta dietro invece di attraversarlo");
        eq(7.5f, CinematicDepth.target(6, 6f), "giocatore alla stessa distanza");
        eq(6f, CinematicDepth.target(6, 9f), "giocatore lontano: testo davanti");
        eq(6f, CinematicDepth.target(6, -2f), "giocatore dietro la camera");
        for (float depth = -10; depth < 30; depth += 0.05f) {
            float target = CinematicDepth.target(6, depth);
            check(Math.abs(target - depth) >= 1.49f, "il piano non attraversa il corpo");
            check(target >= 6f, "mai piu vicino della distanza scelta");
        }
    }

    private static void battle() {
        eq(0, BattleLayout.place(0, 1).size(), "nessuna parola");
        BattleLayout.Placement single = BattleLayout.place(1, 5).get(0);
        check(Math.abs(single.x()) < 0.15f && single.y() > 0.98f, "una parola sola sta sopra la testa");
        for (int count = 2; count <= 8; count++) {
            for (long seed = 0; seed < 200; seed++) {
                List<BattleLayout.Placement> arc = BattleLayout.place(count, seed);
                eq(count, arc.size(), "una posizione per parola");
                for (int i = 0; i < count; i++) {
                    BattleLayout.Placement p = arc.get(i);
                    check(p.y() > 0.1f, "l'arco resta sopra i fianchi");
                    check(p.radius() >= 1f && p.radius() <= 1.25f, "raggio nei limiti");
                    check(p.size() >= 0.9f && p.size() <= 1.35f, "grandezza nei limiti");
                    check(Math.abs(p.rotationDeg()) <= 10f, "rotazione contenuta");
                    if (i > 0) {
                        // Da sinistra a destra: si leggono in ordine.
                        check(p.x() > arc.get(i - 1).x(), "ordine da sinistra a destra");
                    }
                }
            }
        }
        eq(BattleLayout.place(5, 42), BattleLayout.place(5, 42), "stesso seme, stesso arco");
    }

    private static void demo() {
        List<LyricLine> lines = DemoSong.lines();
        eq(5, lines.size(), "righe del brano dimostrativo");
        long previousEnd = 0;
        for (LyricLine line : lines) {
            check(line.startMs() >= previousEnd, "le righe non si sovrappongono");
            check(!line.words().isEmpty(), "ogni riga ha parole");
            long wordEnd = line.startMs();
            for (LyricLine.LyricWord word : line.words()) {
                check(word.startMs() >= wordEnd && word.endMs() > word.startMs(), "parole in sequenza");
                wordEnd = word.endMs();
            }
            previousEnd = line.endMs();
        }
        check(DemoSong.DURATION_MS > previousEnd, "la demo finisce dopo l'ultima riga");
        LyricsTimeline timeline = new LyricsTimeline(lines);
        check(timeline.at(0) == null, "silenzio iniziale");
        LyricsTimeline.Frame frame = timeline.at(lines.get(0).startMs() + 10);
        check(frame != null && frame.revealedWords() == 1, "la prima parola compare subito");
        check(timeline.at(DemoSong.DURATION_MS + 10) == null, "dopo la fine non resta niente");
    }

    private static void smartDepth() {
        eq(1f, SmartDepth.factor(-1, 6), "vista libera");
        eq(1f, SmartDepth.factor(7, 6), "ostacolo oltre la parola");
        float factor = SmartDepth.factor(3, 6);
        check(Math.abs(factor * 6 - (3 - SmartDepth.MARGIN)) < 1e-4, "davanti al muro con un margine");
        check(Math.abs(SmartDepth.factor(0.1f, 6) * 6 - SmartDepth.MIN_DISTANCE) < 1e-4, "mai troppo vicino alla camera");
        eq(1f, SmartDepth.factor(2, 0), "distanza non valida");
        float value = 1f;
        for (int i = 0; i < 30; i++) {
            value = SmartDepth.approach(value, 0.5f, 1 / 60f);
        }
        check(value < 0.55f && value >= 0.5f, "si avvicina in fretta");
        float back = value;
        for (int i = 0; i < 6; i++) {
            back = SmartDepth.approach(back, 1f, 1 / 60f);
        }
        check(back > value && back < 0.75f, "torna indietro con calma");
        eq(0.8f, SmartDepth.approach(Float.NaN, 0.8f, 0.1f), "valore iniziale");
    }

    private static void images() {
        int[] gray = new int[300 * 200];
        java.util.Arrays.fill(gray, 0xFF808080);
        int[] thumb = ImageScaler.squareThumbnail(gray, 300, 200, 64);
        eq(64 * 64, thumb.length, "miniatura quadrata");
        for (int pixel : thumb) {
            eq(0xFF808080, pixel, "colore uniforme conservato");
        }
        // Metà sinistra nera, destra bianca: il ritaglio è centrato.
        int[] split = new int[400 * 100];
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 400; x++) {
                split[y * 400 + x] = x < 200 ? 0xFF000000 : 0xFFFFFFFF;
            }
        }
        int[] cropped = ImageScaler.squareThumbnail(split, 400, 100, 10);
        eq(0xFF000000, cropped[0], "a sinistra del centro e' nero");
        eq(0xFFFFFFFF, cropped[9], "a destra del centro e' bianco");
        int[] upscaled = ImageScaler.squareThumbnail(new int[]{0xFF112233}, 1, 1, 8);
        eq(0xFF112233, upscaled[63], "anche un'immagine minuscola riempie la miniatura");
        int[] cover = ImageScaler.demoCover(128);
        eq(128 * 128, cover.length, "copertina della demo");
        check((cover[0] >>> 24) == 0xFF, "copertina opaca");
        boolean caught = false;
        try {
            ImageScaler.squareThumbnail(new int[3], 2, 2, 4);
        } catch (IllegalArgumentException e) {
            caught = true;
        }
        check(caught, "immagine incompleta rifiutata");
    }

    private static void widget() {
        eq(0f, WidgetPlacement.position(0, 400, 100), "bordo sinistro");
        eq(300f, WidgetPlacement.position(1, 400, 100), "bordo destro senza uscire");
        eq(0f, WidgetPlacement.position(0.5f, 80, 100), "riquadro piu grande dello schermo");
        eq(300f, WidgetPlacement.position(5, 400, 100), "frazione oltre 1");
        for (float fraction = 0; fraction <= 1; fraction += 0.05f) {
            float position = WidgetPlacement.position(fraction, 480, 130);
            check(Math.abs(WidgetPlacement.fraction(position, 480, 130) - fraction) < 1e-4, "trascinamento reversibile");
        }
        eq(1f, WidgetPlacement.fraction(9999, 480, 130), "trascinato oltre il bordo");
        eq(0f, WidgetPlacement.fraction(-50, 480, 130), "trascinato prima del bordo");
        eq(1f, WidgetPlacement.clampScale(Float.NaN), "scala non valida");
        eq(WidgetPlacement.MAX_SCALE, WidgetPlacement.clampScale(99), "scala massima");
        eq(WidgetPlacement.MIN_SCALE, WidgetPlacement.clampScale(0), "scala minima");
    }

    private static void check(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void eq(Object expected, Object actual, String label) {
        checks++;
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": atteso " + expected + ", ottenuto " + actual);
        }
    }
}
