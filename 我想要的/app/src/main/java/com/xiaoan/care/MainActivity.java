package com.xiaoan.care;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.Locale;

/**
 * WebView 壳 + 系统 TTS 桥。
 *
 * 页面里原来的 window.speechSynthesis 在 Android WebView 中不存在，
 * 所以页面加载完成后注入一段 shim，把它替换成"转发给 Android TextToSpeech"的实现，
 * 页面代码一行都不用改，语音播报/告警播报就能真的出声。
 */
public class MainActivity extends Activity {

    private static final String PAGE = "file:///android_asset/index.html";
    private static final int BG = 0xFFF7F4EE;

    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private volatile boolean chineseOk = false;
    private String pendingText = null;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window win = getWindow();
        win.setStatusBarColor(BG);
        win.setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            win.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        initTts();

        web = new WebView(this);
        web.setBackgroundColor(BG);
        web.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);

        web.addJavascriptInterface(new TtsBridge(), "AndroidTTS");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(TTS_SHIM, null);
            }
        });

        web.loadUrl(PAGE);
        setContentView(web);
    }

    /** 初始化系统 TTS：优先中文，没有中文包则退回系统默认语言。 */
    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || tts == null) {
                ttsReady = false;
                return;
            }
            int r = tts.setLanguage(Locale.CHINA);
            chineseOk = !(r == TextToSpeech.LANG_MISSING_DATA
                    || r == TextToSpeech.LANG_NOT_SUPPORTED);
            if (!chineseOk) {
                tts.setLanguage(Locale.getDefault());
            }
            tts.setSpeechRate(0.95f);
            tts.setPitch(1.05f);
            ttsReady = true;

            String waiting;
            synchronized (MainActivity.this) {
                waiting = pendingText;
                pendingText = null;
            }
            if (waiting != null) {
                speakNow(waiting);
            }
        });
    }

    private void speakNow(String text) {
        if (tts == null || !ttsReady || text == null || text.trim().isEmpty()) return;
        try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "xiaoan");
        } catch (Throwable ignored) {
            // 某些机型 TTS 引擎异常时不让页面崩
        }
    }

    /** 暴露给网页的接口：window.AndroidTTS.speak("...") */
    private class TtsBridge {

        @JavascriptInterface
        public void speak(String text) {
            if (!ttsReady) {
                // 引擎还没初始化好，先记下最后一句话，就绪后再读
                synchronized (MainActivity.this) {
                    pendingText = text;
                }
                return;
            }
            speakNow(text);
        }

        @JavascriptInterface
        public void stop() {
            if (tts != null) {
                try { tts.stop(); } catch (Throwable ignored) {}
            }
        }

        @JavascriptInterface
        public boolean ready() {
            return ttsReady;
        }

        @JavascriptInterface
        public boolean chinese() {
            return chineseOk;
        }
    }

    /** 用原生实现替换页面的 speechSynthesis / SpeechSynthesisUtterance。 */
    private static final String TTS_SHIM =
            "(function(){"
            + "if(window.__ttsShim){return;}window.__ttsShim=2;"
            + "if(!window.AndroidTTS){return;}"
            + "function U(t){this.text=t||'';this.lang='zh-CN';this.rate=1;this.pitch=1;"
            + "this.volume=1;this.onend=null;this.onerror=null;}"
            + "window.SpeechSynthesisUtterance=window.SpeechSynthesisUtterance||U;"
            + "var s={speaking:false,pending:false,paused:false,onvoiceschanged:null,"
            + "speak:function(u){var t='';"
            + "try{t=(u&&u.text)?u.text:String(u||'');}catch(e){}"
            + "if(t){try{AndroidTTS.speak(t);}catch(e){}}},"
            + "cancel:function(){try{AndroidTTS.stop();}catch(e){}},"
            + "pause:function(){},resume:function(){},"
            + "getVoices:function(){return[];},"
            + "addEventListener:function(){},removeEventListener:function(){}};"
            + "try{Object.defineProperty(window,'speechSynthesis',"
            + "{value:s,configurable:true,writable:true});}"
            + "catch(e1){try{delete window.speechSynthesis;}catch(e2){}"
            + "try{window.speechSynthesis=s;}catch(e3){}}"
            + "})();";

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onPause() {
        if (tts != null) {
            try { tts.stop(); } catch (Throwable ignored) {}
        }
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try { tts.stop(); tts.shutdown(); } catch (Throwable ignored) {}
            tts = null;
        }
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
