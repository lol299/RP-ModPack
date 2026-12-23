#!/bin/bash
# Compile le mod sans Gradle, avec les fichiers Forge installes par CurseForge.
# Usage (Git Bash) : ./compiler.sh  ->  ../../mods-maison/pontdiscord-1.2.0.jar
set -e
cd "$(dirname "$0")"
L="${LIBS:-E:/Jeux/curseforge/Install/libraries}"
JDK="${JDK:-C:/Program Files/Java/jdk-21/bin}"
F=1.20.1-47.4.28
CP="$L/net/minecraftforge/forge/$F/forge-$F-client.jar;$L/net/minecraft/client/1.20.1-20230612.114412/client-1.20.1-20230612.114412-srg.jar"
CP="$CP;$L/net/minecraftforge/forge/$F/forge-$F-universal.jar"
CP="$CP;$L/net/minecraftforge/fmlcore/$F/fmlcore-$F.jar;$L/net/minecraftforge/javafmllanguage/$F/javafmllanguage-$F.jar"
for j in $(find "$L/net/minecraftforge/eventbus/6.0.5" "$L/net/minecraftforge/forgespi/7.0.1" "$L/com/google/code/gson/gson/2.10" \
  "$L/com/mojang/authlib" "$L/com/mojang/logging" "$L/com/mojang/brigadier" "$L/com/mojang/datafixerupper" "$L/org/slf4j/slf4j-api" "$L/it/unimi/dsi/fastutil" \
  "$L/io/netty/netty-buffer" "$L/io/netty/netty-common" "$L/com/google/guava/guava" "$L/net/minecraftforge/fmlloader/$F" -name '*.jar'); do CP="$CP;$j"; done
B=$(mktemp -d)
"$JDK/javac" --release 17 -encoding UTF-8 -proc:none -nowarn -cp "$CP" -d "$B" $(find src -name '*.java')
"$JDK/jar" --create --file ../../mods-maison/pontdiscord-1.2.0.jar -C "$B" . -C ressources .
rm -r "$B"
