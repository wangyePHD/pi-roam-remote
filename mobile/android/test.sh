#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -x ../.tools/jdk/bin/java ]]; then export JAVA_HOME="$PWD/../.tools/jdk"; fi
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p .build/tests
cp=.build/tests:../.tools/core.jar
javac -encoding UTF-8 -cp "$cp" -d .build/tests app/src/main/java/dev/gcy/roamconnect/{PiLink,QrFrame,PadLayout}.java app/src/test/java/dev/gcy/roamconnect/*.java
java -cp "$cp" dev.gcy.roamconnect.PiLinkTest
java -cp "$cp" dev.gcy.roamconnect.QrFrameTest
java -cp "$cp" dev.gcy.roamconnect.PadLayoutTest
