// Run with node protocol/check.mjs after building macos/test.sh and android/build.sh.
import { spawn } from 'node:child_process';
import { createInterface } from 'node:readline';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import { strict as assert } from 'node:assert';
import { fileURLToPath } from 'node:url';

process.chdir(fileURLToPath(new URL('../', import.meta.url)));
const receivers = [];
async function start() {
    const dir = mkdtempSync(join(tmpdir(), 'glide-interop-'));
    const server = spawn('macos/.build/receiver-test', [dir], {stdio:['pipe','pipe','inherit']});
    const lines = createInterface({input:server.stdout})[Symbol.asyncIterator]();
    const read = async () => (await lines.next()).value;
    const timer = setTimeout(() => server.kill(), 60000);
    receivers.push({dir,server,timer,read});
    const port = Number((await read()).split(' ')[1]);
    assert(Number.isInteger(port) && port > 0 && port <= 65535);
    server.stdin.write('auto\n');
    assert.equal(await read(), 'OK auto');
    return port;
}

try {
    const ports = [await start(), await start()];
    const src = 'android/src/com/slpixe/glide';
    const tar = spawn('tar',['--no-xattrs','-cf','-',src+'/WifiLink.kt',src+'/Motion.kt','protocol/Probe.kt'],
                     {env:{...process.env,COPYFILE_DISABLE:'1'}});
    const client = spawn('docker',['run','--rm','-i','--cap-drop','ALL','--user','65534','--read-only',
        '--tmpfs','/tmp:exec,mode=1777','-w','/tmp','glide-android-tools:1','sh','-ec',`
        tar xf -
        stdlib=/kt/kotlin-stdlib-2.2.21.jar
        java -cp "/kt/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
          -jvm-target 17 -classpath "$stdlib" -d classes ${src}/*.kt protocol/Probe.kt
        java -cp "classes:$stdlib" com.slpixe.glide.ProbeKt host.docker.internal ${ports.join(' ')}`
    ],{stdio:['pipe','pipe','inherit']});
    tar.stdout.pipe(client.stdin);
    let output = '';
    client.stdout.on('data',chunk=>output+=chunk);
    const [code] = await once(client,'close');
    assert.equal(code,0);
    const log = output.split('\n');
    for (const [i, receiver] of receivers.entries()) {
        assert.match(log[i], /^COMPARE [0-9]{4} [0-9]{4}$/);
        assert.equal(await receiver.read(), 'CODE ' + log[i].slice(8));
    }

    const first = receivers[0];
    for (const msg of ['1 0 0','0 0 0','1 0 0','1 40 40','1 70 50','0 0 0','8 0 0','0 0 0']) {
        assert.equal(await first.read(), 'REPORT ' + msg + ' 0 0');
    }
    assert.equal(await first.read(), 'UP');
    console.log('Pairing codes, pinned reconnect, wrong-pin rejection, drags, heartbeat and buttons passed.');
    console.log(log[2]);

    for (let i = 0; i < 20; i++) {
        const slot = (i + 1) % 2;
        const {read} = receivers[slot];
        assert.equal(await read(), `REPORT 0 ${10+i} ${20+slot*10} 0 0`);
        assert.equal(await read(), 'UP');
    }
    for (const {server,read} of receivers) {
        // A final acknowledgment catches unexpected reports after the last release.
        server.stdin.write('pause\n');
        assert.equal(await read(), 'OK pause');
    }
    console.log('20 three-finger changes routed each move to the selected receiver and released every session.');
} finally {
    for (const {server,dir,timer} of receivers) {
        if (server.exitCode === null && !server.signalCode) {
            server.stdin.end('quit\n');
            await once(server,'exit');
        }
        clearTimeout(timer);
        rmSync(dir,{recursive:true,force:true});
    }
}
