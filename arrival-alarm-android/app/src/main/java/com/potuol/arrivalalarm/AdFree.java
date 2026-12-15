package com.potuol.arrivalalarm;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import org.json.JSONObject;

import java.util.Collections;
import java.util.List;

/** 광고 제거 일회성 인앱 상품 (Google Play 결제). */
final class AdFree {
    interface Callback { void onChanged(); void onMessage(String msg); }

    private static final String PREF = "adfree", KEY = "removed";
    private final Activity act;
    private final Callback cb;
    private final SharedPreferences prefs;
    private BillingClient client;
    private ProductDetails details;
    private String state = "connecting"; // connecting | ready | unavailable | pending

    AdFree(Activity a, Callback cb) {
        this.act = a; this.cb = cb;
        prefs = a.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        client = BillingClient.newBuilder(a)
                .setListener(this::onPurchases)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        connect();
    }

    boolean removed() { return prefs.getBoolean(KEY, false); }

    String stateJson() {
        try {
            String price = details != null && details.getOneTimePurchaseOfferDetails() != null
                    ? details.getOneTimePurchaseOfferDetails().getFormattedPrice() : "";
            return new JSONObject().put("removed", removed()).put("price", price)
                    .put("state", details == null && "ready".equals(state) ? "noproduct" : state).toString();
        } catch (Exception e) { return "{}"; }
    }

    private void connect() {
        client.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) { state = "unavailable"; changed(); return; }
                state = "ready";
                loadProduct();
                restore(false);
            }
            @Override public void onBillingServiceDisconnected() { state = "connecting"; changed(); }
        });
    }

    private void loadProduct() {
        QueryProductDetailsParams p = QueryProductDetailsParams.newBuilder().setProductList(Collections.singletonList(
                QueryProductDetailsParams.Product.newBuilder().setProductId(BuildConfig.REMOVE_ADS_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP).build())).build();
        client.queryProductDetailsAsync(p, (r, result) -> {
            List<ProductDetails> list = result.getProductDetailsList();
            details = list != null && !list.isEmpty() ? list.get(0) : null;
            changed();
        });
    }

    /** 구매 내역 복원. 다른 폰에서 샀거나 앱을 다시 깔았을 때. */
    void restore(boolean tell) {
        if (!client.isReady()) { if (tell) cb.onMessage("Google Play에 연결하는 중이에요. 잠시 뒤 다시 눌러 주세요"); return; }
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(), (r, purchases) -> {
            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) { if (tell) cb.onMessage("구매 내역을 불러오지 못했어요"); return; }
            boolean owned = false;
            for (Purchase pu : purchases) owned |= handle(pu);
            // Play가 환불/취소를 알려 주면 다시 광고를 보여 준다
            prefs.edit().putBoolean(KEY, owned).apply();
            if (tell) cb.onMessage(owned ? "광고 제거 구매를 복원했어요" : "이 Google 계정에는 광고 제거 구매 내역이 없어요");
            changed();
        });
    }

    void buy() {
        if (removed()) { cb.onMessage("이미 광고가 제거되어 있어요"); return; }
        if (!client.isReady() || details == null) {
            cb.onMessage("unavailable".equals(state) ? "이 기기에서는 Google Play 결제를 쓸 수 없어요" : "상품 정보를 불러오지 못했어요. Play 스토어에서 설치한 앱에서만 구매할 수 있어요");
            return;
        }
        BillingFlowParams f = BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(
                BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build())).build();
        act.runOnUiThread(() -> client.launchBillingFlow(act, f));
    }

    private void onPurchases(BillingResult r, List<Purchase> purchases) {
        int code = r.getResponseCode();
        if (code == BillingClient.BillingResponseCode.OK && purchases != null) {
            boolean owned = false;
            for (Purchase p : purchases) owned |= handle(p);
            if (owned) { prefs.edit().putBoolean(KEY, true).apply(); cb.onMessage("광고가 제거됐어요. 고마워요!"); }
            changed();
        } else if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            restore(true);
        } else if (code != BillingClient.BillingResponseCode.USER_CANCELED) {
            cb.onMessage("결제를 마치지 못했어요 (" + code + ")");
        }
    }

    /** @return 이 구매로 광고 제거가 확정되었는지 */
    private boolean handle(Purchase p) {
        if (!p.getProducts().contains(BuildConfig.REMOVE_ADS_PRODUCT_ID)) return false;
        if (p.getPurchaseState() == Purchase.PurchaseState.PENDING) {
            state = "pending";
            cb.onMessage("결제가 승인되면 광고가 자동으로 사라져요");
            return false;
        }
        if (p.getPurchaseState() != Purchase.PurchaseState.PURCHASED) return false;
        if (!p.isAcknowledged()) // 3일 안에 확인하지 않으면 Play가 자동 환불한다
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(), res -> { });
        return true;
    }

    private void changed() { act.runOnUiThread(cb::onChanged); }
}
