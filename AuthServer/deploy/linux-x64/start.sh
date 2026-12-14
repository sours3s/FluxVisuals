#!/usr/bin/env bash
# FluxVisuals AuthServer (Linux)
# Простой запуск: ./start.sh
# Для продакшена лучше systemd (см. fluxvisuals-auth.service)
DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
cd "$DIR"

if [ -x "$DIR/publish/AuthServer" ]; then
  exec "$DIR/publish/AuthServer" "$@"
fi
if [ -x "$DIR/AuthServer" ]; then
  exec "$DIR/AuthServer" "$@"
fi
echo "AuthServer binary not found; run dotnet publish or use build.sh" >&2
exit 1
