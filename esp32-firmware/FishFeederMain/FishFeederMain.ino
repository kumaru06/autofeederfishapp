// Auto Fish Feeder + WiFi (single file for Arduino IDE upload)

#include <Arduino.h>
#include <Wire.h>
#include <Preferences.h>
#include <esp32-hal-ledc.h>
#include <WiFi.h>
#include <WebServer.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>

// ================= PIN MAP =================
const uint8_t PH_SENSOR_PIN      = 34;
const uint8_t SERVO_PIN          = 15;

const uint8_t I2C_SDA_PIN        = 21;
const uint8_t I2C_SCL_PIN        = 22;

const uint8_t BLOWER_BUTTON_PIN  = 14;
const uint8_t BLOWER_GATE_PIN    = 4;

const uint8_t BTN_UP_PIN         = 13;
const uint8_t BTN_DOWN_PIN       = 12;
const uint8_t BTN_SELECT_PIN     = 27;   // extra button

const uint8_t STEPPER_PINS[4]    = {18, 19, 23, 5};

// ================= I2C ADDRESSES =================
const uint8_t LCD_ADDR = 0x27;
const uint8_t RTC_ADDR = 0x68;

// ================= LCD =================
const uint8_t LCD_BACKLIGHT = 0x08;
const uint8_t ENABLE_BIT    = 0x04;
const uint8_t RS_BIT        = 0x01;

// ================= SERVO =================
const int SERVO_FREQ       = 50;
const int SERVO_RESOLUTION = 12;
const int SERVO_MIN_US     = 500;
const int SERVO_MAX_US     = 2400;

// ======== TUNE THESE FOUR FIRST ========
const int SERVO_CLOSED_ANGLE   = 95;
const int SERVO_OPEN_ANGLE     = 40;
const int FEED_STEPS_PER_PULSE = 128;   // reverse sign if direction is wrong
const int FEED_PULSES          = 6;

// ================= STEPPER =================
const int STEP_DELAY_MS = 3;

// ================= FEED TIMING =================
const int BLOWER_PRIME_MS      = 1500;
const int SERVO_SETTLE_MS      = 350;
const int INTER_PULSE_MS       = 220;
const int FEED_TRIGGER_SEC_MAX = 8;

// ================= pH =================
const float PH_DIVIDER_RATIO = 3.0f;

const float PH_ACID         = 4.01f;
const float PH_NEUTRAL      = 6.86f;
const float PH_ALKALINE     = 9.18f;

const float PH_ACID_VOLT    = 3.431f;
const float PH_NEUTRAL_VOLT = 2.952f;
const float PH_ALK_VOLT     = 2.497f;

// ================= BUTTONS =================
const unsigned long DEBOUNCE_MS   = 25;
const unsigned long LONG_PRESS_MS = 900;

// ================= HOME SCREEN =================
const unsigned long HOME_PAGE_MS = 2500;
const uint8_t HOME_PAGES = 4;

// ================= FEED SLOTS =================
const uint8_t FEED_SLOTS = 3;

// ================= STRUCTS =================
struct RTCDateTime {
  uint8_t sec;
  uint8_t min;
  uint8_t hour;
  uint8_t dow;
  uint8_t date;
  uint8_t month;
  uint8_t year;
};

struct ButtonState {
  uint8_t pin;
  bool stableState;
  bool lastReading;
  unsigned long lastDebounce;
  unsigned long pressedAt;
  bool longSent;
  bool shortEvent;
  bool longEvent;
};

// ================= GLOBALS =================
Preferences prefs;

RTCDateTime nowRTC = {0};
RTCDateTime editRTC = {0};
bool rtcOkay = false;
float lastPinVolt = 0.0f;
float lastModuleVolt = 0.0f;

ButtonState btnUp     = {BTN_UP_PIN, HIGH, HIGH, 0, 0, false, false, false};
ButtonState btnDown   = {BTN_DOWN_PIN, HIGH, HIGH, 0, 0, false, false, false};
ButtonState btnSelect = {BTN_SELECT_PIN, HIGH, HIGH, 0, 0, false, false, false};
ButtonState btnBlower = {BLOWER_BUTTON_PIN, HIGH, HIGH, 0, 0, false, false, false};

bool feedEnabled[FEED_SLOTS]    = {true, true, false};
uint8_t feedHour[FEED_SLOTS]    = {8, 12, 18};
uint8_t feedMinute[FEED_SLOTS]  = {0, 0, 0};

uint8_t lastFedDay[FEED_SLOTS]   = {255,255,255};
uint8_t lastFedMonth[FEED_SLOTS] = {255,255,255};
uint8_t lastFedYear[FEED_SLOTS]  = {255,255,255};

bool feeding = false;
bool manualBlower = false;

// ADD-ONLY: last feed record for mobile app (does not change feed logic)
uint8_t lastFeedRecordHour = 0;
uint8_t lastFeedRecordMinute = 0;
uint8_t lastFeedRecordDay = 0;
uint8_t lastFeedRecordMonth = 0;
uint8_t lastFeedRecordYear = 0;
bool lastFeedWasManual = false;
bool lastFeedRecorded = false;

float phValue = 7.00f;

unsigned long lastRTCReadMs  = 0;
unsigned long lastPHReadMs   = 0;
unsigned long lastBlowerChangeMs = 0;
const unsigned long PH_SETTLE_AFTER_BLOWER_MS = 3000;
const float PH_EMA_ALPHA = 0.22f;
unsigned long lastLCDMs      = 0;
unsigned long lastPageSwapMs = 0;
uint8_t homePage = 0;

int stepIndex = 0;

enum UiMode {
  UI_HOME,
  UI_MENU,
  UI_EDIT_FEED,
  UI_EDIT_RTC
};

UiMode uiMode = UI_HOME;
uint8_t menuIndex = 0;
uint8_t editFeedSlot = 0;
uint8_t editFeedField = 0;
uint8_t editRTCField = 0;

