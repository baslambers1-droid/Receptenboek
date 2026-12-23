package nl.bas.receptenboek;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Opens a page in an invisible WebView, like a real browser would (same cookies as the
 * Instagram login), and reads what ended up on the screen. Slower than a plain download, but
 * it still works when Instagram refuses the plain requests the app makes first.
 */
class HeadlessBrowser {
    private static final String READ_JS =
        "(function(){function m(p){var e=document.querySelector('meta[property=\"'+p+'\"],meta[name=\"'+p+'\"]');return e?e.getAttribute('content'):null}" +
        "function t(s){var e=document.querySelector(s);return e?(e.innerText||'').trim():null}" +
        "var v=document.querySelector('video');var img=document.querySelector('.EmbeddedMediaImage,article img');" +
        "return JSON.stringify({caption:t('.Caption')||t('article h1')||t('main h1')," +
        "desc:m('og:description')||m('description'),image:m('og:image')||(img?img.src:null)," +
        "video:m('og:video')||(v&&v.src&&v.src.indexOf('http')==0?v.src:null)," +
        "author:t('.UsernameText')||t('header a[role=link]'),title:document.title||''})})()";

    /** Returns the fields read from the page, or null when it did not load in time. Never call on the main thread. */
    static JSONObject read(final Context ctx, final String url, final long timeoutMs) {
        final Handler main = new Handler(Looper.getMainLooper());
        final CountDownLatch done = new CountDownLatch(1);
        final String[] out = new String[1];
        final WebView[] holder = new WebView[1];
        main.post(new Runnable() {
            @Override public void run() {
                try {
                    final WebView w = new WebView(ctx);
                    holder[0] = w;
                    w.getSettings().setJavaScriptEnabled(true);
                    w.getSettings().setDomStorageEnabled(true);
                    w.getSettings().setBlockNetworkImage(true);
                    w.getSettings().setMediaPlaybackRequiresUserGesture(true);
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
                    w.setWebViewClient(new WebViewClient() {
                        boolean scheduled;
                        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                            String s = r.getUrl().getScheme();
                            return !"http".equals(s) && !"https".equals(s); // no jumps into other apps
                        }
                        @Override public void onPageFinished(final WebView v, String u) {
                            if (scheduled) return;
                            scheduled = true;
                            // Instagram fills the page with JavaScript after "load": give it a moment.
                            main.postDelayed(new Runnable() {
                                @Override public void run() {
                                    v.evaluateJavascript(READ_JS, new ValueCallback<String>() {
                                        @Override public void onReceiveValue(String value) {
                                            out[0] = value;
                                            done.countDown();
                                        }
                                    });
                                }
                            }, 3000);
                        }
                    });
                    w.loadUrl(url);
                } catch (Throwable e) {
                    done.countDown();
                }
            }
        });
        try { done.await(timeoutMs, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
        main.post(new Runnable() {
            @Override public void run() {
                if (holder[0] != null) { holder[0].stopLoading(); holder[0].destroy(); }
            }
        });
        try {
            if (out[0] == null || "null".equals(out[0])) return null;
            // evaluateJavascript hands back a JSON string literal that contains our JSON text.
            String json = new org.json.JSONArray("[" + out[0] + "]").getString(0);
            return new JSONObject(json);
        } catch (Exception e) {
            return null;
        }
    }
}
