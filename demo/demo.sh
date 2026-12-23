#!/usr/bin/env bash
# Demo data for the local dev stack.
#   demo/demo.sh start    start the stack if needed and fill it with demo people, courses, progress and reviews
#   demo/demo.sh clear    delete the stack's database and Kafka messages, restart it empty (asks first; --yes skips)
#   demo/demo.sh status   show what is in it now
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
docker_dir="$here/../infrastructure/docker"

# On Windows Python is often called python or py, and python3 can be a stub that only opens the Microsoft Store.
python=
for name in python3 python py; do
  if "$name" -c 'import sys; sys.exit(sys.version_info < (3, 7))' >/dev/null 2>&1; then python=$name; break; fi
done
[ -n "$python" ] || { echo "This needs Python 3.7 or newer. Install it from https://www.python.org/downloads/"; exit 1; }

# Docker Desktop doesn't always put its command on the PATH, so look where it installs it too.
export PATH="$PATH:$HOME/.docker/bin:/usr/local/bin:/opt/homebrew/bin:/Applications/Docker.app/Contents/Resources/bin:/c/Program Files/Docker/Docker/resources/bin"
if ! command -v docker >/dev/null; then
  echo "Can't find the docker command, even if Docker Desktop is open."
  echo "  Windows with WSL: Docker Desktop > Settings > Resources > WSL integration, and switch on your distro."
  echo "  Otherwise: restart Docker Desktop, then open a new terminal."
  exit 1
fi
if ! problem=$(docker info 2>&1 >/dev/null); then
  echo "Found $(command -v docker), but it can't reach Docker. Docker says:"
  echo "$problem" | sed 's/^/  /'
  echo "If Docker Desktop is open, wait until it says it is running. Then check that 'docker ps' works in this terminal."
  exit 1
fi
docker compose version >/dev/null 2>&1 || { echo "This Docker has no 'docker compose' command. Update Docker Desktop."; exit 1; }

[ -f "$docker_dir/.env" ] || { echo "Copy infrastructure/docker/.env.example to infrastructure/docker/.env and fill it in first."; exit 1; }
set -a; eval "$(tr -d '\r' < "$docker_dir/.env")"; set +a   # Windows editors can add \r
for name in JWT_SECRET MYSQL_ROOT_PASSWORD ADMIN_EMAIL ADMIN_PASSWORD; do
  [ -n "${!name:-}" ] || { echo "Set $name in infrastructure/docker/.env first."; exit 1; }
done

compose() { (cd "$docker_dir" && docker compose "$@"); }
start_stack() {
  compose up -d --wait "$@" || { echo "Some containers did not start. Look at: docker compose -p lms-p3 ps -a"; exit 1; }
}

case "${1:-}" in
  start)
    echo "Starting the stack if it isn't running (the first build takes several minutes)..."
    start_stack --build
    "$python" "$here/demo_data.py" load ;;
  status)
    "$python" "$here/demo_data.py" status ;;
  clear)
    if [ "${2:-}" != "--yes" ]; then
      echo "This deletes EVERYTHING in your local LMS stack, not only the demo data:"
      echo "all accounts, courses, progress, reviews and Kafka messages."
      read -r -p "Type yes to go on: " answer
      [ "$answer" = yes ] || { echo "Nothing was changed."; exit 1; }
    fi
    compose down -v
    start_stack
    "$python" "$here/demo_data.py" ready ;;
  *) sed -n 2,5p "$0"; exit 1 ;;
esac
