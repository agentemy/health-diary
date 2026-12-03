@echo off
cd /d "%~dp0"
if exist "dist\HealthDiary.jar" (
    java -jar "dist\HealthDiary.jar"
) else (
    call mvnw.cmd spring-boot:run
)
if errorlevel 1 pause
