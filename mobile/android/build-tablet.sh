#!/bin/bash
# The tablet has its own identity and key. Never publish .tools/ or its contents.
set -euo pipefail
cd "$(dirname "$0")"
export PI_PAD_BUILD=1
exec bash ./build.sh
