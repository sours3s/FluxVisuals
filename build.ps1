$ErrorActionPreference = 'Stop'
$Root = $PSScriptRoot
$Artifacts = Join-Path $Root 'artifacts'
New-Item -ItemType Directory -Force -Path (Join-Path $Artifacts 'win-x64') | Out-Null

Write-Host '== .NET SDK =='
dotnet --version
Write-Host '== Java =='
java -version

Write-Host '== AuthServer win-x64 =='
dotnet publish "$Root/AuthServer/AuthServer.csproj" -c Release -r win-x64 --self-contained true -o "$Artifacts/win-x64/AuthServer"

Write-Host '== Bots win-x64 =='
dotnet publish "$Root/bots/FluxVisualsBots.csproj" -c Release -r win-x64 --self-contained true -o "$Artifacts/win-x64/Bots"

Write-Host '== Loader Windows WPF =='
dotnet publish "$Root/loader/FluxVisualsLoader.csproj" -c Release -r win-x64 --self-contained true -p:EnableLoaderObfuscation=false -o "$Artifacts/win-x64/Loader"

Write-Host '== Fabric mod =='
Push-Location "$Root/mod"
try { .\gradlew.bat clean build -x test --console=plain --no-daemon }
finally { Pop-Location }

Write-Host "Artifacts: $Artifacts"
