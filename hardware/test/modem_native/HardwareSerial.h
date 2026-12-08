
#pragma once
#include <Arduino.h>
#include <cassert>

struct HardwareSerial : Stream {
 struct Step { std::string command, response; unsigned long delayMs; };
 std::vector<Step> steps;
 size_t step = 0, cursor = 0;
 std::string input;
 unsigned long readyAt = 0;
 HardwareSerial(int) {}
 void begin(int,int,int,int) {}
 void reset(std::vector<Step> script) {
   steps = script; step = cursor = 0; input.clear(); clockMs = 0;
   Serial.output.clear();
 }
 int available() override { return clockMs >= readyAt && cursor < input.size(); }
 int read() override { return input[cursor++]; }
 void println(const String& command) override {
   assert(step < steps.size());
   const auto& expected = steps[step++];
   assert(std::string(command.c_str()).find(expected.command) == 0);
   input = expected.response;
   cursor = 0;
   readyAt = clockMs + expected.delayMs;
 }
};
