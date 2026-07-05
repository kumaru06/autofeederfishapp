#include <WiFi.h>
#include <WebServer.h>
#include <ArduinoJson.h>
#include <time.h>

const char *WIFI_SSID = "your_wifi_ssid";
const char *WIFI_PASSWORD = "your_wifi_password";

const int MOTOR_PIN = 26;
const int DEFAULT_FEED_SECONDS = 3;

WebServer server(80);

bool feeding = false;
bool scheduleEnabled = false;
String lastFeed = "--";
String scheduleTimes[10];
int scheduleCount = 0;

void setCorsHeaders() {
  server.sendHeader("Access-Control-Allow-Origin", "*");
  server.sendHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
  server.sendHeader("Access-Control-Allow-Headers", "Content-Type");
}

void handleOptions() {
  setCorsHeaders();
  server.send(204);
}

void runFeed(int seconds) {
  if (feeding) return;

  feeding = true;
  digitalWrite(MOTOR_PIN, HIGH);
  delay(seconds * 1000UL);
  digitalWrite(MOTOR_PIN, LOW);
  feeding = false;

  struct tm timeinfo;
  if (getLocalTime(&timeinfo)) {
    char buffer[6];
    strftime(buffer, sizeof(buffer), "%H:%M", &timeinfo);
    lastFeed = String(buffer);
  } else {
    lastFeed = "manual";
  }
}

void handleStatus() {
  setCorsHeaders();

  StaticJsonDocument<256> doc;
  doc["online"] = true;
  doc["lastFeed"] = lastFeed;
  doc["level"] = 100;
  doc["temp"] = 26.0;
  doc["feeding"] = feeding;

  String response;
  serializeJson(doc, response);
  server.send(200, "application/json", response);
}

void handleFeed() {
  setCorsHeaders();

  StaticJsonDocument<128> doc;
  DeserializationError error = deserializeJson(doc, server.arg("plain"));

  int seconds = DEFAULT_FEED_SECONDS;
  if (!error) {
    seconds = doc["seconds"] | DEFAULT_FEED_SECONDS;
  }
  seconds = constrain(seconds, 1, 30);

  runFeed(seconds);

  StaticJsonDocument<128> responseDoc;
  responseDoc["ok"] = true;
  responseDoc["message"] = "Feed complete";

  String response;
  serializeJson(responseDoc, response);
  server.send(200, "application/json", response);
}

void handleGetSchedule() {
  setCorsHeaders();

  StaticJsonDocument<512> doc;
  JsonArray times = doc["times"].to<JsonArray>();
  for (int i = 0; i < scheduleCount; i++) {
    times.add(scheduleTimes[i]);
  }
  doc["enabled"] = scheduleEnabled;

  String response;
  serializeJson(doc, response);
  server.send(200, "application/json", response);
}

void handleSetSchedule() {
  setCorsHeaders();

  StaticJsonDocument<512> doc;
  DeserializationError error = deserializeJson(doc, server.arg("plain"));

  if (error) {
    server.send(400, "application/json", "{\"ok\":false,\"message\":\"Invalid JSON\"}");
    return;
  }

  scheduleEnabled = doc["enabled"] | false;
  scheduleCount = 0;

  JsonArray times = doc["times"].as<JsonArray>();
  for (JsonVariant value : times) {
    if (scheduleCount >= 10) break;
    scheduleTimes[scheduleCount++] = value.as<String>();
  }

  StaticJsonDocument<128> responseDoc;
  responseDoc["ok"] = true;
  responseDoc["message"] = "Schedule saved";

  String response;
  serializeJson(responseDoc, response);
  server.send(200, "application/json", response);
}

void checkScheduledFeed() {
  if (!scheduleEnabled || scheduleCount == 0 || feeding) return;

  struct tm timeinfo;
  if (!getLocalTime(&timeinfo)) return;

  char nowBuffer[6];
  strftime(nowBuffer, sizeof(nowBuffer), "%H:%M", &timeinfo);
  String now = String(nowBuffer);

  for (int i = 0; i < scheduleCount; i++) {
    if (scheduleTimes[i] == now && lastFeed != now) {
      runFeed(DEFAULT_FEED_SECONDS);
      break;
    }
  }
}

void setupRoutes() {
  server.on("/status", HTTP_GET, handleStatus);
  server.on("/feed", HTTP_POST, handleFeed);
  server.on("/feed", HTTP_OPTIONS, handleOptions);
  server.on("/schedule", HTTP_GET, handleGetSchedule);
  server.on("/schedule", HTTP_POST, handleSetSchedule);
  server.on("/schedule", HTTP_OPTIONS, handleOptions);
}

void setup() {
  Serial.begin(115200);
  pinMode(MOTOR_PIN, OUTPUT);
  digitalWrite(MOTOR_PIN, LOW);

  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  Serial.print("Connecting to WiFi");
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  Serial.println();
  Serial.print("Connected! IP address: ");
  Serial.println(WiFi.localIP());

  configTime(8 * 3600, 0, "pool.ntp.org", "time.nist.gov");

  setupRoutes();
  server.begin();
  Serial.println("HTTP server started");
}

void loop() {
  server.handleClient();
  checkScheduledFeed();
  delay(200);
}
