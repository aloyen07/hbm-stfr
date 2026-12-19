#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
venv=${STFR_VENV:-}
if [[ -z "$venv" && -f .stfr-venv ]]; then
    venv=$(<.stfr-venv)
fi
python="${venv:-.venv}/bin/python"
if [[ ! -x "$python" ]]; then
    echo "Set STFR_VENV or write the venv directory to .stfr-venv" >&2
    exit 1
fi
entry=tools/train_stfr.py
if [[ ${1:-} == evaluate ]]; then
    entry=tools/evaluate_stfr.py
    shift
fi
exec "$python" -B -u "$entry" "$@"
