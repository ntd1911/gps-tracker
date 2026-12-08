#include <Arduino.h>
#include <Adafruit_GFX.h>
#include <Adafruit_ST7789.h>
#include <SPI.h>
#include <TinyGPS++.h>
#include <HardwareSerial.h>
#include "live_sms.h"

// ======================================================
// GPS
// ======================================================

TinyGPSPlus gps;
HardwareSerial gpsSerial(1);

// ======================================================
// SIM A7680C
// ======================================================

HardwareSerial simSerial(2);
#if CONFIG_IDF_TARGET_ESP32S3
constexpr int SIM_RX = 6, SIM_TX = 7;
#else
constexpr int SIM_RX = 26, SIM_TX = 27;
#endif

// ======================================================
// TFT ST7789
// ======================================================

#define TFT_CS   5
#define TFT_DC   2
#define TFT_RST  4

Adafruit_ST7789 tft = Adafruit_ST7789(TFT_CS, TFT_DC, TFT_RST);

// ======================================================
// ThingSpeak
// ======================================================

String apiKey = "37HU9UXSRTV929ME";

// ======================================================
// Variables
// ======================================================

unsigned long lastScreenUpdate = 0;
unsigned long lastThingSpeak = 0;
unsigned long lastCertificateCheck = 0;
unsigned long lastGpsDiagnostic = 0;

// ======================================================
// Reset TFT
// ======================================================

void resetTFT() {
  pinMode(TFT_RST, OUTPUT);

  digitalWrite(TFT_RST, LOW);
  delay(50);

  digitalWrite(TFT_RST, HIGH);
  delay(150);
}

// ======================================================
// Send AT Command
// ======================================================


bool simReady = false;
const char *uploadStatus = "waiting";
unsigned long lastSimCheck = 0;

void serviceGps() {
  for (int count = 0; count < 256 && gpsSerial.available(); ++count)
    gps.encode(gpsSerial.read());
}

bool checkedAT(const String &command, const char *expected = "",
               unsigned long timeout = 3000) {
  String response;
  bool ok = modemCommand(simSerial, command, response, timeout);
  ok = ok && (!strlen(expected) || response.indexOf(expected) >= 0);
  Serial.println(command + (ok ? " -> OK" : " -> FAILED"));
  if (!ok) Serial.println(response.length() ? response : "No modem response");
  return ok;
}

bool setupSIM() {
  resetModemSession();
  Serial.println("===== SIM CHECK =====");
  if (!checkedAT("AT")) {
    Serial.println("SIM NOT RESPONDING");
    return false;
  }
  if (!checkedAT("ATE0") || !checkedAT("AT+CPIN?", "+CPIN: READY")) return false;
  checkedAT("AT+CSQ");
  // Retain the Vinaphone APN selected for this device.
  if (!checkedAT("AT+CGDCONT=1,\"IP\",\"m3-world\"") ||
      !checkedAT("AT+CGATT=1", "", 15000) ||
      !checkedAT("AT+CGATT?", "+CGATT: 1")) return false;
  Serial.println("===== SIM READY =====");
  return true;
}

bool sendThingSpeak(float lat, float lng, float speed, int sat) {
  uploadStatus = "failed";
  Serial.println("===== SEND THINGSPEAK =====");
  if (!checkedAT("AT")) {
    simReady = false;
    return false;
  }
  // Clear an HTTP session left over after a failed or timed-out request.
  modemOK(simSerial, "AT+HTTPTERM");
  if (!checkedAT("AT+HTTPINIT", "", 15000)) {
    Serial.println("THINGSPEAK FAILED - HTTP initialization");
    return false;
  }
  String url = "http://api.thingspeak.com/update?api_key=" + apiKey +
    "&field1=" + String(lat, 6) + "&field2=" + String(lng, 6) +
    "&field3=" + String(speed, 2) + "&field4=" + String(sat);
  bool success = false;
  int status = 0, length = 0;
  if (!modemOK(simSerial, "AT+HTTPPARA=\"URL\",\"" + url + "\"")) {
    Serial.println("ThingSpeak URL setup failed");
  } else if (httpAction(simSerial, 0, status, length) && status == 200) {
    String body;
    if (httpBody(simSerial, length, body)) {
      body.trim();
      bool digits = body.length() > 0;
      for (unsigned i = 0; i < body.length(); ++i) digits = digits && isdigit(body[i]);
      success = digits && body.toInt() > 0;
      if (success) Serial.println("THINGSPEAK OK - entry ID: " + body);
      else Serial.println("ThingSpeak rejected update (check write key and update interval)");
    } else Serial.println("ThingSpeak response could not be read");
  }
  modemOK(simSerial, "AT+HTTPTERM");
  if (!success) {
    Serial.println("THINGSPEAK FAILED");
  }
  uploadStatus = success ? "sent" : "failed";
  return success;
}

