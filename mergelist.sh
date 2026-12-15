#!/bin/sh
# Lancia il programma senza scrivere tutto il comando java: ./mergelist.sh <comando> [argomenti]
# (es. ./mergelist.sh demo, ./mergelist.sh bench e3). Funziona da qualunque cartella: si sposta nella radice
# del repository, dove stanno config.properties e results/.
cd "$(dirname "$0")" || exit 1
JAR=mergelist/target/mergelist.jar
if [ ! -f "$JAR" ]; then
    echo "Non trovo $JAR: compila prima con  mvn -f mergelist/pom.xml package" >&2
    exit 1
fi
exec java -Xmx4g --enable-native-access=ALL-UNNAMED -jar "$JAR" "$@"
