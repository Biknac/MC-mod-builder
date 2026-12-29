#!/usr/bin/env bash
set -euo pipefail

if [ -f "./gradlew" ]; then
    chmod +x ./gradlew
    ./gradlew build
elif command -v gradle >/dev/null 2>&1; then
    gradle build
else
    echo "Neither ./gradlew nor global gradle was found."
    echo "Open this folder in IntelliJ IDEA and run the Gradle 'build' task, or copy gradlew + gradle/ from the NeoForge 1.21.1 MDK."
    exit 1
fi

echo "Done! Check build/libs/ for the compiled .jar file."