void setup()
{
  Serial.begin(115200);

  // ======================================================
  // GPS UART
  // RX = 16
  // TX = 17
  // ======================================================

  gpsSerial.begin(9600, SERIAL_8N1, 16, 17);

  // ======================================================
  // SIM UART
  // ======================================================

  simSerial.begin(115200, SERIAL_8N1, SIM_RX, SIM_TX);

  // ======================================================
  // TFT
  // ======================================================

  resetTFT();

  tft.init(170, 320);

  tft.setRotation(1);

  tft.fillScreen(ST77XX_BLACK);

  tft.setTextColor(ST77XX_WHITE);

  tft.setTextSize(2);

  tft.setCursor(10, 10);

  tft.println("SYSTEM START");

  delay(3000);

  // ======================================================
  // Setup SIM
  // ======================================================

  simReady = setupSIM();
  lastSimCheck = millis();
  if (simReady && !ensureModemCA(simSerial)) Serial.println("A7680C CA pending");
}

void loop()
{
  if (millis() - lastSimCheck >= 30000) {
    if (simReady) {
      simReady = checkedAT("AT") && checkedAT("AT+CGATT?", "+CGATT: 1");
      if (!simReady) resetModemSession();
    } else simReady = setupSIM();
    lastSimCheck = millis();
  }
  // Certificate setup must progress even while the GPS has no fix.
  if (simReady && millis() - lastCertificateCheck >= 30000) {
    lastCertificateCheck = millis();
    ensureModemCA(simSerial);
  }
  // ======================================================
  // Read GPS
  // ======================================================

  while (gpsSerial.available()) {
    gps.encode(gpsSerial.read());
  }

  if (millis() - lastGpsDiagnostic >= 10000) {
    lastGpsDiagnostic = millis();
    Serial.print("GPS bytes: ");
    Serial.print(gps.charsProcessed());
    Serial.print(" | sentences with fix: ");
    Serial.print(gps.sentencesWithFix());
    Serial.print(" | checksum failures: ");
    Serial.print(gps.failedChecksum());
    Serial.print(" | satellites: ");
    Serial.print(gps.satellites.isValid() ? gps.satellites.value() : 0);
    Serial.print(" | fix: ");
    Serial.println(gps.location.isValid() && gps.location.age() < 5000 ? "fresh" : "waiting");
    if (!simReady) Serial.println("Upload waiting: SIM/network not ready");
    else if (!gps.location.isValid() || gps.location.age() >= 5000)
      Serial.println("Upload waiting: no fresh GPS fix");
    else if (gps.satellites.value() < 4)
      Serial.println("Upload waiting: fewer than 4 satellites");
  }

  // ======================================================
  // Update screen every 1 second
  // ======================================================

  if (millis() - lastScreenUpdate > 1000)
  {
    lastScreenUpdate = millis();

    int sat = gps.satellites.value();

    String status;

    if (!gps.location.isValid() || gps.location.age() >= 5000 || sat == 0) {
      status = "NO SIGNAL";
    }
    else if (sat < 4) {
      status = "WEAK GPS";
    }
    else {
      status = "GPS OK";
    }

    // ======================================================
    // Clear screen
    // ======================================================

    tft.fillScreen(ST77XX_BLACK);

    tft.setTextSize(2);

    // ======================================================
    // Title
    // ======================================================

    tft.setCursor(10, 5);
    tft.println("GPS TRACKER");

    // ======================================================
    // Satellites
    // ======================================================

    tft.setCursor(10, 35);
    tft.print("Sat: ");
    tft.println(sat);

    // ======================================================
    // Status
    // ======================================================

    tft.setCursor(10, 60);
    tft.println(status);

    // ======================================================
    // GPS Valid
    // ======================================================

    if (gps.location.isValid() && gps.location.age() < 5000)
    {
      float lat = gps.location.lat();
      float lng = gps.location.lng();
      float speed = gps.speed.kmph();
      int sat = gps.satellites.value();

      tft.setCursor(10, 85);
      tft.print("Lat:");
      tft.setCursor(65, 85);
      tft.println(lat, 6);

      tft.setCursor(10, 105);
      tft.print("Lng:");

      tft.setCursor(65, 105);
      tft.println(lng, 6);

      tft.setCursor(10, 125);
      tft.print("Speed:");

      tft.setCursor(90, 125);
      tft.print(speed, 2);
      tft.println(" km/h");


      // ======================================================
      // Serial Debug
      // ======================================================

      Serial.print("Lat: ");
      Serial.println(lat, 6);

      Serial.print("Lng: ");
      Serial.println(lng, 6);

      // ======================================================
      // Send ThingSpeak every 20 sec
      // ======================================================

      if (simReady && millis() - lastThingSpeak > 20000 && gps.location.age() < 5000 && sat >= 4)
      {
        lastThingSpeak = millis();

        sendThingSpeak(lat, lng, speed, sat);
        if (simReady) pollSms(simSerial);
        lastThingSpeak = millis();
      }
    }
    else
    {
      tft.setCursor(10, 100);
      tft.println("Waiting GPS...");

    }
    tft.setTextSize(1);
    tft.setCursor(10, 145);
    tft.print("ThingSpeak: ");
    tft.println(uploadStatus);
    tft.setCursor(10, 155);
    tft.println(simReady ? "SIM: network attached" : "SIM: not ready - retrying");
  }
}
