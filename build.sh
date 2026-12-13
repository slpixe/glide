#!/bin/sh
set -eu
umask 077
cd "$(dirname "$0")"
key=${GLIDE_KEY_DIR:-"${XDG_DATA_HOME:-$HOME/.local/share}/glide/signing"}
mkdir -p "$key" build
key=$(cd "$key" && pwd -P)
case "$key/" in
    "$(pwd -P)/"*) echo 'Choose a signing directory outside the checkout.' >&2; exit 1 ;;
esac
tmp=$(mktemp -d "$PWD/build/tmp.XXXXXXXX")
trap 'rm -rf "$tmp"' EXIT
trap 'exit 1' HUP INT TERM
image=glide-android-tools:1
docker build --target tools -t "$image" - < Dockerfile
docker build --platform linux/amd64 --target resources -t glide-resources:1 - < Dockerfile
export COPYFILE_DISABLE=1
# Containers get only the files listed in the tar streams. No host mounts.
isolated() {
    docker run -i --rm --network none --cap-drop ALL --user 65534 \
        --read-only --tmpfs /tmp:exec,mode=1777 -w /tmp "$image" \
        sh -ec 'mkdir app; cd app; tar xf -; exec sh -ec "$1"' glide "$1"
}
tar --no-xattrs -cf - AndroidManifest.xml res |
    docker run -i --rm --platform linux/amd64 --network none --cap-drop ALL --user 65534 \
        --read-only --tmpfs /tmp:mode=1777 -w /tmp glide-resources:1 sh -ec '
        tar xf -
        /tools/aapt2 compile --dir res -o resources.zip >&2
        /tools/aapt2 link -I /tools/android37.jar --manifest AndroidManifest.xml -o app.apk resources.zip >&2
        cat app.apk' > "$tmp/app.apk"
tar --no-xattrs -cf - src tests compile.sh -C "$tmp" app.apk |
    isolated 'sh compile.sh >&2; cat aligned.apk' > "$tmp/aligned.apk"

if [ ! -e "$key/glide.pk8" ] && [ ! -e "$key/glide.crt" ]; then
    echo "Creating a local signing key in $key" >&2
    openssl genrsa -out "$tmp/key.pem" 3072
    openssl req -new -x509 -sha256 -key "$tmp/key.pem" -out "$key/glide.crt" \
        -days 10000 -subj '/CN=Glide local build'
    openssl pkcs8 -topk8 -nocrypt -in "$tmp/key.pem" -outform DER -out "$key/glide.pk8"
fi
if [ ! -s "$key/glide.pk8" ] || [ ! -s "$key/glide.crt" ]; then
    echo 'Incomplete signing key pair. Restore both files before building.' >&2
    exit 1
fi
# Separate signing from compilation so tests never see the private key.
tar --no-xattrs -cf - -C "$tmp" aligned.apk -C "$key" glide.pk8 glide.crt |
    isolated 'apksigner sign --key glide.pk8 --cert glide.crt --out signed.apk aligned.apk >&2
              apksigner verify --verbose signed.apk >&2
              cat signed.apk' > "$tmp/signed.apk"
mv "$tmp/signed.apk" build/Glide.apk
echo 'Built and verified build/Glide.apk'
