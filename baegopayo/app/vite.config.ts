import aitDevtools from '@apps-in-toss/devtools/unplugin';
import react from '@vitejs/plugin-react';
import { fileURLToPath } from 'node:url';
import { defineConfig } from 'vite';

// 빌드 대상
//   기본(toss):          토스 미니앱. TDS UI + 앱인토스 SDK(위치·토스 광고) → dist/ → ait build
//   --mode android:      안드로이드 앱. 자체 UI + Capacitor(위치·AdMob)  → dist-android/ → cap sync
export default defineConfig(({ mode }) => {
  const android = mode === 'android';
  const src = (p: string) => fileURLToPath(new URL(`./src/${p}`, import.meta.url));

  return {
    plugins: android ? [react()] : [aitDevtools.vite(), react()],
    resolve: {
      alias: {
        '@ui': src(android ? 'ui/plain.tsx' : 'ui/tds.tsx'),
        '@platform': src(android ? 'platform/android.tsx' : 'platform/toss.tsx'),
      },
    },
    build: {
      outDir: android ? 'dist-android' : 'dist',
      chunkSizeWarningLimit: 1500,
    },
  };
});
