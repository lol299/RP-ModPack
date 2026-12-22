#!/bin/bash
# Compile le mod sans Gradle, avec les fichiers Forge installes par CurseForge.
# Le code utilise les noms Mojang ; le script les convertit en noms SRG a la fin.
# Usage (Git Bash) : ./compiler.sh  ->  epeeflottante-<version>.jar (a copier dans ../mods-maison et dans mods/ de l instance avant de publier)
set -e
cd "$(dirname "$0")"
L="${LIBS:-E:/Jeux/curseforge/Install/libraries}"
JDK="${JDK:-C:/Program Files/Java/jdk-21/bin}"
MODS="${MODS:-E:/Jeux/curseforge/Instances/RP/mods}"
V=1.5.0
F=1.20.1-47.4.28
M=1.20.1-20230612.114412
FART="$L/net/minecraftforge/ForgeAutoRenamingTool/0.1.22/ForgeAutoRenamingTool-0.1.22-all.jar"
C=.cache
if [ ! -f $C/tout-moj.jar ]; then
  echo "Preparation (une seule fois)..."
  mkdir -p $C
  "$JDK/java" -cp "$L/net/minecraftforge/srgutils/0.5.6/srgutils-0.5.6.jar" outils/Cartes.java \
    "$L/de/oceanlabs/mcp/mcp_config/$M/mcp_config-$M-mappings-merged.txt" "$L/net/minecraft/client/$M/client-$M-mappings.txt" $C/moj2srg.tsrg
  "$JDK/java" outils/Fusion.java $C/tout-srg.jar "$L/net/minecraftforge/forge/$F/forge-$F-client.jar" \
    "$L/net/minecraftforge/forge/$F/forge-$F-universal.jar" "$L/net/minecraft/client/$M/client-$M-srg.jar" "$MODS"/curios-forge-*.jar
  "$JDK/java" -jar "$FART" --reverse --map $C/moj2srg.tsrg --input $C/tout-srg.jar --output $C/tout-tmp.jar > $C/fart.log 2>&1
  mv $C/tout-tmp.jar $C/tout-moj.jar
fi
CP="$C/tout-moj.jar;$L/net/minecraftforge/fmlcore/$F/fmlcore-$F.jar;$L/net/minecraftforge/javafmllanguage/$F/javafmllanguage-$F.jar"
CP="$CP;$L/net/minecraftforge/fmlloader/$F/fmlloader-$F.jar;$L/org/joml/joml/1.10.5/joml-1.10.5.jar"
for j in $(find "$L/net/minecraftforge/eventbus/6.0.5" "$L/net/minecraftforge/forgespi/7.0.1" "$L/net/minecraftforge/mergetool" "$L/com/google/code/gson/gson/2.10" \
  "$L/com/google/guava" "$L/com/mojang/authlib" "$L/com/mojang/logging" "$L/com/mojang/brigadier" "$L/com/mojang/datafixerupper" "$L/org/slf4j/slf4j-api" \
  "$L/it/unimi/dsi/fastutil" "$L/io/netty" "$L/com/google/code/findbugs" "$L/org/lwjgl" "$L/com/electronwill" -name '*.jar' ! -name '*natives*'); do CP="$CP;$j"; done
B=$(mktemp -d "$PWD/$C/build.XXXX")
"$JDK/javac" --release 17 -encoding UTF-8 -proc:none -nowarn -Xmaxerrs 200 -cp "$CP" -d "$B" $(find src -name '*.java')
"$JDK/jar" --create --file $C/mod-moj.jar -C "$B" . -C ressources .
rm -r "$B"
"$JDK/java" -jar "$FART" --map $C/moj2srg.tsrg --lib $C/tout-moj.jar --input $C/mod-moj.jar --output epeeflottante-$V.jar > $C/fart-mod.log 2>&1
echo "OK : epeeflottante-$V.jar"
