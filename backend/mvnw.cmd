@echo off
set "MVNW_VERSION=3.9.11"
set "MVNW_DIR=%~dp0.tools\maven"
set "MVNW_HOME=%MVNW_DIR%\apache-maven-%MVNW_VERSION%"
if not exist "%MVNW_HOME%\bin\mvn.cmd" (
  echo Maven is not installed locally. Install Maven or download it to %MVNW_HOME%
  echo Then run: mvnw.cmd package
  exit /b 1
)
cd /d "%~dp0"
"%MVNW_HOME%\bin\mvn.cmd" %*
