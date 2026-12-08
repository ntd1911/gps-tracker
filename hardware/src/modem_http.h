#pragma once
#include <Arduino.h>

// Keep the GPS UART drained during every modem wait.
void serviceGps();

static bool modemError(const String &line) {
  return line == "ERROR" || line.startsWith("+CME ERROR:") || line.startsWith("+CMS ERROR:");
}

static bool modemLine(Stream &modem, String &line, unsigned long started, unsigned long timeout) {
  line = "";
  while (millis() - started < timeout) {
    serviceGps();
    for (int count = 0; count < 256 && modem.available(); ++count) {
      char c = modem.read();
      if (c == '\n') {
        line.trim();
        return true;
      }
      if (line.length() < 512) line += c;
    }
    delay(1);
  }
  return false;
}

static String modemUntil(Stream &modem, const char *marker, unsigned long timeout) {
  String reply;
  unsigned long started = millis();
  while (millis() - started < timeout) {
    serviceGps();
    for (int count = 0; count < 256 && modem.available(); ++count) {
      reply += char(modem.read());
      if (reply.endsWith(marker) || reply.endsWith("ERROR\r\n") ||
          ((reply.indexOf("+CME ERROR:") >= 0 || reply.indexOf("+CMS ERROR:") >= 0) &&
           reply.endsWith("\r\n"))) return reply;
      if (reply.length() > 2048) reply.remove(0, 1024);
    }
    delay(1);
  }
  return reply;
}

static bool modemCommand(Stream &modem, const String &cmd, String &response,
                         unsigned long timeout = 3000) {
  // Consume trailing unsolicited data from the previous transaction.
  for (int count = 0; count < 2048 && modem.available(); ++count) modem.read();
  modem.println(cmd);
  response = modemUntil(modem, "OK\r\n", timeout);
  return response.endsWith("OK\r\n");
}

static bool modemOK(Stream &modem, const String &cmd) {
  String response;
  return modemCommand(modem, cmd, response);
}

static bool httpAction(Stream &modem, int method, int &status, int &length) {
  modem.println("AT+HTTPACTION=" + String(method));
  unsigned long started = millis();
  String line;
  while (modemLine(modem, line, started, 120000)) {
    if (modemError(line)) {
      Serial.println("HTTP action failed: " + line);
      return false;
    }
    int receivedMethod;
    if (sscanf(line.c_str(), "+HTTPACTION: %d,%d,%d", &receivedMethod, &status, &length) == 3 &&
        receivedMethod == method) {
      Serial.println("HTTP status: " + String(status) + ", bytes: " + String(length));
      return true;
    }
  }
  Serial.println("HTTP action timeout");
  return false;
}

static bool httpBody(Stream &modem, int length, String &body) {
  if (length <= 0 || length > 250) return false;
  body = "";
  modem.println("AT+HTTPREAD=0," + String(length));
  unsigned long started = millis();
  String line;
  bool received = false;
  while (modemLine(modem, line, started, 15000)) {
    if (modemError(line)) return false;
    if (received && (line == "+HTTPREAD: 0" || line == "OK")) return true;
    if (line.startsWith("+HTTPREAD:")) {
      int size = line.substring(line.lastIndexOf(',') >= 0 ?
                               line.lastIndexOf(',') + 1 : line.indexOf(':') + 1).toInt();
      if (size != length || received) return false;
      while (body.length() < size && millis() - started < 15000) {
        serviceGps();
        if (modem.available()) body += char(modem.read());
        else delay(1);
      }
      if (body.length() != size) return false;
      received = true;
    }
  }
  return false;
}
