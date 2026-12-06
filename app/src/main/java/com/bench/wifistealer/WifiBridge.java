package com.bench.wifistealer;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WifiBridge {
    private final Context ctx;

    public WifiBridge(Context ctx) {
        this.ctx = ctx;
    }

    @JavascriptInterface
    public String getRedesWifi() {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return "[]";
            JSONArray arr = new JSONArray();
            List<ScanResult> results = wm.getScanResults();
            Map<String, String> salvas = getSalvas(wm);
            for (ScanResult sr : results) {
                JSONObject obj = new JSONObject();
                String ssid = sr.SSID;
                obj.put("ssid", ssid);
                obj.put("bssid", sr.BSSID.toUpperCase());
                obj.put("nivel", sr.level);
                obj.put("security", detectarSecurity(sr.capabilities));
                String senha = salvas.get(ssid.toLowerCase());
                obj.put("senha", senha != null ? senha : JSONObject.NULL);
                arr.put(obj);
            }
            return arr.toString();
        } catch (Exception e) {
            return "[]";
        }
    }

    @JavascriptInterface
    public void copiarTexto(String texto) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("wifi", texto));
        } catch (Exception ignored) {}
    }

    @SuppressLint("MissingPermission")
    private Map<String, String> getSalvas(WifiManager wm) {
        Map<String, String> map = new HashMap<>();
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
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
            }
        } catch (Exception ignored) {}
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
