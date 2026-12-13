@echo off
setlocal EnableExtensions DisableDelayedExpansion
pushd "%~dp0" || (echo ERROR: Cannot open script directory.& pause& exit /b 1)

set "TARGET=https://github.com/phtatomr262/GeneCinematic.git"
set "GIT_NAME=phtatomr262"
set "GIT_EMAIL=q2415287295@gmail.com"

echo ======================================================
echo    GeneCinematic GitHub Upload (1.0.0)
echo ======================================================
echo Project folder: %CD%
echo Remote: %TARGET%
echo.

where git >nul 2>&1
if errorlevel 1 (
    echo ERROR: Git is not installed or is not in PATH.
    echo Download Git: https://git-scm.com/downloads
    goto :failed
)

if not exist "GeneCinematicBridge\build.gradle.kts" (
    echo ERROR: GeneCinematicBridge\build.gradle.kts not found.
    echo Put this script in the repository root, next to the .github folder.
    goto :failed
)

if not exist ".git" (
    git rev-parse --is-inside-work-tree >nul 2>&1
    if not errorlevel 1 (
        echo ERROR: This folder is inside another Git repository.
        goto :failed
    )
    echo Initializing repository...
    git init -b main
    if errorlevel 1 goto :failed
)

echo [1/5] Configuring Git identity for this project...
git config --local user.name "%GIT_NAME%"
if errorlevel 1 goto :failed
git config --local user.email "%GIT_EMAIL%"
if errorlevel 1 goto :failed

echo [2/5] Checking repository address...
set "CURRENT_ORIGIN="
for /f "delims=" %%U in ('git remote get-url origin 2^>nul') do set "CURRENT_ORIGIN=%%U"
if defined CURRENT_ORIGIN (
    if /I not "%CURRENT_ORIGIN%"=="%TARGET%" (
        echo ERROR: origin already points to another repository:
        echo %CURRENT_ORIGIN%
        echo Script will NOT change it automatically.
        goto :failed
    )
) else (
    git remote add origin "%TARGET%"
    if errorlevel 1 goto :failed
)

echo [3/5] Syncing with GitHub history...
git fetch origin
if errorlevel 1 (
    echo ERROR: Cannot reach GitHub. Check network / login, then run again.
    goto :failed
)
git rev-parse --verify --quiet refs/remotes/origin/main >nul
if not errorlevel 1 (
    git reset --soft refs/remotes/origin/main
    if errorlevel 1 goto :failed
    git reset -q
)

echo [4/5] Adding and committing files...
git add -A
if errorlevel 1 goto :failed
git add -f GeneCinematicBridge/gradle/wrapper/gradle-wrapper.jar GeneCinematic-Mod/gradle/wrapper/gradle-wrapper.jar
if errorlevel 1 (
    echo ERROR: Gradle wrapper JAR is missing.
    goto :failed
)
git update-index --chmod=+x GeneCinematicBridge/gradlew
git update-index --chmod=+x GeneCinematic-Mod/gradlew

git --no-pager diff --cached --stat
git diff --cached --quiet
if errorlevel 1 (
    git -c user.name="%GIT_NAME%" -c user.email="%GIT_EMAIL%" commit -q -m "Update GeneCinematic 1.0.0"
    if errorlevel 1 goto :failed
) else (
    echo No new local changes to commit. Checking upload next.
)

echo.
echo [5/5] Pushing files to GitHub...
git -c http.version=HTTP/1.1 push -u origin HEAD:refs/heads/main
if errorlevel 1 (
    echo.
    echo ERROR: Push failed. If GitHub asks for authorization, complete the login and run again.
    goto :failed
)

echo.
echo Checking whether GitHub main matches the local commit...
set "LOCAL_SHA="
set "REMOTE_SHA="
for /f "delims=" %%H in ('git rev-parse HEAD 2^>nul') do set "LOCAL_SHA=%%H"
for /f "tokens=1" %%H in ('git -c http.version=HTTP/1.1 ls-remote origin refs/heads/main 2^>nul') do set "REMOTE_SHA=%%H"
if not defined REMOTE_SHA (
    echo ERROR: Could not verify GitHub main branch.
    goto :failed
)
if /I not "%LOCAL_SHA%"=="%REMOTE_SHA%" (
    echo ERROR: GitHub main does not match the local commit.
    goto :failed
)
echo.
echo ======================================================
echo SUCCESS: GeneCinematic 1.0.0 is on GitHub main.
echo https://github.com/phtatomr262/GeneCinematic/actions  ^(check Build GeneCinematic^)
echo ======================================================
popd
pause
exit /b 0

:failed
echo.
echo UPLOAD NOT COMPLETED. Please send a screenshot of the error above.
popd
pause
exit /b 1
