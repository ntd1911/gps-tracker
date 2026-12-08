
#include "Arduino.h"
#include <cassert>
#include <iostream>
#include "../../src/modem_http.h"
int gpsReads=0;
void serviceGps(){++gpsReads;}
struct FakeModem:Stream {
 std::string response, command; size_t cursor=0; unsigned long readyAt; bool sent=false;
 FakeModem(const char* data,unsigned long after=0):response(data),readyAt(after){clockMs=0;gpsReads=0;}
 int available()override{return sent&&clockMs>=readyAt&&cursor<response.size();}
 int read()override{return response[cursor++];}
 void println(const String&s)override{command=s.c_str();sent=true;}
};
int main(){
 int status=0,length=0; String body;
 {FakeModem m("OK\r\n+HTTPACTION: 0,200,3\r\n",9000);
 assert(httpAction(m,0,status,length)&&status==200&&length==3&&gpsReads>100);
 assert(m.command=="AT+HTTPACTION=0");}
 {FakeModem m("\r\nERROR\r\n");assert(!httpAction(m,0,status,length));}
 {FakeModem m("\r\n+CME ERROR: 3\r\n");assert(!httpAction(m,0,status,length));}
 {FakeModem m("");assert(!httpAction(m,0,status,length)&&clockMs>=120000);}
 {FakeModem m("OK\r\n+HTTPACTION: 0,601,0\r\n");assert(httpAction(m,0,status,length)&&status==601);}
 {FakeModem m("OK\r\n+HTTPREAD: 3\r\n743\r\n+HTTPREAD: 0\r\n");
 assert(httpBody(m,3,body)&&body=="743");assert(m.cursor==m.response.size());assert(m.command=="AT+HTTPREAD=0,3");}
 {FakeModem m("+HTTPREAD: DATA,3\r\n743\r\nOK\r\n");assert(httpBody(m,3,body)&&body=="743");}
 {FakeModem m("OK\r\n+HTTPREAD: 3\r\n74");assert(!httpBody(m,3,body));}
 {FakeModem m("OK\r\n+HTTPREAD: 4\r\n7430");assert(!httpBody(m,3,body));}
 {FakeModem m("ERROR\r\n");assert(!httpBody(m,3,body));}
 {FakeModem m("OK\r\n+HTTPREAD: 1\r\n0\r\n+HTTPREAD: 0\r\n");assert(httpBody(m,1,body)&&body=="0");}
 {FakeModem m("");String r;assert(!modemCommand(m,"AT",r)&&r.length()==0);}
 {FakeModem m("+CPIN: SIM PIN\r\nOK\r\n");String r;assert(modemCommand(m,"AT+CPIN?",r)&&r.indexOf("+CPIN: READY")==-1);}
 std::cout<<"13 modem transcript tests passed\n";
}
