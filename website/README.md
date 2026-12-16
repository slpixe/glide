# [Glide](https://glide.slpixe.com)

The website is static. Build from this directory with Node.js 20 or newer. No package installation, Android tools or secrets are needed.

```sh
node build.mjs
python3 -m http.server --bind 127.0.0.1 --directory dist 8080
```

Open <http://127.0.0.1:8080/>. The build renders the skyline from `scene.mjs`, fills the release links in `index.html` and copies `public/` into `dist/`. Cloudflare Pages builds from `website/` on `main` and serves only `dist/`. The local server does not interpret Pages’ `_headers`.

For each public Android release, check the APK asset name, update `version`, `apkBytes` and `sha256` in `build.mjs` and confirm the minimum Android version in `index.html`. Check both download links against the signed release. Keep unreleased features and identifying device details out of the site.

Space Grotesk Latin variable (Fontsource 5.3.1) is served locally under the [SIL Open Font License](public/space-grotesk-LICENSE.txt). The phone preview uses fictional device names.
