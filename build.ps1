param(
    [string]$ServerJar = ""
)

$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$JdkBin = "C:\Program Files\Java\jdk-27.0.1.0.3\bin"
$Javac = Join-Path $JdkBin "javac.exe"
$JarTool = Join-Path $JdkBin "jar.exe"
if (-not $ServerJar) {
    $ServerJar = Resolve-Path (Join-Path $RootDir "..\..\hytale-shared-source\HytaleServer\dist\HytaleServer\HytaleServer.jar")
}

$ClassesDir = Join-Path $RootDir "target\classes"
$OutJar = Join-Path $RootDir "target\WaterSimulationV2.jar"

if (Test-Path $ClassesDir) { Remove-Item -Recurse -Force $ClassesDir }
New-Item -ItemType Directory -Force -Path $ClassesDir | Out-Null

$Sources = Get-ChildItem -Path (Join-Path $RootDir "src\main\java") -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
if ($Sources.Count -eq 0) {
    throw "No Java sources found."
}

Write-Host "[WaterSimV2] Compiling $($Sources.Count) Java files with JDK 27..."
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
