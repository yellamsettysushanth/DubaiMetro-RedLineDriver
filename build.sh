#!/bin/sh
# Builds DubaiMetro-from-source.jar from src/. Needs a JDK 17 or newer (javac + jar).
set -e
cd "$(dirname "$0")"
rm -rf out
mkdir -p out/assets
cp assets/skyline.png out/assets/
javac --release 17 -encoding UTF-8 -d out $(find src -name "*.java")
printf "Main-Class: metro.Main\n" > out/manifest.txt
jar cfm DubaiMetro-from-source.jar out/manifest.txt -C out metro -C out assets
echo "Built DubaiMetro-from-source.jar - run it with:  java -jar DubaiMetro-from-source.jar"
