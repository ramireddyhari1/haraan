// node render.js [out.mp4]            -> full video
// node render.js --stills 1,6,12 ...  -> PNG stills at those seconds
const puppeteer = require('puppeteer-core');
const { spawn, execSync } = require('child_process');
const fs = require('fs'), path = require('path');

const BLUR = parseInt(process.env.BLUR || '1', 10);
const EDGE = 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe';
const FFMPEG = execSync('python -c "import imageio_ffmpeg;print(imageio_ffmpeg.get_ffmpeg_exe())"').toString().trim();

(async () => {
  const args = process.argv.slice(2);
  const browser = await puppeteer.launch({ executablePath: EDGE, headless: true, args: ['--allow-file-access-from-files'] });
  const page = await browser.newPage();
  await page.setViewport({ width: 1080, height: 1920 });
  page.on('console', m => console.log('page:', m.text()));
  page.on('pageerror', e => console.log('pageerror:', e.message));
  await page.goto('file:///' + path.join(__dirname, process.env.PAGE || 'reel.html').replace(/\\/g, '/'));
  await page.evaluate(() => window.ready);
  // video frames go over as JPEG q.97 (PNG encoding was most of the frame time); stills stay PNG
  const grab = async (t, fmt = 'image/jpeg') => {
    // BLUR=n renders n sub-frames per frame and averages them (motion blur), if the page has renderBlur
    const url = await page.evaluate((t, n, fmt) => { if (n > 1 && window.renderBlur) renderBlur(t, n); else renderFrame(t); return document.getElementById('c').toDataURL(fmt, .97); }, t, BLUR, fmt);
    return Buffer.from(url.split(',')[1], 'base64');
  };

  if (args[0] === '--stills') {
    fs.mkdirSync(path.join(__dirname, 'stills'), { recursive: true });
    for (const s of args[1].split(',')) fs.writeFileSync(path.join(__dirname, 'stills', `t${s}.png`), await grab(parseFloat(s), 'image/png'));
  } else {
    const out = args[0] || path.join(__dirname, 'actionboard-reel.mp4');
    const { DURATION, FPS } = await page.evaluate(() => ({ DURATION: window.DURATION, FPS: window.FPS }));
    const ff = spawn(FFMPEG, ['-y', '-f', 'image2pipe', '-framerate', String(FPS), '-i', '-',
      '-c:v', 'libx264', '-preset', 'slow', '-crf', '16', '-pix_fmt', 'yuv420p', '-profile:v', 'high',
      '-movflags', '+faststart', out], { stdio: ['pipe', 'ignore', 'inherit'] });
    // FROM/TO (frame numbers) render one slice, so slices can run side by side
    const n = DURATION * FPS, from = parseInt(process.env.FROM || '0', 10), to = Math.min(n, parseInt(process.env.TO || String(n), 10));
    for (let i = from; i < to; i++) {
      const buf = await grab(i / FPS);
      if (!ff.stdin.write(buf)) await new Promise(r => ff.stdin.once('drain', r));
      if (i % 60 === 0) console.log(`frame ${i}/${to}`);
    }
    ff.stdin.end();
    await new Promise(r => ff.on('close', r));
    console.log('wrote', out);
  }
  await browser.close();
})();
