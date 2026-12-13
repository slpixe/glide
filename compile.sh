set -eu
mkdir classes check
javac -encoding UTF-8 -d check src/dev/glide/Motion.java src/dev/glide/Slots.java tests/Check.java
java -ea -cp check dev.glide.Check
sdk=${GLIDE_SDK:-/tools/android37.jar}
javac -encoding UTF-8 --release 8 -classpath "$sdk" -d classes src/dev/glide/*.java
echo '-keep public class dev.glide.Pad { public <init>(); }' > rules.pro
java -cp "${GLIDE_R8:-/tools/r8.jar}" com.android.tools.r8.R8 --release --min-api 35 --lib "$sdk" --pg-conf rules.pro classes/dev/glide/*.class
touch -t 200001010000 classes.dex
zip -Xq app.apk classes.dex
zipalign -f 4 app.apk aligned.apk
