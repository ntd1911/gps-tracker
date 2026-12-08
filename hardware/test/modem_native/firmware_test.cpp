
#include <cassert>
#include <iostream>
#include "../../src/main.cpp"

using Step = HardwareSerial::Step;

std::vector<Step> upload(const char* body, const char* status = "OK\r\n+HTTPACTION: 0,200,3\r\n") {
 return {
  {"AT", "OK\r\n", 0},
  {"AT+HTTPTERM", "ERROR\r\n", 0},
  {"AT+HTTPINIT", "OK\r\n", 0},
  {"AT+HTTPPARA", "OK\r\n", 0},
  {"AT+HTTPACTION=0", status, 9000},
  {"AT+HTTPREAD=0,", body, 0},
  {"AT+HTTPTERM", "OK\r\n", 0}
 };
}

int main() {
 simSerial.reset({{"AT", "", 0}});
 assert(!setupSIM());
 assert(Serial.output.find("SIM READY") == std::string::npos);
 assert(Serial.output.find("SIM NOT RESPONDING") != std::string::npos);

 simSerial.reset({
  {"AT", "OK\r\n", 0}, {"ATE0", "OK\r\n", 0},
  {"AT+CPIN?", "+CPIN: SIM PIN\r\nOK\r\n", 0}
 });
 assert(!setupSIM());
 assert(Serial.output.find("SIM READY") == std::string::npos);

 std::vector<Step> ready = {
  {"AT", "OK\r\n", 0}, {"ATE0", "OK\r\n", 0},
  {"AT+CPIN?", "+CPIN: READY\r\nOK\r\n", 0},
  {"AT+CSQ", "+CSQ: 21,99\r\nOK\r\n", 0},
  {"AT+CGDCONT", "OK\r\n", 0},
  {"AT+CGATT=1", "OK\r\n", 0},
  {"AT+CGATT?", "+CGATT: 1\r\nOK\r\n", 0}
 };
 simSerial.reset(ready);
 assert(setupSIM());
 assert(Serial.output.find("SIM READY") != std::string::npos);

 ready.back().response = "+CGATT: 0\r\nOK\r\n";
 simSerial.reset(ready);
 assert(!setupSIM());
 assert(Serial.output.find("SIM READY") == std::string::npos);

 simReady = true;
 simSerial.reset(upload("OK\r\n+HTTPREAD: 3\r\n743\r\n+HTTPREAD: 0\r\n"));
 assert(sendThingSpeak(21,105,4.5,8));
 assert(Serial.output.find("entry ID: 743") != std::string::npos);
 assert(simSerial.step == simSerial.steps.size());

 simSerial.reset(upload("OK\r\n+HTTPREAD: 1\r\n0\r\n+HTTPREAD: 0\r\n",
                         "OK\r\n+HTTPACTION: 0,200,1\r\n"));
 assert(!sendThingSpeak(21,105,4.5,8));
 assert(simReady); // Server rejection does not imply SIM disconnection.
 assert(std::string(uploadStatus) == "failed");
 assert(Serial.output.find("THINGSPEAK OK") == std::string::npos);

 simSerial.reset(upload("OK\r\n+HTTPREAD: 3\r\n74"));
 assert(!sendThingSpeak(21,105,4.5,8));
 assert(Serial.output.find("THINGSPEAK OK") == std::string::npos);

 auto failure = upload("");
 failure[4].response = "OK\r\n+HTTPACTION: 0,601,0\r\n";
 failure.erase(failure.begin()+5);
 simSerial.reset(failure);
 assert(!sendThingSpeak(21,105,4.5,8));
 assert(simSerial.step == simSerial.steps.size());
 assert(simReady);

 simSerial.reset({
  {"AT", "OK\r\n", 0},
  {"AT+HTTPTERM", "OK\r\n", 0},
  {"AT+HTTPINIT", "ERROR\r\n", 0}
 });
 assert(!sendThingSpeak(21,105,4.5,8));
 assert(simReady);

 simSerial.reset({{"AT", "", 0}});
 assert(!sendThingSpeak(21,105,4.5,8));
 assert(!simReady);

 std::cout << "10 firmware flow tests passed\n";
}
