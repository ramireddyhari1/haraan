// node render.js preview|print
const puppeteer = require('puppeteer-core');
const path = require('path');
(async () => {
  const mode = process.argv[2] || 'preview';
  const b = await puppeteer.launch({ executablePath: 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe', headless: true, args: ['--allow-file-access-from-files'] });
  const p = await b.newPage();
  const scale = mode === 'print' ? 5 : 0.6;          // 5x of 1800 = 9000 px = 100 dpi at 90 in
  await p.setViewport({ width: 1800, height: 1800, deviceScaleFactor: scale });
  p.on('pageerror', e => console.log('pageerror', e.message));
  await p.goto(require('url').pathToFileURL(path.join(__dirname, process.env.PAGE || 'banner.html')).href, { waitUntil: 'networkidle0' });
  await p.evaluate(() => document.fonts.ready);
  if (mode === 'print') {
    await p.screenshot({ path: path.join(__dirname, (process.env.OUT||'banner')+'-9000.png'), clip: { x: 0, y: 0, width: 1800, height: 1800 } });
    // 90 in = 8640 CSS px at 96/in; scale the 1800 px design up so the PDF page is a true 90 x 90 in, text stays vector
    await p.addStyleTag({ content: 'html{width:8640px!important;height:8640px!important;overflow:hidden} body{transform:scale(4.8);transform-origin:0 0}' });
    await p.pdf({ path: path.join(__dirname, (process.env.OUT||'banner')+'-90in.pdf'), width: '90in', height: '90in', printBackground: true, pageRanges: '1' });
  } else {
    await p.screenshot({ path: path.join(__dirname, 'preview.png') });
  }
  await b.close(); console.log('ok');
})();
