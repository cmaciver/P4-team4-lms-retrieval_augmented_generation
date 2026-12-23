import { defineConfig } from '@playwright/test';

export default defineConfig({
  timeout: 120_000,
  workers: 1,
  reporter: [['list']],
  projects: [
    {
      name: 'api',
      testDir: './journeys',
      use: { baseURL: process.env.GATEWAY ?? 'http://localhost:8080' },
    },
    {
      name: 'ui',
      testDir: './ui',
      use: {
        baseURL: process.env.FRONTEND ?? 'http://localhost:3000',
        channel: process.env.PW_CHANNEL ?? 'chrome',
        headless: true,
      },
    },
  ],
});