const char* menuItems[] = {
  "Feed Slot 1",
  "Feed Slot 2",
  "Feed Slot 3",
  "Set Date/Time",
  "Manual Feed",
  "Exit"
};
const uint8_t MENU_COUNT = sizeof(menuItems) / sizeof(menuItems[0]);

const uint8_t STEP_SEQ[8][4] = {
  {1,0,0,0},
  {1,1,0,0},
  {0,1,0,0},
  {0,1,1,0},
  {0,0,1,0},
  {0,0,1,1},
  {0,0,0,1},
  {1,0,0,1}
};

// --- remainder of original sketch continues in part 2 ---

uint8_t bcd2dec(uint8_t v) { return (v >> 4) * 10 + (v & 0x0F); }
uint8_t dec2bcd(uint8_t v) { return ((v / 10) << 4) | (v % 10); }

bool isLeapYear(int y) {
  y += 2000;
  return ((y % 4 == 0 && y % 100 != 0) || (y % 400 == 0));
}

uint8_t daysInMonth(uint8_t month, uint8_t year) {
  switch (month) {
    case 1: case 3: case 5: case 7: case 8: case 10: case 12: return 31;
    case 4: case 6: case 9: case 11: return 30;
    case 2: return isLeapYear(year) ? 29 : 28;
    default: return 30;
  }
}

uint8_t calcDayOfWeek(uint8_t year, uint8_t month, uint8_t day) {
  int y = 2000 + year;
  static int t[] = {0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4};
  if (month < 3) y -= 1;
  int dow = (y + y/4 - y/100 + y/400 + t[month - 1] + day) % 7;
  return (dow == 0) ? 1 : (dow + 1);
}

bool sameDate(const RTCDateTime &dt, uint8_t d, uint8_t m, uint8_t y) {
  return (dt.date == d && dt.month == m && dt.year == y);
}

void formatHMS(long totalSeconds, char *out, size_t len) {
  if (totalSeconds < 0) totalSeconds = 0;
  int h = totalSeconds / 3600;
  int m = (totalSeconds % 3600) / 60;
  int s = totalSeconds % 60;
  snprintf(out, len, "%02d:%02d:%02d", h, m, s);
}

void saveFeedSlot(uint8_t slot) {
  char key[8];
  snprintf(key, sizeof(key), "e%u", slot);
  prefs.putBool(key, feedEnabled[slot]);
  snprintf(key, sizeof(key), "h%u", slot);
  prefs.putUChar(key, feedHour[slot]);
  snprintf(key, sizeof(key), "m%u", slot);
  prefs.putUChar(key, feedMinute[slot]);
}

void loadFeedSlot(uint8_t slot) {
  char key[8];
  snprintf(key, sizeof(key), "e%u", slot);
  feedEnabled[slot] = prefs.getBool(key, slot < 2);
  snprintf(key, sizeof(key), "h%u", slot);
  feedHour[slot] = prefs.getUChar(key, (slot == 0) ? 8 : ((slot == 1) ? 12 : 18));
  snprintf(key, sizeof(key), "m%u", slot);
  feedMinute[slot] = prefs.getUChar(key, 0);
}

void saveLastFedSlot(uint8_t slot, const RTCDateTime &dt) {
  char key[8];
  lastFedDay[slot] = dt.date;
  lastFedMonth[slot] = dt.month;
  lastFedYear[slot] = dt.year;
  snprintf(key, sizeof(key), "fd%u", slot);
  prefs.putUChar(key, lastFedDay[slot]);
  snprintf(key, sizeof(key), "fm%u", slot);
  prefs.putUChar(key, lastFedMonth[slot]);
  snprintf(key, sizeof(key), "fy%u", slot);
  prefs.putUChar(key, lastFedYear[slot]);
}

void loadLastFedSlot(uint8_t slot) {
  char key[8];
  snprintf(key, sizeof(key), "fd%u", slot);
  lastFedDay[slot] = prefs.getUChar(key, 255);
  snprintf(key, sizeof(key), "fm%u", slot);
  lastFedMonth[slot] = prefs.getUChar(key, 255);
  snprintf(key, sizeof(key), "fy%u", slot);
  lastFedYear[slot] = prefs.getUChar(key, 255);
}

bool slotFedToday(uint8_t slot, const RTCDateTime &dt) {
  return sameDate(dt, lastFedDay[slot], lastFedMonth[slot], lastFedYear[slot]);
}

void loadSettings() {
  for (uint8_t i = 0; i < FEED_SLOTS; i++) {
    loadFeedSlot(i);
    loadLastFedSlot(i);
  }
}

bool rtcReadDateTime(RTCDateTime &dt) {
  Wire.beginTransmission(RTC_ADDR);
  Wire.write(0x00);
  if (Wire.endTransmission() != 0) return false;
  Wire.requestFrom(RTC_ADDR, (uint8_t)7);
  if (Wire.available() < 7) return false;
  uint8_t buf[7];
  for (int i = 0; i < 7; i++) buf[i] = Wire.read();
  dt.sec   = bcd2dec(buf[0] & 0x7F);
  dt.min   = bcd2dec(buf[1] & 0x7F);
  dt.hour  = bcd2dec(buf[2] & 0x3F);
  dt.dow   = bcd2dec(buf[3] & 0x07);
  dt.date  = bcd2dec(buf[4] & 0x3F);
  dt.month = bcd2dec(buf[5] & 0x1F);
  dt.year  = bcd2dec(buf[6]);
  return true;
}

bool rtcWriteDateTime(RTCDateTime dt) {
  dt.dow = calcDayOfWeek(dt.year, dt.month, dt.date);
  Wire.beginTransmission(RTC_ADDR);
  Wire.write(0x00);
  Wire.write(dec2bcd(0));
  Wire.write(dec2bcd(dt.min));
  Wire.write(dec2bcd(dt.hour));
  Wire.write(dec2bcd(dt.dow));
  Wire.write(dec2bcd(dt.date));
  Wire.write(dec2bcd(dt.month));
  Wire.write(dec2bcd(dt.year));
  return (Wire.endTransmission() == 0);
}

