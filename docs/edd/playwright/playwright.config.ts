import { defineConfig } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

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
  webServer: {
    command: 'npm run preview -- --host 127.0.0.1 --port 4173 --strictPort',
    cwd: path.resolve(__dirname, '../../../frontend'),
    url: 'http://127.0.0.1:4173',
    reuseExistingServer: !process.env.CI,
  },
});
