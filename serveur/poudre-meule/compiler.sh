#!/bin/bash
# Pas de code Java : le mod ne contient qu'une recette, on assemble juste le jar.
# Usage (Git Bash) : ./compiler.sh  ->  ../poudremeule-1.0.0.jar
set -e
cd "$(dirname "$0")"
JDK="${JDK:-C:/Program Files/Java/jdk-21/bin}"
"$JDK/jar" --create --file ../poudremeule-1.0.0.jar -C ressources .
