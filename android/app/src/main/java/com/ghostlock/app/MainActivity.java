package com.ghostlock.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Base64;
import android.graphics.Color;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import androidx.webkit.WebViewAssetLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Thin WebView host. Dioxus/WASM owns UI; Rust owns privileged execution. */
public class MainActivity extends Activity {
    private static final Set<String> PROTECTED = new HashSet<>();
    static {
        Collections.addAll(PROTECTED, "android", "com.android.systemui", "com.android.settings",
                "com.android.phone", "com.android.contacts", "com.android.mms",
                "com.android.providers.contacts", "com.android.providers.calendar",
                "com.android.providers.media", "com.android.providers.downloads",
                "com.android.providers.blockednumber", "com.android.bluetooth",
                "com.android.nfc", "com.android.wifi", "com.android.networkstack",
                "com.android.camera", "com.google.android.contacts", "com.android.stk",
                "com.google.android.dialer", "com.google.android.messaging",
                "com.google.android.calendar", "com.android.providers.downloads.ui",
                "com.google.android.googlequicksearchbox",
                "com.miui.securitycenter", "com.android.permissioncontroller",
                "com.android.packageinstaller", "com.google.android.packageinstaller",
                "com.google.android.gms", "com.android.vending", "com.google.android.gsf",
                "com.miui.home", "android.miui.home.launcher.res", "com.miui.core",
                "com.miui.rom", "com.xiaomi.xmsf", "com.xiaomi.account",
                "com.ghostlock.app", "com.topjohnwu.magisk", "moe.shizuku.privileged.api");
    }

    private WebView web;
    private SharedPreferences prefs;

    static { System.loadLibrary("ghostlock_native"); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("ghostlock", MODE_PRIVATE);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(18, 20, 18));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "GhostLock");
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage message) {
                android.util.Log.i("GhostLockWeb", message.messageLevel() + ": " + message.message()
                        + " @ " + message.lineNumber());
                return true;
            }
        });
        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
        });
        web.loadUrl("https://appassets.androidplatform.net/index.html");
        setContentView(web);
    }

    public final class Bridge {
        @JavascriptInterface
        public String start(String script) { return nativeStart(script); }

        @JavascriptInterface
        public String poll(String job) { return nativePoll(job); }

        @JavascriptInterface
        public String list_packages() { return listPackagesNative(); }

        @JavascriptInterface
        public void removed(String pkg) {
            Set<String> values = new HashSet<>(prefs.getStringSet("removed", Collections.emptySet()));
            values.add(pkg);
            prefs.edit().putStringSet("removed", values).apply();
        }

        @JavascriptInterface
        public void restored(String pkg) {
            Set<String> values = new HashSet<>(prefs.getStringSet("removed", Collections.emptySet()));
            values.remove(pkg);
            prefs.edit().putStringSet("removed", values).apply();
        }
    }

    private String listPackagesNative() {
        JSONArray result = new JSONArray();
        try {
            PackageManager manager = getPackageManager();
            List<PackageInfo> installed = manager.getInstalledPackages(0);
            Set<String> missing = new HashSet<>(prefs.getStringSet("removed", Collections.emptySet()));
            JSONObject cache = new JSONObject();
            try {
                cache = new JSONObject(prefs.getString("package_cache", "{}"));
            } catch (Exception ignored) { }
            for (PackageInfo info : installed) {
                String name = info.packageName;
                boolean system = (info.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (!system || manager.getLaunchIntentForPackage(name) == null) continue;
                String label = manager.getApplicationLabel(info.applicationInfo).toString();
                String icon = iconUri(manager.getApplicationIcon(info.applicationInfo));
                try {
                    JSONObject metadata = new JSONObject();
                    metadata.put("label", label);
                    metadata.put("icon", icon);
                    cache.put(name, metadata);
                } catch (Exception ignored) { }
                JSONObject item = new JSONObject();
                item.put("name", name);
                item.put("label", label);
                item.put("icon", icon);
                item.put("locked", PROTECTED.contains(name));
                item.put("missing", false);
                result.put(item);
                missing.remove(name);
            }
            prefs.edit().putString("package_cache", cache.toString()).apply();
            for (String name : missing) {
                String label = name;
                String icon = "";
                try {
                    JSONObject metadata = cache.optJSONObject(name);
                    if (metadata != null) {
                        label = metadata.optString("label", name);
                        icon = metadata.optString("icon", "");
                    }
                } catch (Exception ignored) { }
                JSONObject item = new JSONObject();
                item.put("name", name);
                item.put("label", label);
                item.put("icon", icon);
                item.put("locked", PROTECTED.contains(name));
                item.put("missing", true);
                result.put(item);
            }
        } catch (Exception e) {
            JSONObject error = new JSONObject();
            try { error.put("name", "error"); error.put("label", e.toString()); error.put("icon", ""); } catch (Exception ignored) { }
            result.put(error);
        }
        return result.toString();
    }

    private String iconUri(Drawable drawable) {
        try {
            int size = 144;
            Bitmap bitmap = drawable instanceof BitmapDrawable
                    ? ((BitmapDrawable) drawable).getBitmap()
                    : Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            if (!(drawable instanceof BitmapDrawable)) {
                drawable.setBounds(0, 0, size, size);
                drawable.draw(new Canvas(bitmap));
            }
            float scale = Math.min(1f, (float) size / Math.max(bitmap.getWidth(), bitmap.getHeight()));
            Bitmap icon = Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, (int) (bitmap.getWidth() * scale)),
                    Math.max(1, (int) (bitmap.getHeight() * scale)), true);
            java.io.ByteArrayOutputStream stream = new java.io.ByteArrayOutputStream();
            icon.compress(Bitmap.CompressFormat.PNG, 100, stream);
            return "data:image/png;base64," + Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private native String nativeStart(String script);
    private native String nativePoll(String job);

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
