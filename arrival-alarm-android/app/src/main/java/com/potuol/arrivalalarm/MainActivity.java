package com.potuol.arrivalalarm;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

public class MainActivity extends Activity implements TripService.Listener, LocationListener {
    /** 네이버 지도 JS API 인증에 쓰이는 주소. NCP 콘솔의 Web 서비스 URL 에 이 도메인을 등록해야 한다. */
    static final String BASE_URL = "https://potuol0124.github.io/arrival-alarm/";

    private WebView web;
    private FrameLayout adBox;
    private InterstitialAd interstitial;
    private AdFree adFree;
    private LocationManager lm;
    private boolean pageReady, wantArrivedUi;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        TripService.createChannels(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        adBox = new FrameLayout(this);
        root.addView(adBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            /** 지도 라이브러리(lib/...)는 인터넷 대신 앱에 들어 있는 파일로 제공 */
            @Override public android.webkit.WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith(BASE_URL + "lib/")) {
                    String name = u.substring(BASE_URL.length()).split("[?#]")[0];
                    String mime = name.endsWith(".css") ? "text/css" : name.endsWith(".js") ? "application/javascript" : "application/octet-stream";
                    try { return new android.webkit.WebResourceResponse(mime, "utf-8", getAssets().open(name)); } catch (Exception ignored) { }
                }
                return null;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true; // 지도 로고 등 외부 링크는 브라우저로
            }
        });
        web.loadDataWithBaseURL(BASE_URL, readAsset("index.html"), "text/html", "utf-8", null);

        adFree = new AdFree(this, new AdFree.Callback() {
            @Override public void onChanged() { applyAds(); sendAdsState(); }
            @Override public void onMessage(String m) { js("window.onNativeToast&&onNativeToast(" + JSONObject.quote(m) + ")"); }
        });
        startConsent(); // 광고 제거 여부를 먼저 알고 나서 광고를 시작


        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        askPermissions();
        handleIntent(getIntent());
        setupBack();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleIntent(i); }

    private void handleIntent(Intent i) {
        if (i != null && i.getBooleanExtra("arrived", false)) {
            wantArrivedUi = true;
            if (pageReady) flushState();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        TripService.listener = this;
        startLocation();
        if (pageReady) flushState();
    }

    @Override protected void onPause() {
        super.onPause();
        TripService.listener = null;
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
    }

    // ---------- 권한 ----------
    private void askPermissions() {
        java.util.ArrayList<String> p = new java.util.ArrayList<>();
        if (!TripService.hasLocation(this)) { p.add(Manifest.permission.ACCESS_FINE_LOCATION); p.add(Manifest.permission.ACCESS_COARSE_LOCATION); }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            p.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!p.isEmpty()) requestPermissions(p.toArray(new String[0]), 1);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (TripService.hasLocation(this)) startLocation();
        else js("window.onNativeLocationError&&onNativeLocationError('위치 권한이 없어요. 설정에서 위치 권한을 허용해 주세요')");
    }

    // ---------- 화면이 켜져 있을 때의 현재 위치 ----------
    @SuppressLint("MissingPermission")
    private void startLocation() {
        if (!TripService.hasLocation(this)) return;
        try {
            lm.removeUpdates(this);
            Location best = null;
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            if (best != null) onLocationChanged(best);
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 10, this, Looper.getMainLooper());
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000, 5, this, Looper.getMainLooper());
            else js("window.onNativeLocationError&&onNativeLocationError('휴대폰의 위치(GPS)가 꺼져 있어요')");
        } catch (SecurityException ignored) { }
    }

    @Override public void onLocationChanged(Location l) {
        if (TripService.instance != null) return; // 이동 중에는 서비스가 위치를 보낸다
        js("window.onNativeLocation&&onNativeLocation(" + l.getLatitude() + "," + l.getLongitude() + "," + (l.hasAccuracy() ? l.getAccuracy() : 0) + ")");
    }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onStatusChanged(String p, int s, Bundle b) { }

    // ---------- 서비스 → 화면 ----------
    @Override public void onTripUpdate(double lat, double lng, double remKm, double mins) {
        js("window.onNativeTrip&&onNativeTrip(" + lat + "," + lng + "," + remKm + "," + mins + ")");
    }
    @Override public void onArrived(String name, double estMin) { ui.post(this::flushState); }
    @Override public void onTripEnded() { js("window.onNativeTripEnded&&onNativeTripEnded()"); }

    /** 페이지에 현재 이동/도착 상태를 알려 준다 (앱을 다시 열었을 때 포함). */
    private void flushState() {
        String st = TripService.stateJson();
        js("window.onNativeState&&onNativeState(" + JSONObject.quote(st) + ")");
        wantArrivedUi = false;
    }

    private void js(String code) {
        ui.post(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    // ---------- 광고 동의 (유럽 등 동의가 필요한 지역: Google UMP) ----------
    private ConsentInformation consent;
    private boolean adsStarted;

    private void startConsent() {
        consent = UserMessagingPlatform.getConsentInformation(this);
        consent.requestConsentInfoUpdate(this, new ConsentRequestParameters.Builder().build(),
                () -> UserMessagingPlatform.loadAndShowConsentFormIfRequired(this, err -> { startAds(); sendAdsState(); }),
                err -> startAds());
        if (consent.canRequestAds()) startAds(); // 이전에 동의를 받았으면 바로 시작
    }

    private void startAds() {
        if (adsStarted || consent == null || !consent.canRequestAds()) return;
        adsStarted = true;
        MobileAds.initialize(this, st -> { });
        applyAds();
    }

    private void sendAdsState() {
        js("window.onAdsState&&onAdsState(" + JSONObject.quote(adsJson()) + ")");
    }

    private String adsJson() {
        try { return new JSONObject(adFree == null ? "{}" : adFree.stateJson()).put("privacy", privacyOptionsRequired()).toString(); } catch (Exception e) { return "{}"; }
    }

    boolean privacyOptionsRequired() {
        return consent != null && consent.getPrivacyOptionsRequirementStatus() == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
    }

    // ---------- 광고 ----------
    /** 광고 제거를 샀으면 배너·전면 광고를 모두 빼고, 아니면 불러온다. */
    private void applyAds() {
        if (!adsStarted) return;
        if (adFree != null && adFree.removed()) {
            adBox.removeAllViews();
            adBox.setVisibility(View.GONE);
            interstitial = null;
            return;
        }
        adBox.setVisibility(View.VISIBLE);
        if (adBox.getChildCount() == 0) loadBanner();
        if (interstitial == null) loadInterstitial();
    }

    private void loadBanner() {
        AdView ad = new AdView(this);
        ad.setAdUnitId(BuildConfig.ADMOB_BANNER_ID);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = (int) (Math.max(adBox.getWidth(), dm.widthPixels) / dm.density);
        ad.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(this, Math.min(w, 728)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
        adBox.addView(ad, lp);
        ad.loadAd(new AdRequest.Builder().build());
    }

    private void loadInterstitial() {
        if (adFree != null && adFree.removed()) return;
        InterstitialAd.load(this, BuildConfig.ADMOB_INTERSTITIAL_ID, new AdRequest.Builder().build(), new InterstitialAdLoadCallback() {
            @Override public void onAdLoaded(InterstitialAd ad) { interstitial = ad; }
            @Override public void onAdFailedToLoad(LoadAdError e) { interstitial = null; }
        });
    }

    private void showInterstitial() {
        InterstitialAd ad = interstitial;
        if (adFree != null && adFree.removed()) { js("window.onAdDone&&onAdDone()"); return; }
        if (ad == null) { js("window.onAdDone&&onAdDone()"); loadInterstitial(); return; }
        interstitial = null;
        ad.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override public void onAdDismissedFullScreenContent() { js("window.onAdDone&&onAdDone()"); loadInterstitial(); }
            @Override public void onAdFailedToShowFullScreenContent(AdError e) { js("window.onAdDone&&onAdDone()"); loadInterstitial(); }
        });
        ad.show(this);
    }

    // ---------- 페이지에서 부르는 함수 ----------
    class Bridge {
        @JavascriptInterface public String getConfig() {
            try {
                return new JSONObject().put("mapKey", BuildConfig.NAVER_MAP_KEY)
                        .put("search", !BuildConfig.NAVER_SEARCH_ID.isEmpty() && !BuildConfig.NAVER_SEARCH_SECRET.isEmpty())
                        .put("version", BuildConfig.VERSION_NAME).toString();
            } catch (Exception e) { return "{}"; }
        }
        @JavascriptInterface public void ready() { ui.post(() -> { pageReady = true; flushState(); }); }
        @JavascriptInterface public String startTrip(String json) {
            if (!TripService.hasLocation(MainActivity.this)) { ui.post(MainActivity.this::askPermissions); return "noperm"; }
            Intent i = new Intent(MainActivity.this, TripService.class).setAction(TripService.ACTION_START).putExtra("trip", json);
            startForegroundService(i);
            return "ok";
        }
        @JavascriptInterface public void stopTrip() {
            if (TripService.instance != null) startService(new Intent(MainActivity.this, TripService.class).setAction(TripService.ACTION_CANCEL));
        }
        @JavascriptInterface public void stopAlarm() {
            AlarmPlayer.stopAll();
            if (TripService.instance != null) startService(new Intent(MainActivity.this, TripService.class).setAction(TripService.ACTION_STOP_ALARM));
        }
        @JavascriptInterface public void preview(String id, float vol) { AlarmPlayer.play(MainActivity.this, id, vol, false, true); }
        @JavascriptInterface public String getAds() {
            return adsJson();
        }
        @JavascriptInterface public void adPrivacy() {
            ui.post(() -> UserMessagingPlatform.showPrivacyOptionsForm(MainActivity.this, err -> { }));
        }
        @JavascriptInterface public void buyRemoveAds() { if (adFree != null) adFree.buy(); }
        @JavascriptInterface public void restorePurchases() { if (adFree != null) adFree.restore(true); }
        @JavascriptInterface public void showInterstitial() { ui.post(MainActivity.this::showInterstitial); }
        @JavascriptInterface public void openSettings() {
            ui.post(() -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        }
        @JavascriptInterface public void search(String q, int id) {
            new Thread(() -> {
                String out = "[]";
                try {
                    URL u = new URL("https://openapi.naver.com/v1/search/local.json?display=5&query=" + URLEncoder.encode(q, "UTF-8"));
                    HttpURLConnection c = (HttpURLConnection) u.openConnection();
                    c.setConnectTimeout(6000); c.setReadTimeout(6000);
                    c.setRequestProperty("X-Naver-Client-Id", BuildConfig.NAVER_SEARCH_ID);
                    c.setRequestProperty("X-Naver-Client-Secret", BuildConfig.NAVER_SEARCH_SECRET);
                    if (c.getResponseCode() == 200) {
                        JSONArray items = new JSONObject(readAll(c.getInputStream())).optJSONArray("items");
                        JSONArray res = new JSONArray();
                        for (int k = 0; items != null && k < items.length(); k++) {
                            JSONObject it = items.getJSONObject(k);
                            double x = it.optDouble("mapx", 0), y = it.optDouble("mapy", 0);
                            if (x == 0 || y == 0) continue;
                            String cat = it.optString("category", "");
                            int gt = cat.lastIndexOf('>');
                            res.put(new JSONObject().put("name", strip(it.optString("title")))
                                    .put("cat", gt >= 0 ? cat.substring(gt + 1) : cat)
                                    .put("gu", it.optString("roadAddress", it.optString("address", "")))
                                    .put("lat", y / 1e7).put("lng", x / 1e7));
                        }
                        out = res.toString();
                    }
                } catch (Exception ignored) { }
                String safe = out.replace(" ", " ").replace(" ", " ");
                js("window.onNativeSearch&&onNativeSearch(" + id + "," + safe + ")");
            }).start();
        }
    }

    static String strip(String s) { return s.replaceAll("<[^>]*>", "").replace("&amp;", "&").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">"); }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) { return readAll(in); } catch (Exception e) { return "<p>앱 화면을 불러오지 못했어요</p>"; }
    }

    static String readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString("UTF-8");
    }

    /** 뒤로 가기: 앱을 끄지 않고 뒤로 보내 이동 중 알림이 계속되게 함 (Android 16 예측형 뒤로 가기 대응) */
    private void setupBack() {
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> moveTaskToBack(true));
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { moveTaskToBack(true); }
}
