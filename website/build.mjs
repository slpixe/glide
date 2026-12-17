// Build only this directory. Nothing from the Android build or the signing environment is public.
import { cp, mkdir, readFile, writeFile, rm } from 'node:fs/promises';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { scene } from './scene.mjs';
process.chdir(fileURLToPath(new URL('.', import.meta.url)));
const version = '1.11.1';
const receiverVersion = '1.11.0';
const apkBytes = 74404;
const receiverBytes = 261976;
const sha256 = '33d76d29c78d469e34ee01df1fc3cabc8856086701c5187478cd4aed2ff0c798';
const receiverSha256 = 'ce75055f8040bcab18ef4802029fbcdcbbfc0249d8f73571dd4f299349353141';
for (const digest of [sha256, receiverSha256]) {
  if (!/^[a-f0-9]{64}$/.test(digest)) throw Error('Invalid release checksum');
}
const repo = 'https://github.com/slpixe/glide';
const download = (tag, file) => repo + '/releases/download/v' + tag + '/' + file;
const apk = 'Glide-' + version + '.apk';
const receiver = 'Glide-Receiver-' + receiverVersion + '-arm64.zip';
await rm('dist', { recursive: true, force: true });
await mkdir('dist');
await cp('public', 'dist', { recursive: true });
const {svg,lights} = scene();
const html = (await readFile('index.html', 'utf8'))
  .replace('{lights}', lights)
  .replace('{trackpad}', await readFile('trackpad.svg', 'utf8'))
  .replaceAll('{apk}', download(version, apk))
  .replaceAll('{mac}', download(receiverVersion, receiver))
  .replaceAll('{apkname}', apk)
  .replaceAll('{macname}', receiver)
  .replaceAll('{release}', repo + '/releases/tag/v' + version)
  .replaceAll('{repo}', repo)
  .replaceAll('{version}', version)
  .replaceAll('{macversion}', receiverVersion)
  .replaceAll('{size}', (apkBytes / 1024).toFixed(1))
  .replaceAll('{macsize}', (receiverBytes / 1024).toFixed(1))
  .replaceAll('{macchecksum}', receiverSha256)
  .replaceAll('{checksum}', sha256);
if (/\{[a-z]+\}/.test(html)) throw Error('Unresolved page placeholder');
await writeFile('dist/night.svg', svg);

// A CDN can keep the previous styles, script or share image after a deploy.
// Version dependencies before hashing the files that reference them.
async function versionAssets(text, files) {
  for (const file of files) {
    const bytes = await readFile('dist/' + file);
    const digest = createHash('sha256').update(bytes).digest('hex').slice(0, 12);
    text = text.replaceAll('/' + file, '/' + file + '?v=' + digest);
  }
  return text;
}
const font = 'space-grotesk.woff2';
const css = await readFile('dist/style.css', 'utf8');
await writeFile('dist/style.css', await versionAssets(css, [font, 'night.svg']));
const common = ['style.css', 'glide.svg'];
const missing = await readFile('dist/404.html', 'utf8');
await writeFile('dist/404.html', await versionAssets(missing, common));
await writeFile('dist/index.html', await versionAssets(html, [...common, font, 'icon.svg', 'guide.js', 'share.png']));
