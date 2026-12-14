#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
ART="${ROOT}/artifacts"
mkdir -p "$ART/linux-x64" "$ART/win-x64"

export DOTNET_ROOT="${DOTNET_ROOT:-$HOME/.dotnet}"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/opt/jdk-21}"
export PATH="$DOTNET_ROOT:$JAVA_HOME/bin:$PATH"

printf '== .NET SDK ==\n'; dotnet --version
printf '== Java ==\n'; java -version

printf '\n== AuthServer linux-x64 ==\n'
dotnet publish "$ROOT/AuthServer/AuthServer.csproj" -c Release -r linux-x64 --self-contained true -o "$ART/linux-x64/AuthServer"

printf '\n== Bots linux-x64 ==\n'
dotnet publish "$ROOT/bots/FluxVisualsBots.csproj" -c Release -r linux-x64 --self-contained true -o "$ART/linux-x64/Bots"

printf '\n== Loader Linux ==\n'
dotnet publish "$ROOT/loader/FluxVisualsLoader.Linux/FluxVisualsLoader.Linux.csproj" -c Release -r linux-x64 --self-contained true -o "$ART/linux-x64/Loader"

printf '\n== LoaderObfuscator ==\n'
dotnet build "$ROOT/tools/LoaderObfuscator/LoaderObfuscator.csproj" -c Release

printf '\n== Fabric mod ==\n'
cd "$ROOT/mod"
./gradlew clean build -x test --console=plain --no-daemon

printf '\n== Windows loader (cross-target check) ==\n'
cd "$ROOT/loader"
dotnet build FluxVisualsLoader.csproj -c Release -p:EnableWindowsTargeting=true -p:EnableLoaderObfuscation=false --no-self-contained

printf '\nArtifacts: %s\n' "$ART"
