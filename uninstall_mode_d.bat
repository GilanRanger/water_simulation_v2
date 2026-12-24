@echo off
echo [WaterSimV2] Uninstalling OpenGL Shader Hook from Hytale Client...
powershell -ExecutionPolicy Bypass -File "%~dp0client_hook\install_client_shaders.ps1" -Uninstall %*
echo.

if exist "%APPDATA%\Hytale\UserData\Mods\WaterSimulationV2.jar" (
    del /f /q "%APPDATA%\Hytale\UserData\Mods\WaterSimulationV2.jar"
    echo [WaterSimV2] Removed Singleplayer mod: %APPDATA%\Hytale\UserData\Mods\WaterSimulationV2.jar
)

for %%F in (ws2_live_state.txt ws2_shore_sdf.bin ws2_boats.txt ws2_bodies.txt ws2_pilot_keys.txt ws2_boat_debug.log) do (
    if exist "%APPDATA%\Hytale\%%F" (
        del /f /q "%APPDATA%\Hytale\%%F"
        echo [WaterSimV2] Removed IPC file: %APPDATA%\Hytale\%%F
    )
)

echo.
echo [WaterSimV2] Uninstall complete. Hytale is back to 100%% vanilla.
pause
