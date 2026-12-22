// Takes the picture of the page docs/design/mock.py writes.
const { chromium } = require('playwright');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1420, height: 1000 }, deviceScaleFactor: 2 });
  await page.goto('file://' + process.cwd() + '/build/mock.html');
  await page.waitForTimeout(300);
  await page.screenshot({ path: 'docs/design/pulse-1.0-mockup.png', fullPage: true });
  await browser.close();
})();
