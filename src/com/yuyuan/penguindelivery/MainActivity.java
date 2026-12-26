package com.yuyuan.penguindelivery;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String START_URL =
        "file:///android_asset/index.html";

    // Android WebView has no window.speechSynthesis, so vocab pronunciation
    // buttons that rely on it would silently do nothing. This shim forwards
    // utterances to the phone's built-in TextToSpeech engine instead.
    private static final String TTS_SHIM =
        "(function(){"
        + "if(window.speechSynthesis&&window.SpeechSynthesisUtterance)return;"
        + "window.SpeechSynthesisUtterance=function(t){this.text=t||'';this.lang='ja-JP';"
        + "this.rate=1;this.pitch=1;this.volume=1;this.voice=null;this.onend=null;this.onerror=null;this.onstart=null;};"
        + "window.speechSynthesis={speaking:false,pending:false,paused:false,onvoiceschanged:null,"
        + "speak:function(u){try{if(u.onstart)u.onstart();"
        + "AndroidTTS.speak(String(u.text||''),String(u.lang||'ja-JP'),Number(u.rate||1),Number(u.pitch||1));"
        + "if(u.onend){var ms=Math.max(400,String(u.text||'').length*95/Math.max(0.1,Number(u.rate||1)));"
        + "setTimeout(function(){try{u.onend();}catch(e){}},ms);}}"
        + "catch(e){if(u.onerror)u.onerror(e);}},"
        + "cancel:function(){try{AndroidTTS.cancel();}catch(e){}},"
        + "pause:function(){},resume:function(){},"
        + "getVoices:function(){return[{name:'Android TTS',lang:'ja-JP',default:true,localService:true,voiceURI:'android'}];},"
        + "addEventListener:function(){},removeEventListener:function(){}};"
        + "})();";

    private WebView webView;
    private ProgressBar progress;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    public class TtsBridge {
        @JavascriptInterface
        public void speak(final String text, final String lang, final float rate, final float pitch) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (tts == null || !ttsReady || text == null || text.trim().isEmpty()) return;
                    Locale locale = Locale.JAPAN;
                    if (lang != null && !lang.isEmpty()) {
                        Locale parsed = Locale.forLanguageTag(lang.replace('_', '-'));
                        if (parsed != null && !parsed.getLanguage().isEmpty()) locale = parsed;
                    }
                    int result = tts.setLanguage(locale);
                    if (result == TextToSpeech.LANG_MISSING_DATA
                            || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts.setLanguage(Locale.JAPAN);
                    }
                    tts.setSpeechRate(Math.max(0.1f, Math.min(3.0f, rate)));
                    tts.setPitch(Math.max(0.1f, Math.min(2.0f, pitch)));
                    tts.speak(text, TextToSpeech.QUEUE_ADD, null, "utterance");
                }
            });
        }

        @JavascriptInterface
        public void cancel() {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (tts != null) tts.stop();
                }
            });
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override public void onInit(int status) {
                ttsReady = (status == TextToSpeech.SUCCESS);
                if (ttsReady) tts.setLanguage(Locale.JAPAN);
            }
        });

        FrameLayout root = new FrameLayout(this);
        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 6);
        root.addView(progress, lp);
        setContentView(root);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new TtsBridge(), "AndroidTTS");

        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme)) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) { }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                view.evaluateJavascript(TTS_SHIM, null);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(TTS_SHIM, null);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                if (request.isForMainFrame()) {
                    Toast.makeText(MainActivity.this,
                        "載入失敗，請重新開啟 App", Toast.LENGTH_LONG).show();
                }
            }
        });

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
