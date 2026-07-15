# pHisda — Conversation Summary (Setup & Decisions)

**Project:** pHisda — Android app + ESP32 auto fish feeder  
**Repo:** https://github.com/kumaru06/autofeederfishapp  
**Last updated:** July 2026  

This file is a portable summary of the important decisions and setup steps from our Cursor chat, so you can read it on any device after cloning the repo.

---

## 1. What We Built

| Layer | Stack |
|-------|--------|
| Android app | Kotlin, Jetpack Compose, MVVM, HiveMQ MQTT 5, DataStore |
| ESP32 firmware | `FishFeederMain.ino` v2.2 (Arduino) + PubSubClient + ArduinoJson |
| Communication | **MQTT** via `broker.hivemq.com:1883` (not same-WiFi HTTP anymore) |
| Distribution | APK sideload (research prototype, not Play Store) |

**Screens:** Connect → Dashboard · Schedule · Monitor · Settings  
**Header:** ESP32 RTC TIME + DATE (sync every ~15s)

---

## 2. Important Design Decisions

1. **MQTT over HTTP** — Phone and ESP32 can be on different networks (WiFi or mobile data). Both need internet + matching **Device ID**.
2. **Device ID must match** — App setting and firmware `MQTT_DEVICE_ID` (default: `phisfda01`).
3. **Original feeder logic preserved** — WiFi/MQTT added without changing core `performFeeding()`, LCD, buttons.
4. **3 schedule slots** — Matches hardware LCD design; saved to ESP32 flash.
5. **Feed duration slider** — Saved on phone only; ESP32 still uses fixed ~7–8 sec feed sequence.
6. **APK, not Play Store** — Faster for thesis/demo; no store review.
7. **Secrets in `.env`** — WiFi password / MQTT config not committed to Git.

---

## 3. MQTT Topics

```
phisfda/<deviceId>/cmd       ← App → ESP32 (commands)
phisfda/<deviceId>/response  ← ESP32 → App (replies)
phisfda/<deviceId>/status    ← ESP32 → Broker (every ~5s)
```

**Commands:** `status` · `feed` · `blower` · `get_schedule` · `set_schedule`

---

## 4. Secrets / `.env` Setup

Sensitive values live in **`.env`** (gitignored). Templates:

- `.env.example`
- `esp32-firmware/FishFeederMain/secrets.h.example`

### On a new PC

```bash
# 1. Clone
git clone https://github.com/kumaru06/autofeederfishapp.git
cd autofeederfishapp

# 2. Create .env from example, then edit WiFi + MQTT values
copy .env.example .env

# 3. Generate ESP32 secrets.h
python scripts/generate_secrets.py
```

**`.env` keys:**

| Key | Used by |
|-----|---------|
| `WIFI_SSID` | ESP32 |
| `WIFI_PASSWORD` | ESP32 |
| `MQTT_BROKER` | ESP32 + Android defaults |
| `MQTT_PORT` | ESP32 + Android defaults |
| `MQTT_TOPIC_PREFIX` | ESP32 + Android |
| `MQTT_DEVICE_ID` | ESP32 + Android |

**Never commit:** `.env`, `secrets.h`, `local.properties`, `app/build/`

---

## 5. Android App Setup

1. Open project in **Android Studio**
2. **Sync Project with Gradle Files**
3. Rebuild / Run on phone (OPPO or other Android)
4. First launch → **Connect** screen:
   - Device ID (e.g. `phisfda01`)
   - Broker: `broker.hivemq.com`
   - Port: `1883`
5. **Test MQTT Connection** → **Save & Continue**

**If Kotlin daemon / build errors:**

- `gradle.properties` has `kotlin.compiler.execution.strategy=in-process`
- Packaging excludes Netty `META-INF` duplicates (HiveMQTT)
- Sync → Clean → Rebuild; if needed: Invalidate Caches → Restart

**APK path (after build):**  
`app/build/outputs/apk/debug/app-debug.apk`

**Icon tip:** Uninstall old app first so OPPO clears icon cache after launcher icon changes.

---

## 6. ESP32 Firmware Setup

1. Open `esp32-firmware/FishFeederMain/FishFeederMain.ino` in Arduino IDE  
   (folder must also contain `secrets.h`)
2. Install libraries:
   - **PubSubClient** (Nick O'Leary)
   - **ArduinoJson** (Benoit Blanchon)
3. Board: **ESP32 Dev Module**
4. After editing `.env`, run `python scripts/generate_secrets.py` again
5. Upload sketch
6. Serial Monitor → confirm WiFi + MQTT connected

**Note:** `AutoFishFeeder.ino` is an older/simpler sketch — main firmware is **FishFeederMain.ino**.

---

## 7. App Features (Quick Map)

| Screen | What it does |
|--------|----------------|
| Connect | Device ID, broker, port, test MQTT, save |
| Dashboard | pH, status, blower toggle, Feed Now, last feed |
| Schedule | 3 slots, HH:MM, countdown, send/reload to ESP32 |
| Monitor | Large pH, line graph (safe band 6.5–8.0), auto-refresh 15s |
| Settings | Edit MQTT settings, feed duration slider, new device |

---

## 8. Common Errors & Fixes

| Problem | Fix |
|---------|-----|
| `PubSubClient.h: No such file` | Install PubSubClient in Arduino Library Manager |
| Black border on app icon | Opaque white-background mipmaps; reinstall APK after uninstall |
| Kotlin “Unknown or invalid session” | Clean/rebuild; in-process Kotlin compiler setting |
| MQTT timeout | Check internet, Device ID match, ESP32 WiFi + Serial MQTT logs |
| Schedule not auto-feeding | RTC must be OK on hardware |
| HTTP 404 on old endpoints | Old WiFi-IP design; use MQTT + updated firmware |

---

## 9. Thesis / Docs

Chapter 3 split files (if restored locally): `docs/chapter3/`  
Use Mermaid diagrams via https://mermaid.live → export PNG for Word.

Also related docs (when present in this clone):

- `docs/MobileAppFlowchart.md`
- `docs/Chapter3-MobileAppFlowchart.md`
- `docs/DefenseSummary.md`

---

## 10. Daily Use Checklist

1. ESP32 powered + uploaded with matching `.env` / `secrets.h`
2. Phone + ESP32 both online
3. App Device ID == firmware `MQTT_DEVICE_ID`
4. Test connection → use Dashboard / Schedule / Monitor as needed

---

*Generated so this conversation’s decisions survive on another phone or laptop via GitHub — local Cursor chat history does not sync across devices.*
