$ErrorActionPreference = "Stop"

$HookDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$MsvcDir = "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Tools\MSVC\14.44.35207\bin\Hostx64\x64"
$Dumpbin = Join-Path $MsvcDir "dumpbin.exe"
$SysGL = "C:\Windows\System32\opengl32.dll"

$lines = & $Dumpbin /EXPORTS $SysGL
$exports = @()
foreach ($line in $lines) {
    if ($line -match '^\s+(\d+)\s+[0-9A-Fa-f]+\s+[0-9A-Fa-f]+\s+(\S+)') {
        $ord = [int]$Matches[1]
        $name = $Matches[2]
        $exports += [PSCustomObject]@{ Ordinal = $ord; Name = $name }
    }
}

Write-Host "[GenExports] Found $($exports.Count) exports in $SysGL"

# 1. opengl32.def
$defLines = @("LIBRARY opengl32", "EXPORTS")
foreach ($e in $exports) {
    if ($e.Name -eq "wglGetProcAddress") {
        $defLines += "    wglGetProcAddress=ws2_wglGetProcAddress @$($e.Ordinal)"
    } elseif ($e.Name -eq "glDrawElements") {
        $defLines += "    glDrawElements=ws2_glDrawElements @$($e.Ordinal)"
    } elseif ($e.Name -eq "glDrawArrays") {
        $defLines += "    glDrawArrays=ws2_glDrawArrays @$($e.Ordinal)"
    } else {
        $defLines += "    $($e.Name)=ws2_thunk_$($e.Name) @$($e.Ordinal)"
    }
}
$defLines | Set-Content -Path (Join-Path $HookDir "opengl32.def") -Encoding ASCII

# 2. opengl32_table.h
$hdrLines = @(
    "#pragma once",
    "#include <windows.h>",
    "extern `"C`" {",
    "    inline void* ws2_real_ptrs[$($exports.Count)] = {};",
    "}"
)
$hdrLines += "inline const char* const ws2_export_names[$($exports.Count)] = {"
foreach ($e in $exports) {
    $hdrLines += "    `"$($e.Name)`","
}
$hdrLines += "};"
$hdrLines += "inline constexpr int WS2_EXPORT_COUNT = $($exports.Count);"
$hdrLines | Set-Content -Path (Join-Path $HookDir "opengl32_table.h") -Encoding ASCII

# 3. opengl32_thunks.asm (MASM x64 tail-call jump thunks)
$asmLines = @(
    "EXTERN ws2_real_ptrs:QWORD",
    ".code"
)
for ($i = 0; $i -lt $exports.Count; $i++) {
    $name = $exports[$i].Name
    if ($name -eq "wglGetProcAddress" -or $name -eq "glDrawElements" -or $name -eq "glDrawArrays") { continue }
    $offset = $i * 8
    $asmLines += "ws2_thunk_$name PROC"
    $asmLines += "    jmp qword ptr [ws2_real_ptrs + $offset]"
    $asmLines += "ws2_thunk_$name ENDP"
}
$asmLines += "END"
$asmLines | Set-Content -Path (Join-Path $HookDir "opengl32_thunks.asm") -Encoding ASCII

Write-Host "[GenExports] Generated opengl32.def, opengl32_table.h, opengl32_thunks.asm"
