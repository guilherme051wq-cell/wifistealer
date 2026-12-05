# WiFi Scanner APK

Interface WebView em PT-BR. Escaneia redes WiFi visíveis e lê senhas salvas do dispositivo.

## Requisitos

- Android Studio Hedgehog+ (ou SDK CLI tools)  
- JDK 17  
- Android SDK 34  
- Dispositivo/emulador Android 6+ (API 23)

## Build — Android Studio

1. Abrir pasta `wifistealer` como projeto
2. Aguardar sync do Gradle
3. Run > `app` no dispositivo / `Build > Build APK(s)`
4. APK em `app/build/outputs/apk/debug/app-debug.apk`

## Build — Linha de Comando

```bash
# macOS/Linux
./gradlew assembleDebug

# Windows
gradlew.bat assembleDebug
```

APK gerado em `app/build/outputs/apk/debug/`

## Instalar no dispositivo

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Como funciona

| Camada | Função |
|--------|--------|
| `index.html` | UI completa em PT-BR, rodando no WebView |
| `MainActivity.java` | Pede permissões, expõe `AndroidBridge` ao JS |
| `AndroidBridge.getRedesWifi()` | Scan + leitura de senhas → retorna JSON |
| `AndroidBridge.copiarTexto()` | Copia senha para clipboard |

## Senhas — sem root vs com root

| Situação | Resultado |
|----------|-----------|
| Android < 10, sem root | `preSharedKey` pode ser `"*"` → marca `__root__` |
| Android qualquer, COM ROOT | Lê `/data/misc/wifi/WifiConfigStore.xml` direto |
| Rede nova nunca conectada | `null` → "rede nova ou não salva" |

## Permissões exigidas

```
ACCESS_WIFI_STATE
CHANGE_WIFI_STATE  
ACCESS_FINE_LOCATION     ← obrigatório para scan no Android 6+
ACCESS_BACKGROUND_LOCATION
READ_EXTERNAL_STORAGE
```

> `ACCESS_FINE_LOCATION` é required pelo sistema para listar SSIDs — sem ela, `getScanResults()` retorna lista vazia ou SSIDs em branco.
