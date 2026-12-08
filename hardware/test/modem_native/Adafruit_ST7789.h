
#pragma once
#define ST77XX_BLACK 0
#define ST77XX_WHITE 1
struct Adafruit_ST7789 {
 Adafruit_ST7789(int,int,int) {}
 void init(int,int) {}
 void setRotation(int) {}
 void fillScreen(int) {}
 void setTextColor(int) {}
 void setTextSize(int) {}
 void setCursor(int,int) {}
 template<typename T> void print(T) {}
 template<typename T> void println(T) {}
 template<typename T> void print(T,int) {}
 template<typename T> void println(T,int) {}
};
