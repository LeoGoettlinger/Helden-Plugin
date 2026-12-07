@echo off
echo === MinecraftHelden Build Setup ===

echo Lade Gradle Wrapper herunter...
powershell -Command "Invoke-WebRequest -Uri 'https://raw.githubusercontent.com/gradle/gradle/v8.8.0/gradle/wrapper/gradle-wrapper.jar' -OutFile 'gradle\wrapper\gradle-wrapper.jar'"

if not exist "gradle\wrapper\gradle-wrapper.jar" (
    echo FEHLER: Download fehlgeschlagen!
    pause
    exit /b 1
)

echo Gradle Wrapper erfolgreich heruntergeladen!
echo.
echo Starte Build...
call gradlew.bat shadowJar

if %ERRORLEVEL% equ 0 (
    echo.
    echo ========================================
    echo  BUILD ERFOLGREICH!
    echo  JAR liegt in: build\libs\MinecraftHelden.jar
    echo ========================================
) else (
    echo.
    echo BUILD FEHLGESCHLAGEN - Siehe Fehler oben.
)
pause
