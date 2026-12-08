@REM Maven wrapper for Windows (script only). Downloads the Maven version pinned in
@REM .mvn\wrapper\maven-wrapper.properties once into %USERPROFILE%\.m2\wrapper\dists and runs it.
@echo off
setlocal
set "BASEDIR=%~dp0"
for /f "usebackq tokens=1,* delims==" %%a in ("%BASEDIR%.mvn\wrapper\maven-wrapper.properties") do (
  if "%%a"=="distributionUrl" set "URL=%%b"
)
for %%f in ("%URL%") do set "ZIP=%%~nxf"
set "DIST=%ZIP:-bin.zip=%"
set "HOME_DIR=%USERPROFILE%\.m2\wrapper\dists\%DIST%"
if not exist "%HOME_DIR%\%DIST%\bin\mvn.cmd" (
  powershell -NoProfile -Command "$ErrorActionPreference='Stop'; New-Item -ItemType Directory -Force -Path '%HOME_DIR%' | Out-Null; Invoke-WebRequest -Uri '%URL%' -OutFile '%HOME_DIR%\%ZIP%'; Expand-Archive -Path '%HOME_DIR%\%ZIP%' -DestinationPath '%HOME_DIR%' -Force; Remove-Item '%HOME_DIR%\%ZIP%'"
  if errorlevel 1 exit /b 1
)
set "MAVEN_PROJECTBASEDIR=%BASEDIR:~0,-1%"
"%HOME_DIR%\%DIST%\bin\mvn.cmd" %*
