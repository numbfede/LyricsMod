#!/bin/bash
# Compila Numbfede's Lyrics per ogni versione 26.x stabile su macOS e Linux. I jar finiscono in dist/.
# Serve un JDK 25. Se manca un Gradle adatto, scarica il suo in .local-build/.
set -u
VERSIONS=(26.1 26.1.1 26.1.2 26.2 26.3 26.4 26.4.1)
GRADLE_VERSION=9.8.2

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"
TOOLS="$ROOT/.local-build"
mkdir -p "$TOOLS" logs dist
SUMMARY=logs/summary.txt
echo "Numbfede's Lyrics build $(date '+%Y-%m-%dT%H:%M:%S')" > "$SUMMARY"
say() { echo "$1" | tee -a "$SUMMARY"; }

is_jdk25() { [ -n "${1:-}" ] && [ -x "$1/bin/javac" ] && grep -q 'JAVA_VERSION="25' "$1/release" 2>/dev/null; }
JDK=""
if is_jdk25 "${JAVA_HOME:-}"; then
  JDK="$JAVA_HOME"
elif [ -x /usr/libexec/java_home ] && candidate="$(/usr/libexec/java_home -v 25 2>/dev/null)" && is_jdk25 "$candidate"; then
  JDK="$candidate"
fi
if [ -z "$JDK" ]; then
  say "ERRORE: JDK 25 non trovato. Su Mac: brew install --cask temurin@25"
  exit 1
fi
export JAVA_HOME="$JDK"
say "JDK: $JDK"

GRADLE="$TOOLS/gradle/gradle-$GRADLE_VERSION/bin/gradle"
if [ ! -x "$GRADLE" ]; then
  echo "Scarico Gradle $GRADLE_VERSION..."
  mkdir -p "$TOOLS/gradle"
  if ! curl -fsSL -o "$TOOLS/gradle.zip" "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" \
      || ! unzip -q -o "$TOOLS/gradle.zip" -d "$TOOLS/gradle"; then
    say "ERRORE: download di Gradle non riuscito"
    exit 1
  fi
  rm -f "$TOOLS/gradle.zip"
fi

# I jar con il vecchio nome non vanno tenuti insieme ai nuovi.
rm -f dist/lyricsmod-*.jar

FAILED=0
for mc in "${VERSIONS[@]}"; do
  echo "Compilo per Minecraft $mc (la prima volta puo' richiedere diversi minuti)..."
  if "$GRADLE" clean jar "-Pmc=$mc" --project-cache-dir "$TOOLS/project-cache" --no-daemon --console=plain --stacktrace > "logs/build-$mc.log" 2>&1; then
    jar="$(find "$TOOLS/LyricsModBuild/output/$mc/libs" -name 'numbfedes-lyrics-*.jar' ! -name '*sources*' | head -1)"
    cp "$jar" dist/
    say "OK    $mc -> dist/$(basename "$jar")"
  else
    FAILED=$((FAILED + 1))
    say "ERRORE $mc -> logs/build-$mc.log"
  fi
done

if [ "$FAILED" -eq 0 ]; then
  say "Fatto: tutti i jar sono in dist/"
else
  say "Versioni non riuscite: $FAILED. I log sono in logs/"
  exit 1
fi
