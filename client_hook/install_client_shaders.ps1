param(
    [ValidateSet("auto", "release", "pre-release")]
    [string]$Patchline = "auto",
    [switch]$Uninstall
)

$ErrorActionPreference = "Stop"

$HookDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$RootDir = Split-Path -Parent $HookDir
$BuiltDll = Join-Path $HookDir "build\opengl32.dll"
$ShadersSrc = Join-Path $RootDir "client_shaders"

$InstallRoot = Join-Path $env:APPDATA "Hytale\install"
$Candidates = if ($Patchline -eq "auto") { @("release", "pre-release") } else { @($Patchline) }

$ClientDir = $null
foreach ($pl in $Candidates) {
    $candDir = Join-Path $InstallRoot "$pl\package\game\latest\Client"
    if (Test-Path (Join-Path $candDir "HytaleClient.exe")) {
        $ClientDir = $candDir
        Write-Host "[ModeD] Found HytaleClient ($pl): $ClientDir"
        break
    }
}

if (-not $ClientDir) {
    throw "Could not find HytaleClient.exe under $InstallRoot. Pass -Patchline release or pre-release."
}

$TargetDll = Join-Path $ClientDir "opengl32.dll"
$TargetShaders = Join-Path $ClientDir "ws2_shaders"

if ($Uninstall) {
    $TargetLog = Join-Path $ClientDir "ws2_hook.log"
    if (Test-Path $TargetDll) { Remove-Item -Force $TargetDll; Write-Host "[ModeD] Removed $TargetDll" }
    if (Test-Path $TargetShaders) { Remove-Item -Recurse -Force $TargetShaders; Write-Host "[ModeD] Removed $TargetShaders" }
    if (Test-Path $TargetLog) { Remove-Item -Force $TargetLog; Write-Host "[ModeD] Removed $TargetLog" }
    Write-Host "[ModeD] Uninstalled cleanly. HytaleClient is back to 100% vanilla."
    exit 0
}

if (-not (Test-Path $BuiltDll)) {
    & (Join-Path $HookDir "build_hook.ps1")
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

Copy-Item -Path $BuiltDll -Destination $TargetDll -Force
New-Item -ItemType Directory -Force -Path $TargetShaders | Out-Null
Copy-Item -Path (Join-Path $ShadersSrc "ws2_ocean_vs.glsl") -Destination $TargetShaders -Force
Copy-Item -Path (Join-Path $ShadersSrc "ws2_ocean_fs.glsl") -Destination $TargetShaders -Force

Write-Host ""
Write-Host "============================================================"
Write-Host "  Mode D Sea of Thieves Shader Hook INSTALLED!"
Write-Host "  DLL:     $TargetDll"
Write-Host "  Shaders: $TargetShaders"
Write-Host "  Log:     $(Join-Path $ClientDir 'ws2_hook.log')"
Write-Host "  (Run with -Uninstall anytime to revert to vanilla)"
Write-Host "============================================================"
