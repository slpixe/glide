set -eu
mkdir classes check
javac -encoding UTF-8 -d check src/dev/glide/Motion.java src/dev/glide/Slots.java tests/Check.java
java -ea -cp check dev.glide.Check
sdk=/tools/android.jar
javac -encoding UTF-8 --release 8 -classpath "$sdk" -d classes src/dev/glide/*.java
java -cp /tools/r8.jar com.android.tools.r8.D8 --min-api 28 --lib "$sdk" classes/dev/glide/*.class
aapt package -f -M AndroidManifest.xml -S res -I "$sdk" -F app.apk
zip -Xq app.apk classes.dex
zipalign -f 4 app.apk aligned.apk
aapt dump badging aligned.apk | head -16
