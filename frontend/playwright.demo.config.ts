import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e-demo',
  timeout: 300000,
  expect: { timeout: 30000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    actionTimeout: 20000,
    navigationTimeout: 30000,
    baseURL: process.env.BASE_URL || 'http://localhost:4200',
    viewport: { width: 1280, height: 800 },
    screenshot: 'only-on-failure',
  },
});
