// node film.mjs still <out folder> [names]   or   node film.mjs film <out folder> shot:seconds[:from] ...   (LS_FPS, LS_SIZE=1280x720, MODELS, THREE, VANILLA)
import http from 'http'; import fs from 'fs'; import path from 'path'; import { createRequire } from 'module';
const { chromium } = createRequire(import.meta.url)('playwright');
const here = path.dirname(new URL(import.meta.url).pathname), [mode, out, ...args] = process.argv.slice(2), fps = +(process.env.LS_FPS || 30), [w, h] = (process.env.LS_SIZE || '1280x720').split('x').map(Number);
const roots = { models: process.env.MODELS, three: process.env.THREE, vanilla: process.env.VANILLA }, types = { '.js': 'text/javascript', '.html': 'text/html', '.json': 'application/json', '.png': 'image/png' };
const server = http.createServer((q, r) => { const p = path.normalize(decodeURIComponent(q.url.split('?')[0])).split('/').filter(Boolean), f = roots[p[0]] ? path.join(roots[p[0]], ...p.slice(1)) : path.join(here, ...p); fs.readFile(f, (e, d) => { r.writeHead(e ? 404 : 200, { 'content-type': types[path.extname(f)] || 'text/plain' }); r.end(d); }); }).listen(0, '127.0.0.1');
await new Promise(r => server.on('listening', r)); fs.mkdirSync(out, { recursive: true });
const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] }), page = await b.newPage({ viewport: { width: w, height: h } });
page.on('console', m => m.type() === 'error' && console.log('page:', m.text())); page.on('pageerror', e => console.log('error:', e.message));
await page.goto(`http://127.0.0.1:${server.address().port}/stage.html`); await page.waitForFunction(() => window.ready);
for (const a of args) {
	if (mode === 'slip') { const [n, m, v] = a.split(':'); console.log(a, 'slips per 1/100 s:', (await page.evaluate(k => slip(...k), [n, m, +v])).toFixed(4)); continue; }
	if (mode === 'still') { await page.evaluate(async n => { await shot('still', n); frame(0); }, a); await page.screenshot({ path: `${out}/${a}.png` }); continue; }
	const [name, sec, from = 0] = a.split(':'); await page.evaluate(n => shot(n), name);
	for (let i = 0; i < Math.round(sec * fps); i++) { await page.evaluate(t => frame(t), +from + i / fps); await page.screenshot({ path: `${out}/${name}_${String(i).padStart(4, 0)}.jpg`, quality: 93, type: 'jpeg' }); }
}
await b.close(); server.close();
