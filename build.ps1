param(
    [string]$ServerJar = ""
)

$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path

# Auto-detect JDK 25+ (JAVA_HOME -> PATH -> C:\Program Files\Java\jdk-*) via fast <jdk>/release check
function Test-Jdk25Plus([string]$binDir) {
    try {
        $javacExe = Join-Path $binDir "javac.exe"
        if (-not (Test-Path $javacExe)) { return $false }
        $releaseFile = Join-Path (Split-Path -Parent $binDir) "release"
        if (Test-Path $releaseFile) {
            $rel = Get-Content -Raw $releaseFile -ErrorAction SilentlyContinue
            if ($rel -match 'JAVA_VERSION="(\d+)') {
                return ([int]$Matches[1] -ge 25)
            }
        }
    } catch {}
    return $false
}

function Resolve-JdkBin {
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:JAVA_HOME) { $candidates.Add((Join-Path $env:JAVA_HOME "bin")) }
    $cmd = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($cmd) { $candidates.Add((Split-Path -Parent $cmd.Source)) }
    if (Test-Path "C:\Program Files\Java") {
        Get-ChildItem "C:\Program Files\Java" -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            ForEach-Object { $candidates.Add((Join-Path $_.FullName "bin")) }
    }
    foreach ($c in $candidates) {
        if (Test-Jdk25Plus $c) { return $c }
    }
    throw "Could not find a JDK 25+ javac.exe. Install JDK 25+ or set JAVA_HOME."
}

$JdkBin = Resolve-JdkBin
$Javac = Join-Path $JdkBin "javac.exe"
$JarTool = Join-Path $JdkBin "jar.exe"

# Auto-detect HytaleServer.jar (-ServerJar -> HYTALE_SERVER_JAR -> retail install -> shared-source dev)
if (-not $ServerJar -and $env:HYTALE_SERVER_JAR -and (Test-Path $env:HYTALE_SERVER_JAR)) {
    $ServerJar = $env:HYTALE_SERVER_JAR
}
if (-not $ServerJar -and $env:APPDATA) {
    foreach ($pl in @("release", "pre-release")) {
        $cand = Join-Path $env:APPDATA "Hytale\install\$pl\package\game\latest\Server\HytaleServer.jar"
        $found = $false
        try { $found = Test-Path $cand } catch { $found = $false }
        if ($found) { $ServerJar = $cand; break }
    }
}
if (-not $ServerJar) {
    $devCand = Join-Path $RootDir "..\..\hytale-shared-source\HytaleServer\dist\HytaleServer\HytaleServer.jar"
    if (Test-Path $devCand) { $ServerJar = (Resolve-Path $devCand).Path }
}
if (-not $ServerJar -or -not (Test-Path $ServerJar)) {
    throw "Could not locate HytaleServer.jar. Pass -ServerJar <path> or set HYTALE_SERVER_JAR."
}

$ClassesDir = Join-Path $RootDir "target\classes"
$OutJar = Join-Path $RootDir "target\WaterSimulationV2.jar"

if (Test-Path $ClassesDir) { Remove-Item -Recurse -Force $ClassesDir }
New-Item -ItemType Directory -Force -Path $ClassesDir | Out-Null

$Sources = Get-ChildItem -Path (Join-Path $RootDir "src\main\java") -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
if ($Sources.Count -eq 0) {
    throw "No Java sources found."
}

Write-Host "[WaterSimV2] Compiling $($Sources.Count) Java files using $Javac..."
& $Javac --release 25 -encoding UTF-8 -cp $ServerJar -d $ClassesDir @Sources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$ResourcesDir = Join-Path $RootDir "src\main\resources"
if (Test-Path $ResourcesDir) {
    Copy-Item -Path (Join-Path $ResourcesDir "*") -Destination $ClassesDir -Recurse -Force
}

Write-Host "[WaterSimV2] Packaging $OutJar..."
& $JarTool cf $OutJar -C $ClassesDir .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "[WaterSimV2] Build succeeded: $OutJar"
