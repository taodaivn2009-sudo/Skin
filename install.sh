#!/usr/bin/env bash
set -euo pipefail

# Prepares the BTW CE 3.1.1 development environment (build_BTW/BTW_dev/BTW_dev.zip)
# shared by both :client and :server modules, matching BTW-Community/BTW-gradle-fabric-example.

check_command() {
    if ! command -v "$1" &> /dev/null; then
        echo "Error: required tool '$1' is not installed." >&2
        exit 1
    fi
}

check_command java
check_command unzip
check_command zip

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

MAPPINGS_VERSION="$(grep -E '^mappings_version=' gradle.properties | cut -d'=' -f2 | tr -d '\r\n')"
MAPPINGS_VERSION="${MAPPINGS_VERSION:-1.0.3}"
MINECRAFT_VERSION="$(grep -E '^minecraft_version=' gradle.properties | cut -d'=' -f2 | tr -d '\r\n')"
MINECRAFT_VERSION="${MINECRAFT_VERSION:-1.6.4}"

TINY_REMAPPER="libs/tiny-remapper-0.8.6+local-fat.jar"
if [ ! -f "$TINY_REMAPPER" ]; then
    echo "Downloading tiny-remapper..."
    mkdir -p libs
    curl -fsSL "https://raw.githubusercontent.com/BTW-Community/BTW-gradle-fabric-example/CE-3.0.0/libs/tiny-remapper-0.8.6%2Blocal-fat.jar" -o "$TINY_REMAPPER"
fi

rm -rf build_BTW/BTW_dev build_BTW/tmp/BTW_dev
mkdir -p build_BTW/BTW_dev build_BTW/tmp/BTW_dev custom_mappings

echo "[1/5] Downloading Minecraft ${MINECRAFT_VERSION} assets & BTW CE artifacts..."
./gradlew --no-daemon :client:downloadAssets copyBtwJar

echo "[2/5] Extracting BTW community mappings (${MAPPINGS_VERSION})..."
unzip -oq build_BTW/tmp/BTW_dev/BTW-CE-mappings.jar -d custom_mappings

LOOM_CACHE_DIR="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/fabric-loom"
MC_DIR="${LOOM_CACHE_DIR}/${MINECRAFT_VERSION}"
MC_MERGED="${MC_DIR}/minecraft-merged.jar"
MC_INTER="${MC_DIR}/minecraft-merged-intermediary.jar"
INTER_TINY="${MC_DIR}/intermediary-v2.tiny"

if [ ! -f "$MC_MERGED" ] || [ ! -f "$INTER_TINY" ]; then
    echo "Error: expected Fabric Loom Minecraft cache files missing under ${MC_DIR}" >&2
    exit 1
fi

echo "[3/5] Remapping Minecraft merged jar and BTW CE intermediary jar to named mappings..."
rm -f "$MC_INTER"
java -jar "$TINY_REMAPPER" \
    "$MC_MERGED" \
    "$MC_INTER" \
    "$INTER_TINY" \
    official intermediary > /dev/null

java -jar "$TINY_REMAPPER" \
    "build_BTW/tmp/BTW_dev/BTW-CE-Intermediary.jar" \
    "build_BTW/tmp/BTW_dev/BTW-CE-Named.jar" \
    "custom_mappings/mappings/mappings.tiny" \
    intermediary named \
    "$MC_INTER" > /dev/null

echo "[4/5] Merging mapped Minecraft ${MINECRAFT_VERSION} jar with BTW CE named classes..."
MAPPED_MC_JAR="$(find "${LOOM_CACHE_DIR}/minecraftMaven" -type f -name "minecraft-merged-${MINECRAFT_VERSION}-btw.community.mappings.*-v2.jar" | head -n 1 || true)"
if [ -z "$MAPPED_MC_JAR" ] || [ ! -f "$MAPPED_MC_JAR" ]; then
    echo "Error: could not locate mapped minecraft-merged jar in ${LOOM_CACHE_DIR}/minecraftMaven" >&2
    exit 1
fi

unzip -oq "$MAPPED_MC_JAR" -d build_BTW/BTW_dev
unzip -oq "build_BTW/tmp/BTW_dev/BTW-CE-Named.jar" -d build_BTW/BTW_dev

echo "[5/5] Packaging build_BTW/BTW_dev/BTW_dev.zip..."
(cd build_BTW/BTW_dev && zip -qr ../BTW_dev.zip .)
rm -rf build_BTW/BTW_dev
mkdir -p build_BTW/BTW_dev
mv build_BTW/BTW_dev.zip build_BTW/BTW_dev/BTW_dev.zip
mv build_BTW/tmp/BTW_dev/BTW-CE-Intermediary-javadoc.jar build_BTW/BTW_dev/BTW_dev-javadoc.jar
rm -rf build_BTW/tmp/BTW_dev

echo "BTW CE development workspace prepared successfully."
