
#pragma once
struct Datum {
 bool isValid() { return false; }
 unsigned long age() { return 0; }
 double lat() { return 0; }
 double lng() { return 0; }
 double kmph() { return 0; }
 int value() { return 0; }
};
struct TinyGPSPlus {
 Datum location, speed, satellites;
 void encode(int) {}
 int charsProcessed() { return 0; }
 int sentencesWithFix() { return 0; }
 int failedChecksum() { return 0; }
};