void lcdWrite4(uint8_t data) {
  Wire.beginTransmission(LCD_ADDR);
  Wire.write(data | LCD_BACKLIGHT);
  Wire.endTransmission();
  Wire.beginTransmission(LCD_ADDR);
  Wire.write(data | LCD_BACKLIGHT | ENABLE_BIT);
  Wire.endTransmission();
  delayMicroseconds(1);
  Wire.beginTransmission(LCD_ADDR);
  Wire.write(data | LCD_BACKLIGHT);
  Wire.endTransmission();
  delayMicroseconds(50);
}

void lcdSend(uint8_t value, uint8_t mode) {
  uint8_t high = value & 0xF0;
  uint8_t low  = (value << 4) & 0xF0;
  lcdWrite4(high | mode);
  lcdWrite4(low | mode);
}

void lcdCmd(uint8_t cmd)  { lcdSend(cmd, 0); }
void lcdData(uint8_t dat) { lcdSend(dat, RS_BIT); }

void lcdInit() {
  delay(50);
  lcdWrite4(0x30);
  delay(5);
  lcdWrite4(0x30);
  delayMicroseconds(150);
  lcdWrite4(0x30);
  lcdWrite4(0x20);
  lcdCmd(0x28);
  lcdCmd(0x0C);
  lcdCmd(0x06);
  lcdCmd(0x01);
  delay(2);
}

void lcdSetCursor(uint8_t row, uint8_t col) {
  lcdCmd((row ? 0xC0 : 0x80) + col);
}

void lcdPrintLine(uint8_t row, const char *text) {
  char out[17];
  memset(out, ' ', 16);
  out[16] = '\0';
  if (text) {
    size_t n = strlen(text);
    if (n > 16) n = 16;
    memcpy(out, text, n);
  }
  lcdSetCursor(row, 0);
  for (uint8_t i = 0; i < 16; i++) lcdData(out[i]);
}

uint32_t usToDuty(int microseconds) {
  microseconds = constrain(microseconds, SERVO_MIN_US, SERVO_MAX_US);
  const uint32_t maxDuty = (1UL << SERVO_RESOLUTION) - 1;
  return (uint32_t)(((uint64_t)microseconds * maxDuty) / 20000UL);
}

void servoInit() {
  ledcAttach(SERVO_PIN, SERVO_FREQ, SERVO_RESOLUTION);
}

void servoWriteUs(int microseconds) {
  ledcWrite(SERVO_PIN, usToDuty(microseconds));
}

void servoWriteAngle(int angle) {
  angle = constrain(angle, 0, 180);
  int us = map(angle, 0, 180, SERVO_MIN_US, SERVO_MAX_US);
  servoWriteUs(us);
}

void setBlower(bool on) {
  bool wasOn = digitalRead(BLOWER_GATE_PIN) == HIGH;
  digitalWrite(BLOWER_GATE_PIN, on ? HIGH : LOW);
  if (wasOn != on) {
    lastBlowerChangeMs = millis();
  }
}

void stepperRelease() {
  for (uint8_t i = 0; i < 4; i++) digitalWrite(STEPPER_PINS[i], LOW);
}

void stepperInit() {
  for (uint8_t i = 0; i < 4; i++) {
    pinMode(STEPPER_PINS[i], OUTPUT);
    digitalWrite(STEPPER_PINS[i], LOW);
  }
  stepIndex = 0;
}

void stepperStepOnce(int dir) {
  stepIndex = (stepIndex + dir + 8) % 8;
  for (uint8_t i = 0; i < 4; i++) {
    digitalWrite(STEPPER_PINS[i], STEP_SEQ[stepIndex][i]);
  }
}

void stepperStep(int steps, int delayMs) {
  int dir = (steps >= 0) ? 1 : -1;
  steps = abs(steps);
  for (int i = 0; i < steps; i++) {
    stepperStepOnce(dir);
    delay(delayMs);
  }
  stepperRelease();
}

void updateButton(ButtonState &b) {
  bool reading = digitalRead(b.pin);
  if (reading != b.lastReading) {
    b.lastDebounce = millis();
    b.lastReading = reading;
  }
  if ((millis() - b.lastDebounce) > DEBOUNCE_MS) {
    if (reading != b.stableState) {
      b.stableState = reading;
      if (b.stableState == LOW) {
        b.pressedAt = millis();
        b.longSent = false;
      } else {
        if (!b.longSent && (millis() - b.pressedAt) < LONG_PRESS_MS) {
          b.shortEvent = true;
        }
      }
    }
    if (b.stableState == LOW && !b.longSent && (millis() - b.pressedAt) >= LONG_PRESS_MS) {
      b.longEvent = true;
      b.longSent = true;
    }
  }
}

bool consumeShort(ButtonState &b) {
  if (b.shortEvent) {
    b.shortEvent = false;
    return true;
  }
  return false;
}

bool consumeLong(ButtonState &b) {
  if (b.longEvent) {
    b.longEvent = false;
    return true;
  }
  return false;
}

float readPH() {
  const int samples = 15;
  uint32_t sumMv = 0;
  for (int i = 0; i < samples; i++) {
    sumMv += analogReadMilliVolts(PH_SENSOR_PIN);
    delay(8);
  }
  float pinVolt = (sumMv / (float)samples) / 1000.0f;
  float moduleVolt = pinVolt * PH_DIVIDER_RATIO;
  lastPinVolt = pinVolt;
  lastModuleVolt = moduleVolt;
  float ph;
  if (moduleVolt >= PH_NEUTRAL_VOLT) {
    float slopeLow = (PH_NEUTRAL - PH_ACID) / (PH_NEUTRAL_VOLT - PH_ACID_VOLT);
    ph = PH_ACID + (moduleVolt - PH_ACID_VOLT) * slopeLow;
  } else {
    float slopeHigh = (PH_ALKALINE - PH_NEUTRAL) / (PH_ALK_VOLT - PH_NEUTRAL_VOLT);
    ph = PH_NEUTRAL + (moduleVolt - PH_NEUTRAL_VOLT) * slopeHigh;
  }
  if (ph < 0.0f) ph = 0.0f;
  if (ph > 14.0f) ph = 14.0f;
  return ph;
}

