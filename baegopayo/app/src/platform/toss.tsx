// 앱인토스(토스 미니앱) 빌드에서 쓰는 플랫폼 기능. vite.config.ts 가 '@platform' 을 이 파일로 연결해요.
import { openURL } from '@apps-in-toss/web-framework';
import { TDSMobileAITProvider } from '@toss/tds-mobile-ait';
import type { ReactNode } from 'react';

export { getLocation } from './toss-location';
export { maybeShowInterstitial, preloadInterstitial } from './toss-ads';
/** 결과 목록 사이에 끼우는 배너 */
export { TossBanner as InlineBanner } from './TossBanner';

export const platformName: 'toss' | 'android' = 'toss';

/** 앱 시작 시 한 번. 토스 배너는 목록 안에서 필요할 때 초기화해요. */
export function initPlatform(): void {}

export function openExternal(url: string): void {
  openURL(url).catch(() => window.open(url, '_blank', 'noopener'));
}

export function PlatformProvider({ children }: { children: ReactNode }) {
  return <TDSMobileAITProvider>{children}</TDSMobileAITProvider>;
}
