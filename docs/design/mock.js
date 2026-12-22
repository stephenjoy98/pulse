// Takes the picture of a page the mock scripts write: node docs/design/mock.js build/mock.html docs/design/x.png
const { chromium } = require('playwright');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage({ viewport: { width: 1420, height: 1000 }, deviceScaleFactor: 2 });
  await page.goto('file://' + process.cwd() + '/' + process.argv[2]);
  await page.waitForTimeout(300);
  await page.screenshot({ path: process.argv[3], fullPage: true });
  await browser.close();
})();