void updatePhValue() {
  if (millis() - lastBlowerChangeMs < PH_SETTLE_AFTER_BLOWER_MS) {
    return;
  }
  float raw = readPH();
  phValue = (phValue * (1.0f - PH_EMA_ALPHA)) + (raw * PH_EMA_ALPHA);
}

bool getNextFeedInfo(int &nextSlot, long &secondsLeft) {
  if (!rtcOkay) {
    nextSlot = -1;
    secondsLeft = -1;
    return false;
  }
  long nowSec = (long)nowRTC.hour * 3600L + (long)nowRTC.min * 60L + nowRTC.sec;
  bool found = false;
  long best = 999999L;
  int bestSlot = -1;
  for (uint8_t i = 0; i < FEED_SLOTS; i++) {
    if (!feedEnabled[i]) continue;
    long feedSec = (long)feedHour[i] * 3600L + (long)feedMinute[i] * 60L;
    long delta = feedSec - nowSec;
    if (delta < 0) delta += 86400L;
    if (slotFedToday(i, nowRTC)) {
      delta += 86400L;
    }
    if (!found || delta < best) {
      best = delta;
      bestSlot = i;
      found = true;
    }
  }
  nextSlot = bestSlot;
  secondsLeft = best;
  return found;
}

void showHomeScreen() {
  char line1[17];
  char line2[17];
  if (!rtcOkay) {
    lcdPrintLine(0, "RTC not detected");
    lcdPrintLine(1, "Check SDA / SCL");
    return;
  }
  if (millis() - lastPageSwapMs > HOME_PAGE_MS) {
    lastPageSwapMs = millis();
    homePage = (homePage + 1) % HOME_PAGES;
  }
  if (homePage == 0) {
    snprintf(line1, sizeof(line1), "Time %02u:%02u:%02u",
             nowRTC.hour, nowRTC.min, nowRTC.sec);
    snprintf(line2, sizeof(line2), "pH %4.2f Sel=Page", phValue);
  }
  else if (homePage == 1) {
    int slot;
    long secLeft;
    if (getNextFeedInfo(slot, secLeft)) {
      char hms[12];
      formatHMS(secLeft, hms, sizeof(hms));
      snprintf(line1, sizeof(line1), "Next F%d %02u:%02u",
               slot + 1, feedHour[slot], feedMinute[slot]);
      snprintf(line2, sizeof(line2), "In %s", hms);
    } else {
      snprintf(line1, sizeof(line1), "No feed active");
      snprintf(line2, sizeof(line2), "Enable a slot");
    }
  }
  else if (homePage == 2) {
    snprintf(line1, sizeof(line1), "F1 %s %02u:%02u",
             feedEnabled[0] ? "ON " : "OFF", feedHour[0], feedMinute[0]);
    snprintf(line2, sizeof(line2), "F2 %s %02u:%02u",
             feedEnabled[1] ? "ON " : "OFF", feedHour[1], feedMinute[1]);
  }
  else {
    snprintf(line1, sizeof(line1), "F3 %s %02u:%02u",
             feedEnabled[2] ? "ON " : "OFF", feedHour[2], feedMinute[2]);
    snprintf(line2, sizeof(line2), "Blwr %s",
             manualBlower ? "MAN ON" : "MAN OFF");
  }
  lcdPrintLine(0, line1);
  lcdPrintLine(1, line2);
}

void showMenuScreen() {
  char line1[17];
  char line2[17];
  snprintf(line1, sizeof(line1), ">%s", menuItems[menuIndex]);
  snprintf(line2, sizeof(line2), "Sel=Open Hold=Ex");
  lcdPrintLine(0, line1);
  lcdPrintLine(1, line2);
}

void showEditFeedScreen() {
  char line1[17];
  char line2[17];
  snprintf(line1, sizeof(line1), "S%u %s %02u:%02u",
           editFeedSlot + 1,
           feedEnabled[editFeedSlot] ? "ON " : "OFF",
           feedHour[editFeedSlot],
           feedMinute[editFeedSlot]);
  if (editFeedField == 0) {
    snprintf(line2, sizeof(line2), "Edit Enable");
  } else if (editFeedField == 1) {
    snprintf(line2, sizeof(line2), "Edit Hour");
  } else {
    snprintf(line2, sizeof(line2), "Edit Minute");
  }
  lcdPrintLine(0, line1);
  lcdPrintLine(1, line2);
}

void showEditRTCScreen() {
  char line1[17];
  char line2[17];
  snprintf(line1, sizeof(line1), "20%02u/%02u/%02u",
           editRTC.year, editRTC.month, editRTC.date);
  const char *fieldName =
    (editRTCField == 0) ? "YEAR"  :
    (editRTCField == 1) ? "MONTH" :
    (editRTCField == 2) ? "DAY"   :
    (editRTCField == 3) ? "HOUR"  : "MIN";
  snprintf(line2, sizeof(line2), "%02u:%02u %s",
           editRTC.hour, editRTC.min, fieldName);
  lcdPrintLine(0, line1);
  lcdPrintLine(1, line2);
}

void updateLCD() {
  if (millis() - lastLCDMs < 200) return;
  lastLCDMs = millis();
  if (feeding) return;
  switch (uiMode) {
    case UI_HOME:      showHomeScreen(); break;
    case UI_MENU:      showMenuScreen(); break;
    case UI_EDIT_FEED: showEditFeedScreen(); break;
    case UI_EDIT_RTC:  showEditRTCScreen(); break;
  }
}

