# NFC Card Emulator

Vlastní NFC aplikace pro Android — čtení, ukládání a HCE emulace Mifare karet.  
Inspirováno aplikací **Card Emulator Pro**, ale **bez potřeby Magisk modulu nebo Xposed**.

![License](https://img.shields.io/badge/license-MIT-green)
![Platform](https://img.shields.io/badge/platform-Android_9+-blue)
![API](https://img.shields.io/badge/minSdk-19-green)
![Target](https://img.shields.io/badge/targetSdk-29-blue)

---

## ✨ Funkce

| Funkce | Status |
|--------|--------|
| 📖 **Čtení NFC karet** (Mifare Classic, Ultralight, NDEF, ISO-DEP) | ✅ |
| 💾 **Ukládání karet do SQLite** s možností pojmenování | ✅ |
| ▶️ **HCE emulace** — appka se chová jako karta (Host-based Card Emulation) | ✅ |
| 🔍 **Aktivovat čtení** — tlačítko pro zapnutí/vypnutí NFC dispatche | ✅ |
| 📡 **Aktivovat emulaci** — výběr uložené karty a spuštění emulace | ✅ |
| 🔓 **Detekce CUID** — rozpoznání přepisovatelných karet (CUID, FUID, UFUID) | ✅ |
| 📋 **Klonování UID** — dialog pro zápis UID na CUID kartu | ✅ |
| 🔒 **Čtení na zamčené obrazovce** — s auto-uložením a notifikací | ✅ |
| 🎨 **Material Design UI** — modrá hlavička, bílé karty, přehledné ovládání | ✅ |
| 🔇 **Tichý režim** — notifikace bez zvuku na zamčené obrazovce | ✅ |

---

## 📱 Screenshoty

*(doplň vlastní)*

---

## 🛠️ Sestavení

Aplikace se dá kompletně sestavit **přímo na telefonu** v Termuxu.

### Požadavky
- Android 9+ (API 28+ ideálně, minimálně API 19)
- NFC hardware
- Termux s nainstalovanými nástroji

### Build

```bash
cd ~/NfcCardApp
./build.sh
```

Build script dělá:
1. AAPT — kompilace resources
2. javac / ecj — kompilace Javy
3. D8 (R8) — konverze .class → .dex
4. Zipalign + jarsigner — podpis APK

### Instalace

```bash
# Přes ADB
adb push build/NfcCardApp.apk /data/local/tmp/
adb shell su -c 'pm install -r -i com.android.vending /data/local/tmp/NfcCardApp.apk'

# Nebo zkopíruj na SD kartu a otevři v souborovém manažeru
cp build/NfcCardApp.apk /sdcard/Download/
```

---

## 📖 Jak používat

### 1. Čtení karty
```
Otevři appku → 🔍 Aktivovat čtení → Přilož kartu k telefonu
```
Zobrazí se detail: UID, ATQA, SAK, technologie, velikost, NDEF zpráva.

### 2. Uložení karty
```
Po přečtení → 💾 Uložit → pojmenuj → hotovo
```

### 3. Emulace karty
```
📡 Aktivovat emulaci → vyber kartu → appka se chová jako ta karta
```

### 4. Čtení na zamčené obrazovce
```
🔒 Čtení na zamčené → zamkni telefon → přilož kartu
→ automaticky se uloží a začne emulovat
```

### 5. CUID karty (přepisovatelné UID)
```
Po přečtení CUID karty → 📋 Klonovat UID → zadej cílové UID
→ připraví data pro zápis na prázdnou CUID kartu
```

---

## 🏗️ Struktura projektu

```
NfcCardApp/
├── AndroidManifest.xml
├── build.sh                    # Build script
├── res/
│   ├── drawable/               # Tlačítka, stavové ikony
│   ├── layout/                 # UI layouty
│   ├── values/                 # Stringy, styly
│   └── xml/                    # NFC tech filter, APDU service
├── src/com/nfccard/app/
│   ├── App.java                # Application třída
│   ├── Card.java               # Datový model karty
│   ├── CardDatabase.java       # SQLite databáze
│   ├── CardEmulatorService.java # HCE služba (emulace)
│   ├── LockScreenReaderService.java # Služba pro zamčenou obrazovku
│   ├── MainActivity.java       # Hlavní aktivita
│   └── NfcReader.java          # Helper pro čtení NFC
└── libs/                       # Android SDK framework
```

---

## 🔧 Technické detaily

### HCE emulace
- AID: `F0010203040506`
- Podporuje: GET UID, Mifare Classic Read, Read Binary, UPDATE BINARY
- APDU routing přes `HostApduService`

### NFC tech filter
- Pokrývá všechny běžné technologie: NfcA, NfcB, NfcF, NfcV, IsoDep, Mifare Classic, Mifare Ultralight, NDEF
- Každá technologie ve vlastním `<tech-list>` (AND skupina), více tech-listů = OR

### Detekce CUID
- Podle ATQA a SAK hodnot:
  - CUID: SAK=0x08, ATQA=0x0004 nebo 0x0002
  - FUID: SAK=0x18, ATQA=0x0002
  - Další varianty: SAK=0x08, ATQA=0x0044

### Zamčená obrazovka
- API 27+: `setShowWhenLocked(true)` + `setTurnScreenOn(true)`
- Foreground služba s notifikací (minimální priorita, bez zvuku)
- Auto-uložení + auto-emulace po detekci karty

---

## 📜 License

MIT — volně k použití, úpravám i šíření.

---

## 🙏 Poděkování

- [Card Emulator Pro](https://play.google.com/store/apps/details?id=com.yuanwofei.cardemulator.pro) — inspirace
- [Android NFC Guide](https://developer.android.com/guide/topics/connectivity/nfc/)
- [Termux](https://termux.dev/) — build prostředí na telefonu