#ifndef MOCK_ARDUINO_H
#define MOCK_ARDUINO_H

#include <cmath>
#include <cstdint>
#include <iomanip>
#include <sstream>
#include <string>

using byte = uint8_t;
using std::isnan;

#define INPUT_PULLUP 2
#define CHANGE 1
#define F(s) (s)

namespace mock_arduino {
inline unsigned long g_millis = 0;
inline unsigned long g_micros = 0;
inline std::string g_serial_output;
inline void (*g_attached_isr)() = nullptr;
inline int g_interrupt_pin = -1;

inline void reset() {
  g_millis = 0;
  g_micros = 0;
  g_serial_output.clear();
  g_attached_isr = nullptr;
  g_interrupt_pin = -1;
}

inline void advanceMillis(unsigned long ms) {
  g_millis += ms;
  g_micros += ms * 1000UL;
}
}  // namespace mock_arduino

inline unsigned long millis() { return mock_arduino::g_millis; }
inline unsigned long micros() { return mock_arduino::g_micros; }
inline void delay(unsigned long ms) { mock_arduino::advanceMillis(ms); }
inline void pinMode(int, int) {}
inline int digitalPinToInterrupt(int pin) { return pin; }
inline void attachInterrupt(int interruptNum, void (*isr)(), int) {
  mock_arduino::g_interrupt_pin = interruptNum;
  mock_arduino::g_attached_isr = isr;
}
inline void noInterrupts() {}
inline void interrupts() {}

class MockSerial {
 public:
  void begin(unsigned long) {}
  void setTimeout(unsigned long) {}
  void print(const char* s) { mock_arduino::g_serial_output += s; }
  void print(const std::string& s) { mock_arduino::g_serial_output += s; }
  void println(const char* s) {
    mock_arduino::g_serial_output += s;
    mock_arduino::g_serial_output += "\n";
  }
  void println(const std::string& s) {
    mock_arduino::g_serial_output += s;
    mock_arduino::g_serial_output += "\n";
  }
};

inline MockSerial Serial;

#endif  // MOCK_ARDUINO_H
