// Build only this directory. Nothing from the Android build or the signing environment is public.
import { cp, mkdir, readFile, writeFile, rm } from 'node:fs/promises';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { scene } from './scene.mjs';
process.chdir(fileURLToPath(new URL('.', import.meta.url)));
const version = '1.10.4';
const apkBytes = 53924;
const sha256 = '7eaad99d585b17cd431d86aba6b361f3c1b29be90a5f357ed1f9e389933152fa';
if (!/^[a-f0-9]{64}$/.test(sha256)) throw Error('Invalid release checksum');
const repo = 'https://github.com/slpixe/glide';
await rm('dist', { recursive: true, force: true });
await mkdir('dist');
await cp('public', 'dist', { recursive: true });
const {svg,lights} = scene();
const html = (await readFile('index.html', 'utf8'))
  .replace('{lights}', lights)
  .replaceAll('{apk}', repo + '/releases/download/v' + version + '/Glide-' + version + '.apk')
  .replaceAll('{release}', repo + '/releases/tag/v' + version)
  .replaceAll('{repo}', repo)
  .replaceAll('{version}', version)
  .replaceAll('{size}', (apkBytes / 1024).toFixed(1))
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