void performFeeding(int sourceSlot) {
  if (!rtcOkay || feeding) return;
  feeding = true;
  lcdPrintLine(0, "Feeding...");
  lcdPrintLine(1, "Blower prime");
  setBlower(true);
  delay(BLOWER_PRIME_MS);
  lcdPrintLine(1, "Gate opening");
  servoWriteAngle(SERVO_OPEN_ANGLE);
  delay(SERVO_SETTLE_MS);
  for (int i = 0; i < FEED_PULSES; i++) {
    char msg[17];
    snprintf(msg, sizeof(msg), "Pulse %d/%d", i + 1, FEED_PULSES);
    lcdPrintLine(0, "Feeding...");
    lcdPrintLine(1, msg);
    stepperStep(FEED_STEPS_PER_PULSE, STEP_DELAY_MS);
    servoWriteAngle(SERVO_OPEN_ANGLE + 6);
    delay(80);
    servoWriteAngle(SERVO_OPEN_ANGLE);
    delay(INTER_PULSE_MS);
  }
  lcdPrintLine(1, "Gate closing");
  servoWriteAngle(SERVO_CLOSED_ANGLE);
  delay(500);
  if (!manualBlower) {
    setBlower(false);
  }
  if (sourceSlot >= 0 && sourceSlot < FEED_SLOTS) {
    saveLastFedSlot(sourceSlot, nowRTC);
  }
  lcdPrintLine(0, "Feed complete");
  lcdPrintLine(1, "Returning idle");
  delay(900);

  if (rtcOkay) {
    lastFeedRecordHour = nowRTC.hour;
    lastFeedRecordMinute = nowRTC.min;
    lastFeedRecordDay = nowRTC.date;
    lastFeedRecordMonth = nowRTC.month;
    lastFeedRecordYear = nowRTC.year;
    lastFeedWasManual = (sourceSlot < 0);
    lastFeedRecorded = true;
  }

  feeding = false;
}

void enterMenu() {
  uiMode = UI_MENU;
  menuIndex = 0;
}

void exitToHome() {
  uiMode = UI_HOME;
  lastPageSwapMs = millis();
}

void startEditFeed(uint8_t slot) {
  editFeedSlot = slot;
  editFeedField = 0;
  uiMode = UI_EDIT_FEED;
}

void startEditRTC() {
  editRTC = nowRTC;
  editRTCField = 0;
  uiMode = UI_EDIT_RTC;
}

void handleHomeButtons() {
  if (consumeShort(btnBlower) && !feeding) {
    manualBlower = !manualBlower;
    setBlower(manualBlower);
  }
  if (consumeShort(btnSelect) && !feeding) {
    homePage = (homePage + 1) % HOME_PAGES;
    lastPageSwapMs = millis();
  }
  if (consumeLong(btnSelect) && !feeding) {
    enterMenu();
  }
}

void handleMenuButtons() {
  if (consumeShort(btnUp)) {
    if (menuIndex == 0) menuIndex = MENU_COUNT - 1;
    else menuIndex--;
  }
  if (consumeShort(btnDown)) {
    menuIndex = (menuIndex + 1) % MENU_COUNT;
  }
  if (consumeShort(btnSelect)) {
    if (menuIndex <= 2) {
      startEditFeed(menuIndex);
    } else if (menuIndex == 3) {
      startEditRTC();
    } else if (menuIndex == 4) {
      performFeeding(-1);
    } else {
      exitToHome();
    }
  }
  if (consumeLong(btnSelect)) {
    exitToHome();
  }
}

void handleEditFeedButtons() {
  if (consumeShort(btnUp)) {
    if (editFeedField == 0) {
      feedEnabled[editFeedSlot] = !feedEnabled[editFeedSlot];
    } else if (editFeedField == 1) {
      feedHour[editFeedSlot] = (feedHour[editFeedSlot] + 1) % 24;
    } else {
      feedMinute[editFeedSlot] = (feedMinute[editFeedSlot] + 1) % 60;
    }
  }
  if (consumeShort(btnDown)) {
    if (editFeedField == 0) {
      feedEnabled[editFeedSlot] = !feedEnabled[editFeedSlot];
    } else if (editFeedField == 1) {
      feedHour[editFeedSlot] = (feedHour[editFeedSlot] + 23) % 24;
    } else {
      feedMinute[editFeedSlot] = (feedMinute[editFeedSlot] + 59) % 60;
    }
  }
  if (consumeShort(btnSelect)) {
    editFeedField = (editFeedField + 1) % 3;
  }
  if (consumeLong(btnSelect)) {
    saveFeedSlot(editFeedSlot);
    uiMode = UI_MENU;
  }
}

void handleEditRTCButtons() {
  if (consumeShort(btnUp)) {
    if (editRTCField == 0) {
      editRTC.year = (editRTC.year + 1) % 100;
    } else if (editRTCField == 1) {
      editRTC.month++;
      if (editRTC.month > 12) editRTC.month = 1;
    } else if (editRTCField == 2) {
      editRTC.date++;
      if (editRTC.date > daysInMonth(editRTC.month, editRTC.year)) editRTC.date = 1;
    } else if (editRTCField == 3) {
      editRTC.hour = (editRTC.hour + 1) % 24;
    } else {
      editRTC.min = (editRTC.min + 1) % 60;
    }
  }
  if (consumeShort(btnDown)) {
    if (editRTCField == 0) {
      editRTC.year = (editRTC.year + 99) % 100;
    } else if (editRTCField == 1) {
      editRTC.month = (editRTC.month == 1) ? 12 : (editRTC.month - 1);
    } else if (editRTCField == 2) {
      uint8_t dim = daysInMonth(editRTC.month, editRTC.year);
      editRTC.date = (editRTC.date == 1) ? dim : (editRTC.date - 1);
    } else if (editRTCField == 3) {
      editRTC.hour = (editRTC.hour + 23) % 24;
    } else {
      editRTC.min = (editRTC.min + 59) % 60;
    }
  }
  uint8_t dim = daysInMonth(editRTC.month, editRTC.year);
  if (editRTC.date > dim) editRTC.date = dim;
  if (consumeShort(btnSelect)) {
    editRTCField = (editRTCField + 1) % 5;
  }
  if (consumeLong(btnSelect)) {
    rtcWriteDateTime(editRTC);
    rtcReadDateTime(nowRTC);
    uiMode = UI_MENU;
  }
}

