
#pragma once
struct Preferences {
 bool begin(const char*, bool) { return true; }
 String getString(const char*, const char*) { return ""; }
 bool putString(const char*, const String&) { return true; }
 void remove(const char*) {}
};
