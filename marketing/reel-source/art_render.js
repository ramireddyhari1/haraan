// node art_render.js -> ../youtube/banner.png, avatar.png, thumb.jpg (from channel_art.html)
const puppeteer = require('puppeteer-core');
const fs = require('fs'), path = require('path'), { pathToFileURL } = require('url');
(async () => {
  const b = await puppeteer.launch({ executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true, args: ['--allow-file-access-from-files'] });
  const out = path.join(__dirname, '..', 'youtube'); fs.mkdirSync(out, { recursive: true });
  for (const a of (process.env.ASSETS || 'banner,avatar,thumb').split(',')) {
    const p = await b.newPage(); p.on('pageerror', e => console.log(a, e.message));
    await p.goto(pathToFileURL(path.join(__dirname, 'channel_art.html')).href + '?asset=' + a);
    await p.evaluate(() => window.ready);
    const url = await p.evaluate(a => document.getElementById('c').toDataURL(a.startsWith('thumb') ? 'image/jpeg' : 'image/png', .92), a);
    fs.writeFileSync(path.join(out, `${a}.${a.startsWith('thumb') ? 'jpg' : 'png'}`), Buffer.from(url.split(',')[1], 'base64'));
  }
  await b.close(); console.log('done');
})();
