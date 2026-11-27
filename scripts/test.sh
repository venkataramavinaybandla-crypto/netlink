#!/usr/bin/env bash
# Role: Compiles NetLink and runs the self-written test suite.
# Inputs: Nothing; reads src/ and writes classes to out/.
# Output: PASS/FAIL lines and a final tally; exits 1 when any test fails.
# Threats: Wrong working directory, stale classes, hiding the TestRunner exit code.
# Stack: bash, cd, mkdir, find, javac, java
set -e
cd "$(dirname "$0")/.."
mkdir -p out
javac -d out $(find src -name "*.java")
java -cp out netlink.test.TestRunner
