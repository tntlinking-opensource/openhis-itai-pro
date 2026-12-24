import { chromium } from 'playwright';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const outDir = path.resolve(__dirname, '../public');

const pathD =
  'M458 311L412 256L404 250L343 312L307 339L278 355L249 366L205 375L164 376L147 371L143 365L144 353L151 338L172 308L220 253L309 162L277 145L237 132L167 197L108 256L60 313L44 338L29 372L24 396L26 425L35 444L49 459L74 474L95 481L127 486L162 487L191 485L235 477L286 459L318 442L345 424L396 380Z M712 48L702 39L686 30L660 24L630 26L605 34L575 51L549 72L509 114L472 160L529 225L583 154L616 119L648 98L658 95L675 95L687 100L698 112L702 124L702 142L695 166L670 207L691 186L707 165L720 143L727 123L730 107L729 82L724 66Z M43 103L35 131L34 163L43 147L66 129L93 119L142 112L198 113L230 118L269 129L311 149L353 180L404 230L521 368L563 411L593 434L616 446L635 451L650 452L668 449L682 443L701 429L712 417L728 392L735 376L746 336L749 302L738 326L727 341L716 351L701 359L676 362L653 356L641 350L617 333L578 296L461 165L419 124L393 102L353 74L293 44L246 30L201 24L166 24L128 30L101 40L78 55L56 79Z';

/**
 * 用 canvas 栅格化，保证透明底（playwright screenshot 易带黑底）。
 * @param {string} fill
 * @param {string} file
 */
async function render(fill, file) {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const dataUrl = await page.evaluate(
    ({ pathD: d, fill: f }) => {
      const size = 256;
      const canvas = document.createElement('canvas');
      canvas.width = size;
      canvas.height = size;
      const ctx = canvas.getContext('2d');
      ctx.clearRect(0, 0, size, size);
      const path = new Path2D(d);
      // viewBox 0 0 774 512 → 等比放进 256 方框
      const scale = Math.min(size / 774, size / 512) * 0.92;
      const ox = (size - 774 * scale) / 2;
      const oy = (size - 512 * scale) / 2;
      ctx.setTransform(scale, 0, 0, scale, ox, oy);
      ctx.fillStyle = f;
      ctx.fill(path, 'evenodd');
      return canvas.toDataURL('image/png');
    },
    { pathD, fill },
  );
  const base64 = dataUrl.replace(/^data:image\/png;base64,/, '');
  fs.writeFileSync(file, Buffer.from(base64, 'base64'));
  await browser.close();
}

await render('#007A75', path.join(outDir, 'zx-logo.png'));
await render('#ffffff', path.join(outDir, 'zx-logo-mask.png'));
console.log(
  'ok',
  fs.readdirSync(outDir).filter((f) => f.startsWith('zx')),
);
