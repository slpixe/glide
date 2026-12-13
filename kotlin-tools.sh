#!/bin/sh
# Compiler dependencies only. R8 shrinks the Kotlin standard library with the app.
set -eu
mkdir -p "$1"
cd "$1"
fetch() {
    jar="${1##*/}-$2.jar"
    curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/$1/$2/$jar" -o "$jar"
    echo "$3  $jar" | sha256sum -c -
}
fetch org/jetbrains/kotlin/kotlin-compiler 2.2.21 0885d5546e3a18d8509ae99aaf735decc7b88e0c33fc0287b5f74bc085a7cff5
fetch org/jetbrains/kotlin/kotlin-stdlib 2.2.21 6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd
fetch org/jetbrains/kotlin/kotlin-script-runtime 2.2.21 2b1519b427b514d1536c1b425674b03fe914af637924028e9959c6625442df51
fetch org/jetbrains/kotlin/kotlin-reflect 1.6.10 3277ac102ae17aad10a55abec75ff5696c8d109790396434b496e75087854203
fetch org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm 1.8.0 9860906a1937490bf5f3b06d2f0e10ef451e65b95b269f22daf68a3d1f5065c5
fetch org/jetbrains/annotations 13.0 ace2a10dc8e2d5fd34925ecac03e4988b2c0f851650c94b8cef49ba1bd111478
