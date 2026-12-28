#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
export PI_PHONE_BUILD=1
exec bash ./build.sh
