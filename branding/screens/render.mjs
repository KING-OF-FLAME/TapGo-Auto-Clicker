// Renders shot*.html (1080x1920) to ../export/screenshots/*.png and fastlane phoneScreenshots.
// Run: node branding/screens/render.mjs   (requires the `playwright` package and Chromium)
import { chromium } from 'playwright';
import { readdirSync, mkdirSync, copyFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const out = join(here, '..', 'export', 'screenshots');
const fastlane = join(here, '..', '..', 'fastlane', 'metadata', 'android', 'en-US', 'images', 'phoneScreenshots');
mkdirSync(out, { recursive: true });
mkdirSync(fastlane, { recursive: true });
const only = process.argv[2];
const files = readdirSync(here).filter(f => /^shot\d+\.html$/.test(f) && (!only || f === only)).sort();
const browser = await chromium.launch(existsSync('/opt/pw-browsers/chromium') ? { executablePath: '/opt/pw-browsers/chromium' } : {});
const page = await browser.newPage({ viewport: { width: 1080, height: 1920 } });
for (const f of files) {
  await page.goto('file://' + join(here, f));
  await page.evaluate(() => document.fonts.ready);
  const n = f.match(/\d+/)[0];
  const png = join(out, `screenshot-${n}.png`);
  await page.screenshot({ path: png });
  copyFileSync(png, join(fastlane, `${n}.png`));
  console.log('wrote', png);
}
await browser.close();
