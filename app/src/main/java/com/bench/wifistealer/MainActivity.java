package com.bench.wifistealer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private LinearLayout listaLayout;
    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0d0d0d"));
        root.setPadding(32, 48, 32, 32);

        TextView titulo = new TextView(this);
        titulo.setText("WiFi SCANNER");
        titulo.setTextColor(Color.parseColor("#00ff88"));
        titulo.setTextSize(22);
        titulo.setPadding(0, 0, 0, 8);
        root.addView(titulo);

        Button btnScan = new Button(this);
        btnScan.setText("ESCANEAR REDES");
        btnScan.setBackgroundColor(Color.parseColor("#00ff88"));
        btnScan.setTextColor(Color.BLACK);
        root.addView(btnScan);

        statusView = new TextView(this);
        statusView.setTextColor(Color.parseColor("#888888"));
        statusView.setTextSize(12);
        statusView.setPadding(0, 12, 0, 12);
        root.addView(statusView);

        ScrollView scroll = new ScrollView(this);
        listaLayout = new LinearLayout(this);
        listaLayout.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listaLayout);
        root.addView(scroll);

        setContentView(root);

        btnScan.setOnClickListener(v -> escanear());

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_WIFI_STATE,
                Manifest.permission.CHANGE_WIFI_STATE
            }, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
    }

    @SuppressLint("MissingPermission")
    private void escanear() {
        statusView.setText("Escaneando...");
        listaLayout.removeAllViews();
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) { statusView.setText("WiFi indisponivel"); return; }

            // lê senhas via root
            Map<String, String> salvas = getSalvasRoot();
            if (salvas.isEmpty()) salvas = getSalvasApi(wm);

            List<ScanResult> results = wm.getScanResults();
            if (results == null || results.isEmpty()) {
                statusView.setText("Nenhuma rede. Ligue WiFi e localizacao.");
                return;
            }
            int comSenha = 0;
            for (Map.Entry<String, String> e : salvas.entrySet()) {
                if (e.getValue() != null && !e.getValue().equals("__root__")) comSenha++;
            }
            statusView.setText("Encontradas: " + results.size() + " redes | Senhas: " + comSenha);
            for (ScanResult sr : results) {
                adicionarCard(sr.SSID, sr.BSSID, sr.level, sr.capabilities, salvas.get(sr.SSID.toLowerCase()));
            }
        } catch (Exception e) {
            statusView.setText("Erro: " + e.getMessage());
        }
    }

    private Map<String, String> getSalvasRoot() {
        Map<String, String> map = new HashMap<>();
        String[] caminhos = {
            "/data/misc/wifi/WifiConfigStore.xml",
            "/data/wifi/WifiConfigStore.xml",
            "/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml"
        };
        for (String caminho : caminhos) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "cat " + caminho});
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
                br.close();
                p.waitFor();
                String xml = sb.toString();
                if (!xml.isEmpty()) {
                    parseXml(xml, map);
                    if (!map.isEmpty()) break;
                }
            } catch (Exception ignored) {}
        }
        return map;
    }

    private void parseXml(String xml, Map<String, String> map) {
        String[] blocos = xml.split("</NetworkList>|</WifiConfiguration>");
        for (String bloco : blocos) {
            String ssid  = extrairValor(bloco, "SSID");
            String senha = extrairValor(bloco, "PreSharedKey");
            if (ssid != null && !ssid.isEmpty()) {
                map.put(strip(ssid).toLowerCase(), senha != null ? strip(senha) : null);
            }
        }
    }

    private String extrairValor(String bloco, String campo) {
        String tag = "name=\"" + campo + "\">";
        int idx = bloco.indexOf(tag);
        if (idx < 0) return null;
        int start = idx + tag.length();
        int end = bloco.indexOf("</", start);
        if (end < 0) return null;
        return bloco.substring(start, end).trim();
    }

    @SuppressLint("MissingPermission")
    private Map<String, String> getSalvasApi(WifiManager wm) {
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

    private void adicionarCard(String ssid, String bssid, int nivel, String cap, String senha) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.parseColor("#1a1a1a"));
        card.setPadding(24, 20, 24, 20);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, 12);
        card.setLayoutParams(lp);

        TextView nome = new TextView(this);
        nome.setText(ssid.isEmpty() ? "(oculta)" : ssid);
        nome.setTextColor(Color.WHITE);
        nome.setTextSize(16);
        card.addView(nome);

        TextView mac = new TextView(this);
        mac.setText(bssid.toUpperCase() + "  " + nivel + "dBm  " + detectarSecurity(cap));
        mac.setTextColor(Color.parseColor("#888888"));
        mac.setTextSize(11);
        card.addView(mac);

        if (senha != null && !senha.equals("__root__")) {
            TextView sv = new TextView(this);
            sv.setText("Senha: " + senha);
            sv.setTextColor(Color.parseColor("#00ff88"));
            sv.setTextSize(14);
            sv.setPadding(0, 8, 0, 0);
            sv.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("senha", senha));
                Toast.makeText(this, "Copiado!", Toast.LENGTH_SHORT).show();
            });
            card.addView(sv);
        } else if ("__root__".equals(senha)) {
            TextView rv = new TextView(this);
            rv.setText("necessita root");
            rv.setTextColor(Color.parseColor("#444444"));
            rv.setTextSize(12);
            card.addView(rv);
        }

        listaLayout.addView(card);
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
