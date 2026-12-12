// 타입 체크 전용 파일 (번들에 들어가지 않아요).
// 토스용/안드로이드용 구현이 같은 API 를 내보내는지 tsc 가 확인해요.
import type * as AndroidPlatform from '../platform/android';
import type * as TossPlatform from '../platform/toss';
import type * as Plain from './plain';
import type * as Tds from './tds';

type Same<A, B> = [A] extends [B] ? ([B] extends [A] ? true : false) : false;
type Shape<T> = { [K in keyof T]: T[K] extends string ? string : T[K] };

export const uiParity: Same<keyof typeof Tds, keyof typeof Plain> = true;
export const uiTypes: Shape<typeof Tds> extends Shape<typeof Plain> ? true : false = true;
export const platformParity: Same<keyof typeof TossPlatform, keyof typeof AndroidPlatform> = true;
export const platformTypes: Shape<typeof TossPlatform> extends Shape<typeof AndroidPlatform> ? true : false = true;
