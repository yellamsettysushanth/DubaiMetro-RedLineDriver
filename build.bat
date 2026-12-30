@echo off
rem Builds DubaiMetro-from-source.jar from src. Needs a JDK 17 or newer (javac + jar).
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out\assets
copy assets\skyline.png out\assets\ >nul
dir /s /b src\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
del sources.txt
echo Main-Class: metro.Main> out\manifest.txt
jar cfm DubaiMetro-from-source.jar out\manifest.txt -C out metro -C out assets
echo Built DubaiMetro-from-source.jar - run it with:  java -jar DubaiMetro-from-source.jar
