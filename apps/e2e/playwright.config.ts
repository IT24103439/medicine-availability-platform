import { defineConfig } from '@playwright/test';

// The journey is one story told in order, so tests run one at a time. The runner script starts the
// application and sets E2E_APP_URL; running Playwright directly needs the application to be up already.
export default defineConfig({
  testDir: './tests',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: process.env.E2E_APP_URL ?? 'http://localhost:14173',
    trace: 'retain-on-failure',
  },
});
