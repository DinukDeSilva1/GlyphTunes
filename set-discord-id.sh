#!/bin/sh
# Usage: sh set-discord-id.sh YOUR_APPLICATION_ID
case "$1" in ''|*[!0-9]*) echo "Give your numeric Discord Application ID"; exit 1;; esac
for f in shared/src/commonMain/kotlin/com/metrolist/shared/discord/DiscordDefaults.kt androidApp/build.gradle.kts; do
  sed "s/1447278780795064401/$1/" "$f" > "$f.tmp" && mv "$f.tmp" "$f"
done
echo "Done. Rebuild the app."
