# 도착 알람 (Android)

목적지를 정하면 예상 도착 시간을 카운트다운하고, 목적지 반경에 들어서면 알람을 울리는 앱.

- 화면: `app/src/main/assets/index.html` (WebView). 웹 미리보기(`../arrival-alarm/index.html`)에 앱 연동 코드를 더한 판
- 이동 추적: `TripService` 포그라운드 서비스가 GPS로 남은 거리·시간을 계산하고, 반경 안에 들어오면 알람 음량으로 소리·진동·전체 화면 알림
- 광고: AdMob 하단 배너 + 도착 후 전면 광고. release 빌드는 실제 광고 ID, debug 빌드는 Google 테스트 광고
- 광고 제거: Google Play 일회성 인앱 상품(`AdFree.java`, 기본 상품 ID `remove_ads`). 구매하면 배너·전면 광고가 모두 빠지고, 설정 탭에서 구매 복원 가능.
  Play Console > 수익 창출 > 인앱 상품에서 같은 ID로 상품을 만들고 활성화해야 하며, Play 스토어(내부 테스트 트랙 포함)로 설치한 앱에서만 결제 창이 열림

## 키 설정
`keys.properties.example`을 `keys.properties`로 복사해 값을 채운 뒤 다시 빌드.
- `NAVER_MAP_KEY`: 네이버 클라우드 플랫폼 Maps Client ID. Dynamic Map(Web)과 Geocoding을 켜고, Web 서비스 URL에 `https://potuol0124.github.io` 등록
- `NAVER_SEARCH_ID` / `NAVER_SEARCH_SECRET`: developers.naver.com 검색 API(지역)
- `ADMOB_*`: AdMob 앱 ID와 광고 단위 ID

키가 없으면: 지도는 OpenStreetMap 전국 지도(Leaflet, 앱에 포함), 검색은 OpenStreetMap Nominatim. 둘 다 공용 서버라 출시용으로는 네이버 키를 넣을 것. GPS 추적·알람은 키 없이도 동작.

## 빌드
```
./gradlew assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```
