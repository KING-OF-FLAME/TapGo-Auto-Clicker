// Renders the Play one-time product icons (512x512 PNG). Usage: node branding/render-products.mjs
import { chromium } from 'playwright';
import { readFileSync, existsSync, mkdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const out = join(here, 'export', 'products');
mkdirSync(out, { recursive: true });
const browser = await chromium.launch(existsSync('/opt/pw-browsers/chromium') ? { executablePath: '/opt/pw-browsers/chromium' } : {});
const page = await browser.newPage();
await page.setViewportSize({ width: 512, height: 512 });
for (const [svg, png] of [['product-remove-ads.svg', 'remove_ads_lifetime-512.png'], ['product-pro.svg', 'pro_lifetime-512.png']]) {
  await page.setContent(`<html><body style="margin:0">${readFileSync(join(here, svg), 'utf8')}</body></html>`);
  await page.screenshot({ path: join(out, png), clip: { x: 0, y: 0, width: 512, height: 512 } });
  console.log('wrote', png);
}
await browser.close();
