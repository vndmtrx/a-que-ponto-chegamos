import { defineConfig } from '@playwright/test';
import fs from 'node:fs';

const systemChromium =
  process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH ||
  (fs.existsSync('/usr/bin/chromium') ? '/usr/bin/chromium' : undefined);

export default defineConfig({
  testDir: './tests',
  fullyParallel: true,
  retries: 0,
  reporter: [['list']],
  expect: {
    toHaveScreenshot: {
      maxDiffPixelRatio: 0.01,
    },
  },
  use: {
    browserName: 'chromium',
    headless: true,
    launchOptions: systemChromium
      ? { executablePath: systemChromium }
      : undefined,
  },
});
