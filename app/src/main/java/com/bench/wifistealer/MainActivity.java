package com.bench.wifistealer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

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
        ws.setAllowContentAccess(true);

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
        ActivityCompat.requestPermissions(this, perms, PERM_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // permissões concedidas — WebView já faz o scan quando o botão é pressionado
    }

    // ─── Bridge exposta ao JS ─────────────────────────────────────────────────

    class AndroidBridge {

        /**
         * Retorna JSON com redes WiFi visíveis + senhas salvas (root necessário
         * para senhas; sem root retorna "__root__" como marcador).
         */
        @JavascriptInterface
        public String getRedesWifi() {
            try {
                WifiManager wm = (WifiManager) getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);
                if (wm == null) return "[]";

                // mapa ssid/bssid → senha das redes salvas
                Map<String, String> salvas = getSalvas(wm);

                JSONArray arr = new JSONArray();

                // scan results (redes visíveis)
                List<ScanResult> results = wm.getScanResults();
                for (ScanResult sr : results) {
                    JSONObject obj = new JSONObject();
                    String ssid = sr.SSID.isEmpty() ? "" : sr.SSID;
                    obj.put("ssid",     ssid);
                    obj.put("bssid",    sr.BSSID.toUpperCase());
                    obj.put("nivel",    sr.level);
                    obj.put("security", detectarSecurity(sr.capabilities));

                    String senha = salvas.get(ssid.toLowerCase());
                    obj.put("senha", senha != null ? senha : JSONObject.NULL);
                    arr.put(obj);
                }

                // redes salvas que podem não estar visíveis agora
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @SuppressLint("MissingPermission")
                    List<WifiConfiguration> configs = wm.getConfiguredNetworks();
                    if (configs != null) {
                        for (WifiConfiguration cfg : configs) {
                            String ssid = strip(cfg.SSID);
                            boolean jaExiste = false;
                            for (int i = 0; i < arr.length(); i++) {
                                if (ssid.equalsIgnoreCase(arr.getJSONObject(i).optString("ssid"))) {
                                    jaExiste = true;
                                    break;
                                }
                            }
                            if (!jaExiste) {
                                JSONObject obj = new JSONObject();
                                obj.put("ssid",     ssid);
                                obj.put("bssid",    cfg.BSSID != null ? cfg.BSSID.toUpperCase() : "00:00:00:00:00:00");
                                obj.put("nivel",    -99);
                                obj.put("security", "Salva");
                                String senha = salvas.get(ssid.toLowerCase());
                                obj.put("senha", senha != null ? senha : JSONObject.NULL);
                                arr.put(obj);
                            }
                        }
                    }
                }

                return arr.toString();
            } catch (Exception e) {
                return "[]";
            }
        }

        @JavascriptInterface
        public void copiarTexto(String texto) {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("senha_wifi", texto));
            }
        }
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────

    /**
     * Lê senhas do WifiConfigStore.xml — requer root.
     * Sem root tenta via reflection (Android < 9) e marca "__root__" se falhar.
     */
    @SuppressLint({"MissingPermission", "NewApi"})
    private Map<String, String> getSalvas(WifiManager wm) {
        Map<String, String> map = new HashMap<>();

        // Tentativa 1: leitura direta do XML (root)
        String[] caminhos = {
            "/data/misc/wifi/WifiConfigStore.xml",
            "/data/wifi/WifiConfigStore.xml",
            "/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml"
        };
        for (String caminho : caminhos) {
            File f = new File(caminho);
            if (f.exists() && f.canRead()) {
                try {
                    String xml = lerArquivo(f);
                    parseXmlSenhas(xml, map);
                    if (!map.isEmpty()) return map;
                } catch (Exception ignored) {}
            }
        }

        // Tentativa 2: via getConfiguredNetworks() reflection (< Android 10)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                List<WifiConfiguration> configs = wm.getConfiguredNetworks();
                if (configs != null) {
                    for (WifiConfiguration cfg : configs) {
                        String ssid = strip(cfg.SSID);
                        // preSharedKey existe mas pode ser "*" sem root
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

    /** Parse ingênuo de WifiConfigStore.xml para extrair SSID + PreSharedKey */
    private void parseXmlSenhas(String xml, Map<String, String> map) {
        // blocos de rede ficam entre <WifiConfiguration> tags
        String[] blocos = xml.split("</WifiConfiguration>");
        for (String bloco : blocos) {
            String ssid  = extrairXmlValue(bloco, "SSID");
            String senha = extrairXmlValue(bloco, "PreSharedKey");
            if (ssid != null && !ssid.isEmpty()) {
                ssid = strip(ssid);
                map.put(ssid.toLowerCase(), senha != null ? strip(senha) : null);
            }
        }
    }

    private String extrairXmlValue(String bloco, String campo) {
        // <string name="CAMPO">valor</string>
        String tag = "name=\"" + campo + "\">";
        int idx = bloco.indexOf(tag);
        if (idx < 0) return null;
        int start = idx + tag.length();
        int end   = bloco.indexOf("</", start);
        if (end < 0) return null;
        return bloco.substring(start, end).trim();
    }

    private String lerArquivo(File f) throws Exception {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new FileReader(f));
        String line;
        while ((line = br.readLine()) != null) sb.append(line).append('\n');
        br.close();
        return sb.toString();
    }

    private String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("^\"|\"$", "").trim();
    }

    private String detectarSecurity(String cap) {
        if (cap == null || cap.isEmpty()) return "Aberta";
        if (cap.contains("WPA3"))  return "WPA3";
        if (cap.contains("WPA2"))  return "WPA2";
        if (cap.contains("WPA"))   return "WPA";
        if (cap.contains("WEP"))   return "WEP";
        return "Aberta";
    }
}
