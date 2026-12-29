@echo off
chcp 65001 >nul
echo ============================================
echo   Universal Slabs 1.21.1 (NeoForge) Builder
echo ============================================
echo.

where java >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Java 21 не знайдено у PATH. Встановіть JDK 21 (наприклад, Eclipse Temurin 21) або відкрийте проєкт в IntelliJ IDEA.
    pause
    exit /b 1
)

java -version
echo.

if exist "gradlew.bat" (
    echo Знайдено gradlew.bat — запускаю збірку...
    call gradlew.bat build
    goto :after_build
)

where gradle >nul 2>&1
if %ERRORLEVEL% equ 0 (
    echo Знайдено глобальний gradle — запускаю збірку...
    call gradle build
    goto :after_build
)

echo [INFO] У папці немає gradlew.bat і gradle не встановлено у PATH.
echo.
echo Виберіть один із двох швидких способів отримати готовий .jar:
echo   1. Відкрийте цю папку в IntelliJ IDEA -> Gradle -> Tasks -> build -> build.
echo   2. Або скопіюйте gradlew, gradlew.bat і папку gradle/ з офіційного NeoForge 1.21.1 MDK сюди,
echo      після чого знову запустіть build.bat.
echo.
pause
exit /b 1

:after_build
if %ERRORLEVEL% neq 0 (
    echo.
    echo [ERROR] Збірка завершилась із помилкою. Перевірте повідомлення вище.
    pause
    exit /b %ERRORLEVEL%
)
echo.
echo [OK] Готово! Файл мода лежить у папці: build\libs\
dir /b build\libs\*.jar 2>nul
echo Скопіюйте universalslabs-1.0.0.jar (не sources) у папку mods вашого профілю Minecraft 1.21.1 (NeoForge).
pause
