// 안드로이드(Capacitor) 빌드에서 쓰는 플랫폼 기능. `vite build --mode android` 일 때 '@platform' 이 이 파일이에요.
import {
  AdMob,
  AdmobConsentStatus,
  BannerAdPluginEvents,
  BannerAdPosition,
  BannerAdSize,
  InterstitialAdPluginEvents,
} from '@capacitor-community/admob';
import { Browser } from '@capacitor/browser';
import { Capacitor } from '@capacitor/core';
import { Geolocation } from '@capacitor/geolocation';
import type { ReactElement, ReactNode } from 'react';
import { LocationDeniedError } from '../lib/errors';
import type { Coords } from '../lib/types';

export const platformName: 'toss' | 'android' = 'android';

const native = Capacitor.isNativePlatform();

// ---------------------------------------------------------------- 위치

export async function getLocation(): Promise<Coords> {
  if (!native) {
    // 브라우저에서 미리보기할 때
    return new Promise((resolve, reject) =>
      navigator.geolocation.getCurrentPosition(
        (p) => resolve({ lat: p.coords.latitude, lng: p.coords.longitude }),
        (err) => reject(err.code === err.PERMISSION_DENIED ? new LocationDeniedError() : err),
        { timeout: 10_000, maximumAge: 60_000 },
      ),
    );
  }

  let perm = await Geolocation.checkPermissions();
  if (perm.location !== 'granted' && perm.coarseLocation !== 'granted') {
    perm = await Geolocation.requestPermissions({ permissions: ['location', 'coarseLocation'] });
    if (perm.location !== 'granted' && perm.coarseLocation !== 'granted') throw new LocationDeniedError();
  }
  try {
    const pos = await Geolocation.getCurrentPosition({
      enableHighAccuracy: false,
      timeout: 15_000,
      maximumAge: 60_000,
    });
    return { lat: pos.coords.latitude, lng: pos.coords.longitude };
  } catch (e) {
    const msg = e instanceof Error ? e.message : String(e);
    if (/disabled|not enabled|location services/i.test(msg)) {
      throw new Error('휴대폰의 위치(GPS)가 꺼져 있어요. 설정에서 켜고 다시 시도해주세요');
    }
    throw new Error('현재 위치를 가져오지 못했어요. 잠시 뒤 다시 시도해주세요');
  }
}

// ---------------------------------------------------------------- 외부 링크

export function openExternal(url: string): void {
  if (native) Browser.open({ url }).catch(() => window.open(url, '_blank'));
  else window.open(url, '_blank', 'noopener');
}

// ---------------------------------------------------------------- 광고 (AdMob)

// Google 공식 테스트 광고 ID. 출시 전에 .env.android.local 에 실제 광고 단위 ID 를 넣으세요.
const TEST_BANNER = 'ca-app-pub-3940256099942544/9214589741';
const TEST_INTERSTITIAL = 'ca-app-pub-3940256099942544/1033173712';
const BANNER_ID = (import.meta.env.VITE_ADMOB_BANNER_ID as string | undefined) || TEST_BANNER;
const INTERSTITIAL_ID =
  (import.meta.env.VITE_ADMOB_INTERSTITIAL_ID as string | undefined) || TEST_INTERSTITIAL;
const IS_TESTING = BANNER_ID === TEST_BANNER || INTERSTITIAL_ID === TEST_INTERSTITIAL;
const INTERSTITIAL_EVERY = Math.max(1, Number(import.meta.env.VITE_AD_INTERSTITIAL_EVERY ?? 3) || 3);

let adsReady: Promise<boolean> | null = null;
let interstitialReady = false;
let interstitialLoading = false;
let searchCount = 0;

function setBannerSpace(px: number) {
  document.documentElement.style.setProperty('--ad-banner-height', `${Math.round(px)}px`);
}

async function setupAds(): Promise<boolean> {
  try {
    await AdMob.initialize({ initializeForTesting: IS_TESTING });
    // 유럽 등 동의가 필요한 지역이면 동의 화면을 보여줘요 (한국은 보통 NOT_REQUIRED).
    const consent = await AdMob.requestConsentInfo().catch(() => null);
    if (consent?.status === AdmobConsentStatus.REQUIRED && consent.isConsentFormAvailable) {
      await AdMob.showConsentForm().catch(() => null);
    }

    AdMob.addListener(BannerAdPluginEvents.SizeChanged, (size) => setBannerSpace(size.height));
    AdMob.addListener(BannerAdPluginEvents.FailedToLoad, () => setBannerSpace(0));
    AdMob.addListener(InterstitialAdPluginEvents.Loaded, () => {
      interstitialReady = true;
      interstitialLoading = false;
    });
    AdMob.addListener(InterstitialAdPluginEvents.FailedToLoad, () => {
      interstitialLoading = false;
    });

    await AdMob.showBanner({
      adId: BANNER_ID,
      adSize: BannerAdSize.ADAPTIVE_BANNER,
      position: BannerAdPosition.BOTTOM_CENTER,
      isTesting: IS_TESTING,
    });
    return true;
  } catch (e) {
    console.warn('admob init failed', e);
    return false;
  }
}

export function initPlatform(): void {
  if (!native) return;
  adsReady ??= setupAds();
  adsReady.then((ok) => ok && preloadInterstitial());
}

export function preloadInterstitial(): void {
  if (!native || !adsReady || interstitialReady || interstitialLoading) return;
  interstitialLoading = true;
  AdMob.prepareInterstitial({ adId: INTERSTITIAL_ID, isTesting: IS_TESTING }).catch(() => {
    interstitialLoading = false;
  });
}

/** INTERSTITIAL_EVERY 번째 검색마다, 준비된 전면 광고가 있으면 보여주고 닫힐 때까지 기다려요. */
export function maybeShowInterstitial(): Promise<void> {
  searchCount += 1;
  if (!native || searchCount % INTERSTITIAL_EVERY !== 0 || !interstitialReady) {
    preloadInterstitial();
    return Promise.resolve();
  }
  interstitialReady = false;
  return new Promise<void>((resolve) => {
    let settled = false;
    const handles: Promise<{ remove: () => Promise<void> }>[] = [];
    const done = () => {
      if (settled) return;
      settled = true;
      handles.forEach((h) => h.then((x) => x.remove()).catch(() => {}));
      preloadInterstitial();
      resolve();
    };
    handles.push(AdMob.addListener(InterstitialAdPluginEvents.Dismissed, done));
    handles.push(AdMob.addListener(InterstitialAdPluginEvents.FailedToShow, done));
    AdMob.showInterstitial().catch(done);
  });
}

/** 안드로이드는 화면 아래 고정 배너를 쓰므로 목록 안 배너는 없어요. */
export function InlineBanner(): ReactElement | null {
  return null;
}

export function PlatformProvider({ children }: { children: ReactNode }) {
  return <>{children}</>;
}
