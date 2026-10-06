// Renders frame*.html (1080x1920) to store/screenshots/listing/ and fastlane phoneScreenshots/1-8.png.
// Each frame wraps a real emulator capture from store/screenshots/phone/.
// Run: node branding/store/render.mjs   (requires the `playwright` package and Chromium)
import { chromium } from 'playwright';
import { readdirSync, mkdirSync, copyFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..', '..');
const out = join(root, 'store', 'screenshots', 'listing');
const fastlane = join(root, 'fastlane', 'metadata', 'android', 'en-US', 'images', 'phoneScreenshots');
mkdirSync(out, { recursive: true });
mkdirSync(fastlane, { recursive: true });
const files = readdirSync(here).filter(f => /^frame\d+\.html$/.test(f)).sort();
const browser = await chromium.launch(existsSync('/opt/pw-browsers/chromium') ? { executablePath: '/opt/pw-browsers/chromium' } : {});
const page = await browser.newPage({ viewport: { width: 1080, height: 1920 } });
for (const f of files) {
  await page.goto('file://' + join(here, f));
  await page.evaluate(() => document.fonts.ready);
  await page.waitForFunction(() => [...document.images].every(i => i.complete && i.naturalWidth > 0));
  const n = f.match(/\d+/)[0];
  const png = join(out, `${n}.png`);
  await page.screenshot({ path: png });
  copyFileSync(png, join(fastlane, `${n}.png`));
  console.log('wrote', png);
}
await browser.close();
