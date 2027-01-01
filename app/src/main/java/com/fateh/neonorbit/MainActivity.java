package com.fateh.neonorbit;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import com.adivery.sdk.Adivery;
import com.adivery.sdk.AdiveryListener;
import ir.myket.billingclient.IabHelper;
import ir.myket.billingclient.util.IabResult;
import ir.myket.billingclient.util.Purchase;
import androidx.annotation.NonNull;

public class MainActivity extends Activity {
    private WebView webView;
    private boolean rewardPending = false;
    private IabHelper payHelper;
    private static final String MYKET_RSA_KEY = BuildConfig.IAB_PUBLIC_KEY;
    private static final int PAY_REQ = 1001;
    private static final String APP_KEY = "db550428-c40c-415e-b60f-d5a8976c85aa";
    private static final String REWARDED_PLACEMENT = "9bb5ad8e-ce27-4915-a35b-2275c22402db";

    private void eval(String js) {
        if (webView != null) runOnUiThread(() -> webView.evaluateJavascript(js, null));
    }
    public class PayBridge {
        @JavascriptInterface public void buy(final String sku) {
            runOnUiThread(() -> {
                if (MYKET_RSA_KEY == null || MYKET_RSA_KEY.startsWith("PUT_YOUR")) { eval("window.__onPurchase && window.__onPurchase('" + sku + "',false)"); return; }
                if (payHelper == null) {
                    payHelper = new IabHelper(MainActivity.this, MYKET_RSA_KEY);
                    payHelper.enableDebugLogging(false);
                    payHelper.startSetup(result -> {
                        if (result.isSuccess()) launchBuy(sku);
                        else eval("window.__onPurchase && window.__onPurchase('" + sku + "',false)");
                    });
                } else launchBuy(sku);
            });
        }
    }
    private void launchBuy(String sku) {
        try {
            payHelper.launchPurchaseFlow(MainActivity.this, sku, PAY_REQ, (result, info) -> {
                if (result.isSuccess() && info != null) {
                    final String soldSku = info.getSku();
                    payHelper.consumeAsync(info, (purchase, consumeResult) ->
                        eval("window.__onPurchase && window.__onPurchase('" + soldSku + "'," + consumeResult.isSuccess() + ")"));
                } else {
                    eval("window.__onPurchase && window.__onPurchase('" + sku + "',false)");
                }
            }, "");
        } catch (Throwable t) { eval("window.__onPurchase && window.__onPurchase('" + sku + "',false)"); }
    }
    public class AdsBridge {
        @JavascriptInterface public void showRewarded() {
            if (REWARDED_PLACEMENT == null || REWARDED_PLACEMENT.isEmpty()) { eval("window.__onAdNotReady && window.__onAdNotReady()"); return; }
            runOnUiThread(() -> {
                if (Adivery.isLoaded(REWARDED_PLACEMENT)) { rewardPending = false; Adivery.showAd(REWARDED_PLACEMENT); }
                else { rewardPending = true; Adivery.prepareRewardedAd(MainActivity.this, REWARDED_PLACEMENT); eval("window.__onAdLoading && window.__onAdLoading()"); }
            });
        }
    }
    public class BackBridge {
        @JavascriptInterface public void exitApp() { runOnUiThread(() -> finish()); }
    }
    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try { Adivery.configure(getApplication(), APP_KEY); } catch (Throwable ignored) {}
        webView = new WebView(this);
        webView.setWebViewClient(new WebViewClient());
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
        webView.addJavascriptInterface(new AdsBridge(), "AndroidAds");
        webView.addJavascriptInterface(new PayBridge(), "AndroidPay");
        webView.addJavascriptInterface(new BackBridge(), "AndroidBack");
        webView.loadUrl("file:///android_asset/index.html");
        setContentView(webView);
        if (!REWARDED_PLACEMENT.isEmpty()) {
            AdiveryListener listener = new AdiveryListener() {
                @Override public void onRewardedAdClosed(@NonNull String placementId, boolean isRewarded) {
                    eval("window.__onAdReward && window.__onAdReward(" + isRewarded + ")");
                }
                @Override public void onRewardedAdLoaded(@NonNull String placementId) {
                    if (rewardPending) { rewardPending = false; runOnUiThread(() -> Adivery.showAd(REWARDED_PLACEMENT)); }
                }
            };
            Adivery.addPlacementListener(REWARDED_PLACEMENT, listener);
            try { Adivery.prepareRewardedAd(this, REWARDED_PLACEMENT); } catch (Throwable ignored) {}
        }
    }
    @Override public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript("(window.__onAndroidBack?window.__onAndroidBack():'exit')", value -> {
                if (!"true".equals(value)) finish();
            });
        } else super.onBackPressed();
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (payHelper != null) payHelper.handleActivityResult(requestCode, resultCode, data);
    }
    @Override protected void onDestroy() {
        if (payHelper != null) { try { payHelper.dispose(); } catch (Throwable ignored) {} payHelper = null; }
        super.onDestroy();
    }
}
