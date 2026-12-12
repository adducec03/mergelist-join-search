@echo off
rem Lancia il programma senza scrivere tutto il comando java: mergelist.cmd comando [argomenti]
rem (es. mergelist.cmd demo). Funziona da qualunque cartella: si sposta nella radice del repository.
setlocal
cd /d "%~dp0"
if not exist "mergelist\target\mergelist.jar" (
    echo Non trovo mergelist\target\mergelist.jar: compila prima con  mvn -f mergelist\pom.xml package 1>&2
    exit /b 1
)
java -Xmx4g --enable-native-access=ALL-UNNAMED -jar "mergelist\target\mergelist.jar" %*
