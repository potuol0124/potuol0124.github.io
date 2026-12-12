import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'io.github.potuol0124.baegopayo',
  appName: '배고파요',
  // `npm run build:android-web` 결과물 (토스용 dist/ 와 분리)
  webDir: 'dist-android',
  plugins: {
    // 화면 끝까지 그리고, 상태바·내비게이션바 높이는 CSS 변수(--safe-area-inset-*)로 받아요.
    SystemBars: { insetsHandling: 'css', initialViewportFitValueHint: 'cover' },
  },
};

export default config;
