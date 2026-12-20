// Render a page in parallel slices, then join them without re-encoding.
//   PAGE=brand.html BLUR=4 JOBS=6 node render-par.js OUT.mp4
const G = process.env.GUIDE || 'guide1';
const { spawn, execSync } = require('child_process');
const fs = require('fs'), path = require('path');

const out = process.argv[2];
const jobs = parseInt(process.env.JOBS || '6', 10);
const fps = 30, dur = parseFloat(process.env.DURATION || '60');
const total = Math.round(fps * dur), per = Math.ceil(total / jobs);
const FFMPEG = execSync('python -c "import imageio_ffmpeg;print(imageio_ffmpeg.get_ffmpeg_exe())"').toString().trim();
const dir = path.join(__dirname, 'slices-' + G);
fs.mkdirSync(dir, { recursive: true });

const t0 = Date.now();
const runs = [];
for (let j = 0; j < jobs; j++) {
  const seg = path.join(dir, `seg${j}.mp4`);
  const env = { ...process.env, FROM: String(j * per), TO: String(Math.min(total, (j + 1) * per)) };
  runs.push(new Promise((ok, bad) => {
    const p = spawn('node', [path.join(__dirname, 'guide_render.js'), seg], { env, stdio: ['ignore', 'pipe', 'pipe'] });
    p.stdout.on('data', d => { const m = String(d).match(/frame (\d+)\//); if (m) console.log(`slice ${j}: frame ${m[1]}`); });
    p.stderr.on('data', d => { const s = String(d); if (/error|Error/.test(s) && !/libx264/.test(s)) console.error(`slice ${j} err: ${s.slice(0, 300)}`); });
    p.on('close', c => c === 0 ? ok(seg) : bad(new Error(`slice ${j} exited ${c}`)));
  }));
}
Promise.all(runs).then(segs => {
  const list = path.join(dir, 'list.txt');
  fs.writeFileSync(list, segs.map(s => `file '${s.replace(/\\/g, '/')}'`).join('\n'));
  execSync(`"${FFMPEG}" -y -v error -f concat -safe 0 -i "${list}" -c copy -movflags +faststart "${out}"`);
  console.log(`wrote ${out} in ${Math.round((Date.now() - t0) / 1000)}s`);
}).catch(e => { console.error(e.message); process.exit(1); });
