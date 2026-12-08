
#pragma once
#include <string>
#include <cstdlib>
#include <cstdio>
#include <cctype>
#include <cstdint>
#include <cstring>
#include <vector>
#include <utility>
class String {
 std::string value;
public:
 String(const char* s=""):value(s){}
 String(const std::string& s):value(s){}
 String(float n, int precision = 2): value(std::to_string(n)) {}
 String(double n, int precision = 2): value(std::to_string(n)) {}
 String(int n):value(std::to_string(n)){}
 char operator[](size_t i) const { return value[i]; }
 String substring(int a, int b) const { return value.substr(a, b-a); }
 int indexOf(char c, int start) const {
   auto pos = value.find(c, start);
   return pos == std::string::npos ? -1 : int(pos);
 }
 bool operator==(const String& other) const { return value == other.value; }
 const char* c_str() const {return value.c_str();}
 size_t length() const {return value.size();}
 void trim(){auto a=value.find_first_not_of(" \r\n\t"); if(a==std::string::npos){value.clear();return;} value=value.substr(a,value.find_last_not_of(" \r\n\t")-a+1);}
 bool startsWith(const char* s) const{return value.find(s)==0;}
 bool endsWith(const char* s) const{std::string t(s); return value.size()>=t.size()&&value.compare(value.size()-t.size(),t.size(),t)==0;}
 int indexOf(const char* s) const {auto p=value.find(s);return p==std::string::npos?-1:int(p);}
 int indexOf(char c) const{auto p=value.find(c);return p==std::string::npos?-1:int(p);}
 int lastIndexOf(char c) const{auto p=value.rfind(c);return p==std::string::npos?-1:int(p);}
 String substring(int a) const{return value.substr(a);}
 int toInt() const{return std::atoi(value.c_str());}
 void remove(int a,int n){value.erase(a,n);}
 String& operator+=(char c){value+=c;return *this;}
 bool operator==(const char* s)const{return value==s;}
 friend String operator+(const String&a,const String&b){return a.value+b.value;}
};
inline unsigned long clockMs=0;
inline unsigned long millis(){return clockMs;}
inline void delay(int n){clockMs+=n;}
struct Stream {
 virtual int available()=0;
 virtual int read()=0;
 virtual void print(const String&) {}
 virtual void write(int) {}
 virtual void write(const uint8_t*, size_t) {}
 virtual void println(const String&)=0;
};

struct Console {
 void println(double value, int digits) { println(String(value, digits)); }
 std::string output;
 void begin(int) {}
 void print(const String& text) { output += text.c_str(); }
 void println(const String& text) { output += text.c_str(); output += "\n"; }
 void println() { output += "\n"; }
};
inline Console Serial;
#define OUTPUT 1
#define LOW 0
#define HIGH 1
#define SERIAL_8N1 0
inline void pinMode(int,int) {}
inline void digitalWrite(int,int) {}
