// Renders brand exports with Playwright's Chromium (pre-installed in CI images / via `npx playwright`).
// Usage: node branding/render.mjs            -> icon + feature graphic
//        node branding/render.mjs --screens  -> also composes screenshots from branding/raw/<n>.png
import { chromium } from 'playwright';
import { readFileSync, existsSync, mkdirSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const out = join(here, 'export');
mkdirSync(out, { recursive: true });

const shots = [
  { n: 1, caption: 'Auto tap in seconds', sub: 'Drop a target, press play', theme: '' },
  { n: 2, caption: 'Build tap + swipe workflows', sub: 'Taps, swipes, holds and waits', theme: 'light' },
  { n: 3, caption: 'Place, reorder and tune every action', sub: 'Precise positions and timing', theme: '' },
  { n: 4, caption: 'Save reusable on-device workflows', sub: 'Run them again any time', theme: 'light' },
  { n: 5, caption: 'Pause or stop instantly', sub: 'The red Stop button is always there', theme: '' },
  { n: 6, caption: 'Private by design', sub: 'Workflows stay on your device', theme: '' },
];

const browser = await chromium.launch(existsSync('/opt/pw-browsers/chromium') ? { executablePath: '/opt/pw-browsers/chromium' } : {});
const page = await browser.newPage();

async function svgToPng(svgFile, pngFile, width, height) {
  const svg = readFileSync(join(here, svgFile), 'utf8');
  await page.setViewportSize({ width, height });
  await page.setContent(`<html><body style="margin:0">${svg.replace(/width="\d+" height="\d+"/, `width="${width}" height="${height}"`)}</body></html>`);
  await page.screenshot({ path: join(out, pngFile), clip: { x: 0, y: 0, width, height } });
  console.log('wrote', pngFile);
}

await svgToPng('icon-master.svg', 'play-icon-512.png', 512, 512);
await svgToPng('feature-graphic.svg', 'feature-graphic-1024x500.png', 1024, 500);

if (process.argv.includes('--screens')) {
  const template = readFileSync(join(here, 'screenshot-template.html'), 'utf8');
  for (const s of shots) {
    if (!existsSync(join(here, 'raw', `${s.n}.png`))) { console.log(`skip screenshot ${s.n}: branding/raw/${s.n}.png missing`); continue; }
    const html = template.replaceAll('${caption}', s.caption).replaceAll('${sub}', s.sub).replaceAll('${theme}', s.theme).replaceAll('${n}', s.n);
    const tmp = join(here, `.render-${s.n}.html`);
    writeFileSync(tmp, html);
    await page.setViewportSize({ width: 1080, height: 1920 });
    await page.goto('file://' + tmp);
    await page.screenshot({ path: join(out, `screenshot-${s.n}.png`) });
    console.log('wrote', `screenshot-${s.n}.png`);
  }
}
await browser.close();
