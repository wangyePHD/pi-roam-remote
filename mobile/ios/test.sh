#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p .build/modules
xcrun swiftc -module-cache-path .build/modules RoamConnect/{Connection,DeviceStore,GoogleLogin}.swift \
    Tests/main.swift -o .build/DeviceTests
.build/DeviceTests
