#!/bin/bash
# Verifica il rilevamento della canzone su macOS senza avviare Minecraft.
cd "$(dirname "$0")"
mkdir -p logs
echo "Metti in riproduzione una canzone su Spotify o Apple Music..."
for _ in 1 2 3; do
  osascript -l JavaScript src/main/resources/assets/numbfedelyrics/media-mac.js 2>&1 | tee -a logs/media-test.txt
  sleep 1
done
