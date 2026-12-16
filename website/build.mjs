// Build only this directory. Nothing from the Android build or the signing environment is public.
import { cp, mkdir, readFile, writeFile, rm } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { scene } from './scene.mjs';
process.chdir(fileURLToPath(new URL('.', import.meta.url)));
const version = '1.10.4';
const repo = 'https://github.com/slpixe/glide';
await rm('dist', { recursive: true, force: true });
await mkdir('dist');
await cp('public', 'dist', { recursive: true });
const html = (await readFile('index.html', 'utf8'))
  .replaceAll('{apk}', repo + '/releases/download/v' + version + '/Glide-' + version + '.apk')
  .replaceAll('{release}', repo + '/releases/tag/v' + version)
  .replaceAll('{repo}', repo)
  .replaceAll('{version}', version);
if (/\{[a-z]+\}/.test(html)) throw Error('Unresolved page placeholder');
await writeFile('dist/index.html', html);
await writeFile('dist/night.svg', scene());
