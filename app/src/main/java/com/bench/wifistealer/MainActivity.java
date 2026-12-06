package com.bench.wifistealer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int PERM_REQUEST = 1001;
    private WebView webView;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        webView = findViewById(R.id.webview);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.loadUrl("file:///android_asset/index.html");
        pedirPermissoes();
    }

    private void pedirPermissoes() {
        String[] perms = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.CHANGE_WIFI_STATE,
            Manifest.permission.ACCESS_NETWORK_STATE
        };
        requestPermissions(perms, PERM_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    class AndroidBridge {
        @JavascriptInterface
        public String getRedesWifi() {
            try {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm == null) return "[]";
                Map<String, String> salvas = getSalvas(wm);
                JSONArray arr = new JSONArray();
                List<ScanResult> results = wm.getScanResults();
                for (ScanResult sr : results) {
                    JSONObject obj = new JSONObject();
                    String ssid = sr.SSID.isEmpty() ? "" : sr.SSID;
                    obj.put("ssid", ssid);
                    obj.put("bssid", sr.BSSID.toUpperCase());
                    obj.put("nivel", sr.level);
                    obj.put("security", detectarSecurity(sr.capabilities));
                    String senha = salvas.get(ssid.toLowerCase());
                    obj.put("senha", senha != null ? senha : JSONObject.NULL);
                    arr.put(obj);
                }
                return arr.toString();
            } catch (Exception e) { return "[]"; }
        }

        @JavascriptInterface
        public void copiarTexto(String texto) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("senha_wifi", texto));
        }
    }

    @SuppressLint("MissingPermission")
    private Map<String, String> getSalvas(WifiManager wm) {
        Map<String, String> map = new HashMap<>();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                List<WifiConfiguration> configs = wm.getConfiguredNetworks();
                if (configs != null) {
                    for (WifiConfiguration cfg : configs) {
                        String ssid = strip(cfg.SSID);
                        if (cfg.preSharedKey != null && !cfg.preSharedKey.equals("*")) {
                            map.put(ssid.toLowerCase(), strip(cfg.preSharedKey));
                        } else if (cfg.preSharedKey != null) {
                            map.put(ssid.toLowerCase(), "__root__");
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        return map;
    }

    private String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("^\"|\"$", "").trim();
    }

    private String detectarSecurity(String cap) {
        if (cap == null || cap.isEmpty()) return "Aberta";
        if (cap.contains("WPA3")) return "WPA3";
        if (cap.contains("WPA2")) return "WPA2";
        if (cap.contains("WPA"))  return "WPA";
        if (cap.contains("WEP"))  return "WEP";
        return "Aberta";
    }
}