void handleButtons() {
  updateButton(btnUp);
  updateButton(btnDown);
  updateButton(btnSelect);
  updateButton(btnBlower);
  switch (uiMode) {
    case UI_HOME:      handleHomeButtons(); break;
    case UI_MENU:      handleMenuButtons(); break;
    case UI_EDIT_FEED: handleEditFeedButtons(); break;
    case UI_EDIT_RTC:  handleEditRTCButtons(); break;
  }
}

void checkScheduledFeeds() {
  if (!rtcOkay || feeding || uiMode != UI_HOME) return;
  for (uint8_t i = 0; i < FEED_SLOTS; i++) {
    if (!feedEnabled[i]) continue;
    if (nowRTC.hour == feedHour[i] &&
        nowRTC.min == feedMinute[i] &&
        nowRTC.sec <= FEED_TRIGGER_SEC_MAX &&
        !slotFedToday(i, nowRTC)) {
      performFeeding(i);
      break;
    }
  }
}

void setup() {
  Serial.begin(115200);
  delay(1000);
  Serial.println("ESP32 started");

  Wire.begin(I2C_SDA_PIN, I2C_SCL_PIN);

  pinMode(BLOWER_GATE_PIN, OUTPUT);
  digitalWrite(BLOWER_GATE_PIN, LOW);

  pinMode(BTN_UP_PIN, INPUT_PULLUP);
  pinMode(BTN_DOWN_PIN, INPUT_PULLUP);
  pinMode(BTN_SELECT_PIN, INPUT_PULLUP);
  pinMode(BLOWER_BUTTON_PIN, INPUT_PULLUP);

  analogReadResolution(12);
  analogSetPinAttenuation(PH_SENSOR_PIN, ADC_11db);

  prefs.begin("fishfeed", false);
  loadSettings();

  lcdInit();
  lcdPrintLine(0, "Auto Fish Feeder");
  lcdPrintLine(1, "Booting...");

  servoInit();
  servoWriteAngle(SERVO_CLOSED_ANGLE);

  stepperInit();

  rtcOkay = rtcReadDateTime(nowRTC);
  phValue = readPH();

  manualBlower = false;
  setBlower(false);

  delay(1000);

  setupNetwork();
}

void loop() {
  loopNetwork();

  handleButtons();

  if (millis() - lastRTCReadMs >= 250) {
    lastRTCReadMs = millis();
    rtcOkay = rtcReadDateTime(nowRTC);
  }

  if (millis() - lastPHReadMs >= 1500) {
    lastPHReadMs = millis();
    updatePhValue();
  }

  checkScheduledFeeds();
  updateLCD();
}

// ================= WiFi + Mobile App API =================
#include "secrets.h"

const char *FIRMWARE_VERSION = "2.2";

WebServer server(80);
WiFiClient wifiClient;
PubSubClient mqttClient(wifiClient);

char mqttTopicStatus[64];
char mqttTopicCmd[64];
char mqttTopicResponse[64];
unsigned long lastMqttStatusMs = 0;
const unsigned long MQTT_STATUS_INTERVAL_MS = 5000UL;

void refreshRtcStatus() {
  rtcOkay = rtcReadDateTime(nowRTC);
}

void setCorsHeaders() {
  server.sendHeader("Access-Control-Allow-Origin", "*");
  server.sendHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  server.sendHeader("Access-Control-Allow-Headers", "Content-Type");
}

void writeLastFeedFields(JsonDocument &doc) {
  char timeBuf[8];
  char dateBuf[16];
  char typeBuf[12];

  if (!lastFeedRecorded) {
    doc["lastFeedTime"] = "--";
    doc["lastFeedDate"] = "--";
    doc["lastFeedType"] = "none";
    return;
  }

  snprintf(timeBuf, sizeof(timeBuf), "%02u:%02u", lastFeedRecordHour, lastFeedRecordMinute);
  snprintf(dateBuf, sizeof(dateBuf), "20%02u/%02u/%02u",
           lastFeedRecordYear, lastFeedRecordMonth, lastFeedRecordDay);
  strncpy(typeBuf, lastFeedWasManual ? "manual" : "automatic", sizeof(typeBuf) - 1);
  typeBuf[sizeof(typeBuf) - 1] = '\0';

  doc["lastFeedTime"] = timeBuf;
  doc["lastFeedDate"] = dateBuf;
  doc["lastFeedType"] = typeBuf;
}

const char *getPhStatusLabel(float ph) {
  if (ph < 6.5f) return "acidic";
  if (ph > 8.0f) return "alkaline";
  return "normal";
}

const char *getSystemStateLabel() {
  if (feeding) return "feeding";
  return "idle";
}

void sendBlowerResponse(bool on, const char *message) {
  manualBlower = on;
  setBlower(on);

  Serial.print("App blower command: ");
  Serial.println(on ? "ON" : "OFF");
  Serial.print("Pin ");
  Serial.print(BLOWER_GATE_PIN);
  Serial.print(" level = ");
  Serial.println(digitalRead(BLOWER_GATE_PIN));

  StaticJsonDocument<128> out;
  out["ok"] = true;
  out["message"] = message;
  out["blowerOn"] = manualBlower;
  out["pinLevel"] = digitalRead(BLOWER_GATE_PIN);

  String response;
  serializeJson(out, response);
  server.send(200, "application/json", response);
}

void handleBlowerOn() {
  setCorsHeaders();
  sendBlowerResponse(true, "Blower ON");
}

void handleBlowerOff() {
  setCorsHeaders();
  sendBlowerResponse(false, "Blower OFF");
}

