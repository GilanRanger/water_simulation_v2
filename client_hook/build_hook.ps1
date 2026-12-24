$ErrorActionPreference = "Stop"

$HookDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$OutDir = Join-Path $HookDir "build"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# 1. Generate opengl32.def, opengl32_table.h, opengl32_thunks.asm from System32\opengl32.dll
& (Join-Path $HookDir "gen_exports.ps1")
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# 2. Auto-detect Visual Studio x64 toolchain via vswhere.exe (fallback to common paths)
$Vcvars = $null
$Vswhere = "${env:ProgramFiles(x86)}\Microsoft Visual Studio\Installer\vswhere.exe"
if (Test-Path $Vswhere) {
    $vsRoot = & $Vswhere -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath 2>$null
    if ($vsRoot) {
        $cand = Join-Path $vsRoot "VC\Auxiliary\Build\vcvars64.bat"
        if (Test-Path $cand) { $Vcvars = $cand }
    }
}
if (-not $Vcvars) {
    foreach ($ed in @("Community", "Professional", "Enterprise", "BuildTools")) {
        $cand = "C:\Program Files\Microsoft Visual Studio\2022\$ed\VC\Auxiliary\Build\vcvars64.bat"
        if (Test-Path $cand) { $Vcvars = $cand; break }
    }
}
if (-not $Vcvars) {
    throw "Could not find Visual Studio x64 C++ Build Tools (vcvars64.bat)."
}

$Cmd = "`"$Vcvars`" && cd /d `"$HookDir`" && ml64 /nologo /c /Fo`"$OutDir\opengl32_thunks.obj`" opengl32_thunks.asm && cl /nologo /O2 /EHsc /std:c++17 /LD /Fo`"$OutDir\opengl32_proxy.obj`" opengl32_proxy.cpp `"$OutDir\opengl32_thunks.obj`" /link /DEF:opengl32.def /OUT:`"$OutDir\opengl32.dll`""

Write-Host "[BuildHook] Compiling x64 opengl32.dll proxy..."
cmd.exe /c $Cmd
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[BuildHook] Success -> $(Join-Path $OutDir 'opengl32.dll')"
