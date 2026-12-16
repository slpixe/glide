// Exercises the real Network.framework listener on loopback. No Quartz events.
import assert from 'node:assert/strict';
import { randomBytes, createHash } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawn } from 'node:child_process';
import { connect } from 'node:tls';
import { createInterface } from 'node:readline';
import { once } from 'node:events';

const folder = mkdtempSync(join(tmpdir(), 'glide-test-'));
const server = spawn('.build/receiver-test', [folder], { stdio: ['pipe', 'pipe', 'inherit'] });
const lines = createInterface({input:server.stdout})[Symbol.asyncIterator]();
const sockets = new Set();
let port;
const timeout = setTimeout(() => { server.kill(); throw Error('test timeout'); }, 25000);
async function expect(pattern) {
  const {value} = await lines.next();
  if (process.env.VERBOSE) console.log(value);
  if (typeof pattern === 'string') assert.equal(value, pattern);
  else assert.match(value || '', pattern);
  return value;
}
async function cmd(value) {
  server.stdin.write(value + '\n');
  await expect('OK ' + value);
}
async function listen() { port = Number((await expect(/^PORT /)).slice(5)); }
const digest = (...fields) => {
  const hash = createHash('sha256');
  for (const field of fields) hash.update(field);
  return hash.digest();
};
async function socket() {
  // Only the isolated test server has a fresh self-signed identity each run.
  const channel = connect({host:'127.0.0.1', port, minVersion:'TLSv1.3', rejectUnauthorized:false});
  sockets.add(channel);
  channel.on('close', () => sockets.delete(channel));
  await once(channel,'secureConnect');
  const pin = digest(channel.getPeerCertificate().raw);
  const read = async n => {
    while (true) {
      const bytes = channel.read(n);
      if (bytes) return bytes;
      if (channel.readableEnded || channel.destroyed) throw Error('early close reading '+n);
      await once(channel, 'readable');
    }
  };
  const send = (...fields) => channel.write(Buffer.concat(fields.map(f => typeof f === 'number' ? Buffer.from([f]) : f)));
  return {channel,pin,send,read,close:()=>channel.destroy()};
}
async function attempt(token, answer) {
  const peer = await socket();
  peer.send(16,token);
  assert.equal((await peer.read(1))[0], answer);
  return peer;
}
async function startPair(split = false) {
  const peer = await socket();
  const phone = randomBytes(32);
  const commitment = digest('Glide/1/commit', phone, peer.pin);
  if (split) {
    peer.send(1,commitment.subarray(0,4));
    await new Promise(resolve=>setTimeout(resolve,10));
    peer.send(commitment.subarray(4));
  } else peer.send(1,commitment);
  assert.equal((await peer.read(1))[0],2);
  const challenge = await peer.read(32);
  peer.send(phone);
  const sas = String(digest('Glide/1/check',phone,challenge,peer.pin).readUInt32BE(0)%100000000).padStart(8,'0');
  await expect('CODE '+sas.slice(0,4)+' '+sas.slice(4));
  return peer;
}
try {
  await listen();
  (await attempt(randomBytes(32),32)).close();
  const invalid = await socket();
  invalid.send(1,randomBytes(32));
  assert.equal((await invalid.read(33))[0],2);
  invalid.send(randomBytes(32));
  assert.equal((await invalid.read(1))[0],32);
  invalid.close();
  await cmd('pair');
  await new Promise(resolve => setTimeout(resolve, 1050)); // pairing rate limit
  const pair = await startPair(true);
  const other = await socket();
  other.send(1,randomBytes(32));
  assert.equal((await other.read(1))[0],32);
  other.close();
  await cmd('yes');
  assert.equal(pair.channel.readableLength,0);
  pair.send(4);
  assert.equal((await pair.read(1))[0],3);
  const token = await pair.read(32);
  assert.equal((await pair.read((await pair.read(1))[0])).toString(),'Test Mac');
  pair.close();
  const unsolicited = await socket();
  unsolicited.send(1,randomBytes(32));
  assert.equal((await unsolicited.read(1))[0],32);
  unsolicited.close();
  await cmd('no-access');
  (await attempt(token,33)).close();
  await cmd('access');
  const a = await attempt(token,17);
  assert.deepEqual(a.pin,pair.pin);
  a.send(1,127,129,0,0,1,255,1,2,254,128,0,0,0,0);
  await expect('REPORT 1 127 -127 0 0');
  await expect('REPORT 1 -1 1 2 -2');
  assert.equal((await a.read(1))[0],129);
  (await attempt(randomBytes(32),32)).close();
  a.send(1,0,0,0,0);
  await expect('REPORT 1 0 0 0 0');
  const b = await attempt(token,17);
  await expect('UP');
  a.close();
  b.send(16,0,0,0,0);
  await expect('REPORT 16 0 0 0 0');
  b.send(0,128,0,0,0);
  await expect('UP');
  b.close();
  const c = await attempt(token,17);
  c.send(1,7,9,0,0);
  await expect('REPORT 1 7 9 0 0');
  c.close();
  await expect('UP');
  const d = await attempt(token,17);
  d.send(1,0,0,0,0);
  await expect('REPORT 1 0 0 0 0');
  await expect('UP'); // missing heartbeat releases held buttons
  d.close();
  await cmd('pair');
  const denied = await startPair();
  denied.send(4);
  await cmd('no');
  denied.close();
  const e = await attempt(token,17);
  server.stdin.write('pause\n');
  await expect('UP');
  await expect('OK pause');
  e.close();
  await cmd('resume');
  await listen();
  const f = await attempt(token,17);
  server.stdin.write('forget\n');
  await expect('UP');
  await expect('OK forget');
  f.close();
  await cmd('pair');
  await listen();
  (await attempt(token,32)).close();
  console.log('Passed: TLS 1.3, pairing and rejection, endpoint binding, token revocation, permissions, handoff, drag release, invalid frames, pause, idle timeout.');
} finally {
  for (const s of sockets) s.destroy();
  if (server.exitCode === null && !server.signalCode) {
    server.stdin.end('quit\n');
    await once(server,'exit');
  }
  clearTimeout(timeout);
  rmSync(folder,{recursive:true,force:true});
}