void buildStatusJson(JsonDocument &doc) {
  doc["online"] = true;
  doc["esp32Online"] = true;
  doc["systemState"] = getSystemStateLabel();
  doc["ph"] = phValue;
  doc["phStatus"] = getPhStatusLabel(phValue);
  doc["blowerOn"] = manualBlower;
  doc["blowerManual"] = manualBlower;
  doc["rtcOk"] = rtcOkay;
  doc["feederReady"] = rtcOkay && !feeding;
  doc["feeding"] = feeding;
  doc["firmwareVersion"] = FIRMWARE_VERSION;
  doc["blowerApi"] = true;

  if (rtcOkay) {
    char timeBuf[12];
    char dateBuf[16];
    snprintf(timeBuf, sizeof(timeBuf), "%02u:%02u:%02u", nowRTC.hour, nowRTC.min, nowRTC.sec);
    snprintf(dateBuf, sizeof(dateBuf), "20%02u/%02u/%02u", nowRTC.year, nowRTC.month, nowRTC.date);
    doc["deviceTime"] = timeBuf;
    doc["deviceDate"] = dateBuf;
  }

  writeLastFeedFields(doc);
}

void handleStatus() {
  setCorsHeaders();
  refreshRtcStatus();

  StaticJsonDocument<768> doc;
  buildStatusJson(doc);

  String response;
  serializeJson(doc, response);
  server.send(200, "application/json", response);
}

void handleFeed() {
  setCorsHeaders();

  if (feeding) {
    server.send(409, "application/json", "{\"ok\":false,\"message\":\"Already feeding\"}");
    return;
  }

  if (!rtcOkay) {
    server.send(503, "application/json", "{\"ok\":false,\"message\":\"RTC not ready\"}");
    return;
  }

  performFeeding(-1);

  StaticJsonDocument<128> doc;
  doc["ok"] = true;
  doc["message"] = "Feed complete";
  doc["systemState"] = "idle";

  String response;
  serializeJson(doc, response);
  server.send(200, "application/json", response);
}

void handleBlower() {
  setCorsHeaders();

  bool on = false;
  bool parsed = false;

  if (server.hasArg("plain") && server.arg("plain").length() > 0) {
    StaticJsonDocument<128> doc;
    if (!deserializeJson(doc, server.arg("plain"))) {
      on = doc["on"] | false;
      parsed = true;
    }
  }

  if (!parsed && server.hasArg("on")) {
    String value = server.arg("on");
    on = value == "1" || value.equalsIgnoreCase("true");
    parsed = true;
  }

  if (!parsed) {
    server.send(400, "application/json", "{\"ok\":false,\"message\":\"Missing on parameter\"}");
    return;
  }

  sendBlowerResponse(on, on ? "Blower ON" : "Blower OFF");
}

void handleGetSchedule() {
  setCorsHeaders();

  StaticJsonDocument<768> doc;
  JsonArray slots = doc["slots"].to<JsonArray>();

  for (uint8_t i = 0; i < FEED_SLOTS; i++) {
    JsonObject slot = slots.add<JsonObject>();
    char timeBuf[8];
    snprintf(timeBuf, sizeof(timeBuf), "%02u:%02u", feedHour[i], feedMinute[i]);
    slot["slot"] = i + 1;
    slot["enabled"] = feedEnabled[i];
    slot["hour"] = feedHour[i];
    slot["minute"] = feedMinute[i];
    slot["time"] = timeBuf;
  }

  String response;
  serializeJson(doc, response);
  server.send(200, "application/json", response);
}

void handleSetSchedule() {
  setCorsHeaders();

  StaticJsonDocument<768> doc;
  if (deserializeJson(doc, server.arg("plain"))) {
    server.send(400, "application/json", "{\"ok\":false,\"message\":\"Invalid JSON\"}");
    return;
  }

  JsonArray slots = doc["slots"].as<JsonArray>();
  uint8_t index = 0;

  for (JsonVariant value : slots) {
    if (index >= FEED_SLOTS) break;

    JsonObject slot = value.as<JsonObject>();
    feedEnabled[index] = slot["enabled"] | false;
    feedHour[index] = slot["hour"] | feedHour[index];
    feedMinute[index] = slot["minute"] | feedMinute[index];
    saveFeedSlot(index);
    index++;
  }

  StaticJsonDocument<128> out;
  out["ok"] = true;
  out["message"] = "Schedule saved";

  String response;
  serializeJson(out, response);
  server.send(200, "application/json", response);
}

void handleOptions() {
  setCorsHeaders();
  server.send(204);
}

void setupMqttTopics() {
  snprintf(mqttTopicStatus, sizeof(mqttTopicStatus), "%s/%s/status", MQTT_TOPIC_PREFIX, MQTT_DEVICE_ID);
  snprintf(mqttTopicCmd, sizeof(mqttTopicCmd), "%s/%s/cmd", MQTT_TOPIC_PREFIX, MQTT_DEVICE_ID);
  snprintf(mqttTopicResponse, sizeof(mqttTopicResponse), "%s/%s/response", MQTT_TOPIC_PREFIX, MQTT_DEVICE_ID);
}

void publishMqttResponse(const char *id, const char *action, bool ok, JsonDocument &dataDoc) {
  StaticJsonDocument<1024> out;
  out["id"] = id;
  out["action"] = action;
  out["ok"] = ok;
  out["data"].set(dataDoc);

  String payload;
  serializeJson(out, payload);
  mqttClient.publish(mqttTopicResponse, payload.c_str());
}

void publishMqttStatus() {
  if (!mqttClient.connected()) return;

  refreshRtcStatus();
  StaticJsonDocument<768> doc;
  buildStatusJson(doc);

  String payload;
  serializeJson(doc, payload);
  mqttClient.publish(mqttTopicStatus, payload.c_str());
}

