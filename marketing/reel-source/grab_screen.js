// node grab_screen.js <seconds> <out.png> - the phone screen alone, hi-res, from guide1.html
const G = process.env.GUIDE || 'guide1';
const puppeteer = require('puppeteer-core'); const fs = require('fs'), path = require('path'), { pathToFileURL } = require('url');
(async () => {
  const b = await puppeteer.launch({ executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true, args: ['--allow-file-access-from-files'] });
  const p = await b.newPage(); await p.setViewport({ width: 1920, height: 1080 });
  await p.goto(pathToFileURL(path.join(__dirname, G + '.html')).href); await p.evaluate(() => window.ready);
  const url = await p.evaluate(t => { const tt = typeof t === 'string' ? eval(t) : t; for (let x = tt - 3; x < tt; x += .5) drawScreen(x); drawScreen(tt); return scr.toDataURL('image/png'); }, process.argv[2]);
  fs.writeFileSync(process.argv[3], Buffer.from(url.split(',')[1], 'base64')); await b.close(); console.log('ok');
})();
