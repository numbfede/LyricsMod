#!/usr/bin/env bash
# Carica su CurseForge i jar di una cartella, uno per versione di Minecraft.
# Uso: curseforge-upload.sh <cartella jar> <versione mod> <file changelog markdown>
# Richiede CURSEFORGE_TOKEN (token API dell'autore) e CURSEFORGE_PROJECT_ID.
set -euo pipefail

dir="$1"
version="$2"
changelog_file="$3"
api="https://minecraft.curseforge.com/api"
: "${CURSEFORGE_TOKEN:?Add the CURSEFORGE_TOKEN secret to the repository}"
: "${CURSEFORGE_PROJECT_ID:?Missing CURSEFORGE_PROJECT_ID}"

auth=(-H "X-Api-Token: ${CURSEFORGE_TOKEN}")
types=$(curl -fsS "${auth[@]}" "$api/game/version-types")
versions=$(curl -fsS "${auth[@]}" "$api/game/versions")

# Id di una versione per nome, tra i tipi il cui slug inizia con il prefisso dato.
version_id() {
  local name="$1" prefix="$2"
  jq -r --arg name "$name" --arg prefix "$prefix" --argjson types "$types" '
    ($types | map(select(.slug | startswith($prefix)) | .id)) as $ids
    | map(select(.name == $name and (.gameVersionTypeID as $t | $ids | index($t)))) | .[0].id // empty' <<<"$versions"
}

fabric=$(version_id "Fabric" "modloader")
client=$(version_id "Client" "environment")
java=$(version_id "Java 25" "java")
if [ -z "$fabric" ]; then echo "Fabric loader not found on CurseForge"; exit 1; fi

if [ -f "$changelog_file" ]; then changelog=$(cat "$changelog_file"); else changelog="Numbfede's Lyrics $version"; fi

# Dalla versione più vecchia alla più nuova, così l'ultima caricata è quella per l'ultimo Minecraft.
for mc in 26.1 26.1.1 26.1.2 26.2 26.3; do
  jar="$dir/numbfedes-lyrics-${version}+mc${mc}.jar"
  if [ ! -f "$jar" ]; then echo "Missing $jar"; exit 1; fi
  game=$(version_id "$mc" "minecraft")
  if [ -z "$game" ]; then
    echo "Minecraft $mc not found on CurseForge. Similar names:"
    jq -r --arg mc "${mc%%.*}" 'map(select(.name | startswith($mc))) | .[].name' <<<"$versions" | sort -u | head -20
    exit 1
  fi
  ids=$(jq -cn --arg a "$game" --arg b "$fabric" --arg c "$client" --arg d "$java" '[$a,$b,$c,$d] | map(select(. != "") | tonumber)')
  metadata=$(jq -cn \
    --arg changelog "$changelog" \
    --arg name "Numbfede's Lyrics ${version} for Minecraft ${mc}" \
    --argjson ids "$ids" \
    '{changelog: $changelog, changelogType: "markdown", displayName: $name, gameVersions: $ids,
      releaseType: "release", relations: {projects: [{slug: "fabric-api", type: "requiredDependency"}]}}')
  if [ -n "${CURSEFORGE_PROBE:-}" ]; then
    minimal=$(jq -cn --argjson ids "$ids" '{changelog: "test", gameVersions: $ids, releaseType: "release"}')
    printf '%s' "$minimal" > meta.json
    for base in https://minecraft.curseforge.com https://authors.curseforge.com https://authors-old.curseforge.com https://legacy.curseforge.com; do
      url="$base/api/projects/${CURSEFORGE_PROJECT_ID}/upload-file"
      echo "== $base"
      echo -n "form text: "; curl -sS -L -o - -w ' [%{http_code} %{url_effective}]' "${auth[@]}" --form-string "metadata=${minimal}" "$url"; echo
      echo -n "form file part: "; curl -sS -L -o - -w ' [%{http_code}]' "${auth[@]}" -F "metadata=@meta.json;type=application/json" "$url"; echo
      echo -n "urlencoded: "; curl -sS -L -o - -w ' [%{http_code}]' "${auth[@]}" --data-urlencode "metadata=${minimal}" "$url"; echo
      echo -n "json body: "; curl -sS -L -o - -w ' [%{http_code}]' "${auth[@]}" -H "Content-Type: application/json" -d "{\"metadata\":${minimal}}" "$url"; echo
    done
    echo "== headers of a form request"
    curl -sS -v -o /dev/null "${auth[@]}" --form-string "metadata=${minimal}" "$api/projects/${CURSEFORGE_PROJECT_ID}/upload-file" 2>&1 | grep -E '^[<>] ' | grep -vi 'x-api-token\|cookie' | head -30
    exit 0
  fi
  echo "Uploading $(basename "$jar") with game versions $ids"
  echo "$metadata" | jq -c 'del(.changelog)'
  curl -sS --fail-with-body "${auth[@]}" -F "file=@${jar};type=application/java-archive" --form-string "metadata=${metadata}" "$api/projects/${CURSEFORGE_PROJECT_ID}/upload-file"
  echo
done
