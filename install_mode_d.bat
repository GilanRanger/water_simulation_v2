@echo off
echo [Mode D] Installing Sea of Thieves OpenGL Shader Hook into Hytale Client...
powershell -ExecutionPolicy Bypass -File "%~dp0client_hook\install_client_shaders.ps1" %*
echo.
echo [Mode D] Installing WaterSimulationV2.jar for Singleplayer as well...
powershell -ExecutionPolicy Bypass -File "%~dp0launch_server.ps1" -InstallSingleplayer
echo.
pause