void handleMqttCommand(const char *payload, unsigned int length) {
  StaticJsonDocument<768> doc;
  if (deserializeJson(doc, payload, length)) {
    return;
  }

  const char *id = doc["id"] | "";
  const char *action = doc["action"] | "";
  if (strlen(id) == 0 || strlen(action) == 0) {
    return;
  }

  StaticJsonDocument<1024> dataDoc;

  if (strcmp(action, "status") == 0) {
    refreshRtcStatus();
    buildStatusJson(dataDoc);
    publishMqttResponse(id, action, true, dataDoc);
    return;
  }

  if (strcmp(action, "feed") == 0) {
    if (feeding) {
      dataDoc["message"] = "Already feeding";
      publishMqttResponse(id, action, false, dataDoc);
      return;
    }
    if (!rtcOkay) {
      dataDoc["message"] = "RTC not ready";
      publishMqttResponse(id, action, false, dataDoc);
      return;
    }

    performFeeding(-1);
    dataDoc["message"] = "Feed complete";
    dataDoc["systemState"] = "idle";
    publishMqttResponse(id, action, true, dataDoc);
    publishMqttStatus();
    return;
  }

  if (strcmp(action, "blower") == 0) {
    bool on = doc["on"] | false;
    manualBlower = on;
    setBlower(on);
    dataDoc["message"] = on ? "Blower ON" : "Blower OFF";
    dataDoc["blowerOn"] = manualBlower;
    publishMqttResponse(id, action, true, dataDoc);
    publishMqttStatus();
    return;
  }

  if (strcmp(action, "get_schedule") == 0) {
    JsonArray slots = dataDoc["slots"].to<JsonArray>();
    for (uint8_t i = 0; i < FEED_SLOTS; i++) {
      JsonObject slot = slots.add<JsonObject>();
      char timeBuf[8];
      snprintf(timeBuf, sizeof(timeBuf), "%02u:%02u", feedHour[i], feedMinute[i]);
      slot["slot"] = i + 1;
      slot["enabled"] = feedEnabled[i];
      slot["hour"] = feedHour[i];
      slot["minute"] = feedMinute[i];
      slot["time"] = timeBuf;
    }
    publishMqttResponse(id, action, true, dataDoc);
    return;
  }

  if (strcmp(action, "set_schedule") == 0) {
    JsonArray slots = doc["slots"].as<JsonArray>();
    uint8_t index = 0;

    for (JsonVariant value : slots) {
      if (index >= FEED_SLOTS) break;

      JsonObject slot = value.as<JsonObject>();
      feedEnabled[index] = slot["enabled"] | false;
      feedHour[index] = slot["hour"] | feedHour[index];
      feedMinute[index] = slot["minute"] | feedMinute[index];
      saveFeedSlot(index);
      index++;
    }

    dataDoc["message"] = "Schedule saved";
    publishMqttResponse(id, action, true, dataDoc);
    return;
  }

  dataDoc["message"] = "Unknown action";
  publishMqttResponse(id, action, false, dataDoc);
}

void mqttCallback(char *topic, byte *payload, unsigned int length) {
  if (strcmp(topic, mqttTopicCmd) != 0) {
    return;
  }
  handleMqttCommand(reinterpret_cast<const char *>(payload), length);
}

bool mqttReconnect() {
  if (mqttClient.connected()) {
    return true;
  }

  if (WiFi.status() != WL_CONNECTED) {
    return false;
  }

  String clientId = String("phisfda-esp32-") + String((uint32_t)ESP.getEfuseMac(), HEX);
  Serial.print("Connecting to MQTT broker ");
  Serial.print(MQTT_BROKER);
  Serial.print(" as ");
  Serial.println(clientId);

  if (mqttClient.connect(clientId.c_str())) {
    Serial.println("MQTT connected");
    mqttClient.subscribe(mqttTopicCmd);
    publishMqttStatus();
    return true;
  }

  Serial.print("MQTT connection failed, rc=");
  Serial.println(mqttClient.state());
  return false;
}

void setupNetwork() {
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  Serial.print("Connecting to WiFi");
  unsigned long start = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - start < 20000UL) {
    delay(500);
    Serial.print(".");
  }
  Serial.println();

  if (WiFi.status() == WL_CONNECTED) {
    Serial.print("Connected! IP address: ");
    Serial.println(WiFi.localIP());
  } else {
    Serial.println("WiFi connection failed — check 2.4GHz SSID/password");
  }

  server.on("/status", HTTP_GET, handleStatus);
  server.on("/feed", HTTP_POST, handleFeed);
  server.on("/feed", HTTP_OPTIONS, handleOptions);
  server.on("/blower", HTTP_POST, handleBlower);
  server.on("/blower", HTTP_OPTIONS, handleOptions);
  server.on("/blower/on", HTTP_POST, handleBlowerOn);
  server.on("/blower/on", HTTP_GET, handleBlowerOn);
  server.on("/blower/off", HTTP_POST, handleBlowerOff);
  server.on("/blower/off", HTTP_GET, handleBlowerOff);
  server.on("/bloweron", HTTP_POST, handleBlowerOn);
  server.on("/bloweron", HTTP_GET, handleBlowerOn);
  server.on("/bloweroff", HTTP_POST, handleBlowerOff);
  server.on("/bloweroff", HTTP_GET, handleBlowerOff);
  server.on("/schedule", HTTP_GET, handleGetSchedule);
  server.on("/schedule", HTTP_POST, handleSetSchedule);
  server.on("/schedule", HTTP_OPTIONS, handleOptions);

  server.onNotFound([]() {
    setCorsHeaders();
    server.send(
      404,
      "application/json",
      "{\"ok\":false,\"message\":\"Endpoint not found\"}"
    );
  });

  server.begin();

  setupMqttTopics();
  mqttClient.setServer(MQTT_BROKER, MQTT_PORT);
  mqttClient.setCallback(mqttCallback);
  mqttClient.setBufferSize(1024);
  mqttReconnect();

  Serial.println("HTTP server started on port 80");
  Serial.println("Endpoints: /status /feed /bloweron /bloweroff /schedule");
  Serial.print("MQTT status topic: ");
  Serial.println(mqttTopicStatus);
  Serial.print("MQTT cmd topic: ");
  Serial.println(mqttTopicCmd);
}

void loopNetwork() {
  server.handleClient();

  if (!mqttClient.connected()) {
    static unsigned long lastMqttRetryMs = 0;
    if (millis() - lastMqttRetryMs >= 5000UL) {
      lastMqttRetryMs = millis();
      mqttReconnect();
    }
  } else {
    mqttClient.loop();

    if (millis() - lastMqttStatusMs >= MQTT_STATUS_INTERVAL_MS) {
      lastMqttStatusMs = millis();
      publishMqttStatus();
    }
  }
}
