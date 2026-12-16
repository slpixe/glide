# [Glide](https://glide.slpixe.com)

The website is static. Build from this directory with Node.js 20 or newer. No package installation, Android tools or secrets are needed.

```sh
node build.mjs
python3 -m http.server --bind 127.0.0.1 --directory dist 8080
```

Open <http://127.0.0.1:8080/>. The build renders the skyline from `scene.mjs`, fills the release links in `index.html` and copies `public/` into `dist/`. Asset URLs include a short hash of their contents to refresh cached files when the design changes. Cloudflare Pages builds from `website/` on `main` and serves only `dist/`. The local server does not interpret Pages’ `_headers`.

For each public Android release, check the APK asset name, update `version`, `apkBytes` and `sha256` in `build.mjs` and confirm the minimum Android version in `index.html`. Check both download links against the signed release. The Bluetooth APK is the only public download. Label Wi-Fi as a private preview until both the Android app and Mac receiver are published. Keep private builds and identifying device details out of the site.

## Motion

`scene.mjs` generates the static skyline and a matching layer of lights. CSS animates the lights, phone edges and gesture examples. The header and gesture section share one motion setting. It respects the system preference on load, allows an override for this page and stops animation outside the viewport. No preference is stored.

After changing the animation, check the three gesture buttons at phone and desktop widths. With reduced motion enabled, each example should still explain the final state. Use the motion button in either section to play and stop the examples, then check that both buttons agree.

Space Grotesk Latin variable (Fontsource 5.3.1) is served locally under the [SIL Open Font License](public/space-grotesk-LICENSE.txt). The phone preview uses fictional device names.
