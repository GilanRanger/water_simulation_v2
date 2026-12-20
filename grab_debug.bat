@echo off
set "SRC=%APPDATA%\Hytale\install\release\package\game\latest\Client"
set "DST=%~dp0debug_dump"
if not exist "%DST%" mkdir "%DST%"
if exist "%SRC%\ws2_hook.log" copy /y "%SRC%\ws2_hook.log" "%DST%\" >nul
if exist "%APPDATA%\Hytale\ws2_live_state.txt" copy /y "%APPDATA%\Hytale\ws2_live_state.txt" "%DST%\" >nul
if exist "%APPDATA%\Hytale\ws2_shore_sdf.bin" copy /y "%APPDATA%\Hytale\ws2_shore_sdf.bin" "%DST%\" >nul
if exist "%APPDATA%\Hytale\ws2_boat_debug.log" copy /y "%APPDATA%\Hytale\ws2_boat_debug.log" "%DST%\" >nul
if exist "%SRC%\ws2_shaders\last_patched_vs.glsl" copy /y "%SRC%\ws2_shaders\last_patched_vs.glsl" "%DST%\" >nul
if exist "%SRC%\ws2_shaders\last_patched_fs.glsl" copy /y "%SRC%\ws2_shaders\last_patched_fs.glsl" "%DST%\" >nul
if exist "%SRC%\ws2_shaders\vanilla_dump_fs.glsl" copy /y "%SRC%\ws2_shaders\vanilla_dump_fs.glsl" "%DST%\" >nul
for /f "delims=" %%F in ('dir /b /o-d "%APPDATA%\Hytale\UserData\Logs\*.log" 2^>nul') do (
    copy /y "%APPDATA%\Hytale\UserData\Logs\%%F" "%DST%\latest_hytale.log" >nul
    goto :done_logs
)
:done_logs
echo Copied debug logs & shaders to %DST%
dir /b "%DST%"
pause
