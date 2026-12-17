set -eu
mkdir classes check
sdk=${GLIDE_SDK:-/tools/android37.jar}
kt=${GLIDE_KOTLIN:-/kt}
stdlib="$kt/kotlin-stdlib-2.2.21.jar"
java -cp "$kt/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
    -jvm-target 17 -classpath "$sdk:$stdlib" -d classes src/com/slpixe/glide/*.kt
javac -encoding UTF-8 -cp "classes:$stdlib:$sdk" -d check tests/Check.java
java -ea -cp "classes:check:$stdlib" com.slpixe.glide.Check
cat > rules.pro <<'RULES'
-keep public class com.slpixe.glide.Pad { public <init>(); }
-dontwarn org.jetbrains.annotations.**
-dontwarn org.intellij.lang.annotations.**
RULES
java -cp "${GLIDE_R8:-/tools/r8.jar}" com.android.tools.r8.R8 --release --min-api 35 \
    --lib "$sdk" --pg-conf rules.pro classes/com/slpixe/glide/*.class "$stdlib"
touch -t 200001010000 classes.dex
zip -Xq app.apk classes.dex
zipalign -f 4 app.apk aligned.apk
