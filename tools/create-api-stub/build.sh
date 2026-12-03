#!/bin/sh
# builds libs/create-api-stub.jar (compile-only; never shipped) against the recompiled Minecraft jar RFG makes
set -e
D=$(cd "$(dirname "$0")" && pwd); P="$D/../.."
J=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk}
rm -rf "$D/out" && mkdir -p "$D/out"
CP="$P/build/rfg/recompiled_minecraft-1.12.2.jar:$(find ~/.gradle/caches -name 'log4j-api-2*.jar' | head -1)"
"$J/bin/javac" --release 8 -nowarn -cp "$CP" -d "$D/out" $(find "$D/src" -name '*.java')
"$J/bin/jar" cf "$P/libs/create-api-stub.jar" -C "$D/out" .
rm -rf "$D/out"
