#!/bin/sh
# Renders every pass: ./render_all.sh [percent] [samples] [pass...]
PY=${PY:-/d/tools/cyber-render/.venv/Scripts/python.exe}; P=${1:-100}; N=${2:-384}; shift 2 2>/dev/null
cd "$(dirname "$0")" || exit 1
for p in ${@:-base day flash sign1 sign2 sign3 eye under head wheel depth}; do
  "$PY" scene.py "$p" "$P" "$N" > /d/tools/cyber-render/out/$p.log 2>&1 && echo "$p ok" || { echo "$p FAILED"; tail -5 /d/tools/cyber-render/out/$p.log; }
done
