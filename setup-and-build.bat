@echo off
setlocal

echo === MinecraftHelden Build ===
echo.
echo Voraussetzung: Java 25 muss installiert und im PATH verfuegbar sein.
echo Baue gegen Paper 26.3 (Standard). Fuer Paper 26.2: gradlew.bat clean build -PpaperVersion=26.2
echo.

call gradlew.bat --no-daemon clean build
if errorlevel 1 (
    echo.
    echo BUILD FEHLGESCHLAGEN - Siehe Fehler oben.
    pause
    exit /b 1
)

echo.
echo ========================================
echo  BUILD ERFOLGREICH!
echo  JAR liegt in: build\libs\MinecraftHelden.jar
echo ========================================
pause
