import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { VitePWA } from 'vite-plugin-pwa';

export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['hero-sunrise.jpg', 'protocol/kruse_v1.json', 'favicon.svg'],
      manifest: {
        name: 'Circadiano',
        short_name: 'Circadiano',
        description:
          'Circadian day compass anchored to local solar time: solar phases, modeled UV windows, eating/focus/workout/sleep rhythms, and optional personal signals — no account.',
        theme_color: '#F5EEDC',
        background_color: '#F5EEDC',
        display: 'standalone',
        orientation: 'portrait',
        start_url: './',
        scope: './',
        icons: [
          { src: 'icons/pwa-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icons/pwa-512.png', sizes: '512x512', type: 'image/png' },
          { src: 'icons/maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
        shortcuts: [
          {
            name: 'Add signal',
            short_name: 'Add signal',
            url: './#/today?signal=open',
            icons: [{ src: 'icons/pwa-192.png', sizes: '192x192', type: 'image/png' }],
          },
          {
            name: 'Coast',
            short_name: 'Coast',
            url: './#/coast',
            icons: [{ src: 'icons/pwa-192.png', sizes: '192x192', type: 'image/png' }],
          },
        ],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,jpg,jpeg,json,png,woff,woff2}'],
        navigateFallback: 'index.html',
      },
    }),
  ],
  server: { port: 5173 },
});
