#!/usr/bin/env bash
# Role: Compiles NetLink with plain javac and starts the console application.
# Inputs: Optional data directory as the first argument.
# Output: Compiled classes in out/ and the interactive NetLink console session.
# Threats: Wrong working directory breaking paths, stale classes, swallowed exit codes.
# Stack: bash, cd, mkdir, find, javac, java
set -e
cd "$(dirname "$0")/.."
mkdir -p out
javac -d out $(find src -name "*.java")
java -cp out netlink.Main "$@"
