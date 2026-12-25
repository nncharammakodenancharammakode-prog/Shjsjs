package com.liquidglass.os;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import android.net.Uri;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> picker;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                try { startActivityForResult(p.createIntent(), 1); }
                catch (Exception e) { picker = null; return false; }
                return true;
            }
        });
        setContentView(web);
        web.requestFocus();
        web.loadUrl("file:///android_asset/index.html");
    }

    class Bridge {
        @JavascriptInterface public String apps() {
            PackageManager pm = getPackageManager();
            JSONArray out = new JSONArray();
            Set<String> seen = new HashSet<>();
            seen.add(getPackageName());
            for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
                for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                    String pkg = r.activityInfo.packageName;
                    if (!seen.add(pkg)) continue;
                    try {
                        out.put(new JSONObject().put("n", r.loadLabel(pm).toString())
                                .put("p", pkg).put("i", icon(r.loadIcon(pm))));
                    } catch (Exception ignored) { }
                }
            }
            return out.toString();
        }

        @JavascriptInterface public void open(String pkg) {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            start(i);
        }

        // Dock order: YouTube, Music, Games, Browser, Play Store
        @JavascriptInterface public void dock(int k) {
            PackageManager pm = getPackageManager();
            if (k == 0) {
                boolean tv = pm.getLaunchIntentForPackage("com.google.android.youtube") == null;
                open(tv ? "com.google.android.youtube.tv" : "com.google.android.youtube");
            } else if (k == 1) start(main(Intent.CATEGORY_APP_MUSIC));
            else if (k == 2) start(main("android.intent.category.APP_GAMES"));
            else if (k == 3) start(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")));
            else open("com.android.vending");
        }

        // Tile order matches the quick settings panel
        @JavascriptInterface public void settings(int k) {
            String[] a = {Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS,
                    Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS,
                    Settings.ACTION_ACCESSIBILITY_SETTINGS, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS};
            if (k >= 0 && k < a.length) start(new Intent(a[k]));
        }
    }

    private Intent main(String category) {
        return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category);
    }

    private void start(final Intent i) {
        runOnUiThread(() -> {
            try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
            catch (Exception e) { Toast.makeText(this, "Not available on this device", Toast.LENGTH_SHORT).show(); }
        });
    }

    private String icon(Drawable d) {
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 96, 96);
        d.draw(new Canvas(b));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        if (req == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            picker = null;
        }
    }

    // TV remote: OK acts as Enter
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER)
            return super.dispatchKeyEvent(new KeyEvent(e.getAction(), KeyEvent.KEYCODE_ENTER));
        return super.dispatchKeyEvent(e);
    }

    // Back acts as Esc inside the launcher
    @Override public void onBackPressed() {
        web.evaluateJavascript("document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}))", null);
    }
}
