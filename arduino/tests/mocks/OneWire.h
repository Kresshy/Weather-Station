#ifndef MOCK_ONEWIRE_H
#define MOCK_ONEWIRE_H

#include "Arduino.h"
#include <array>
#include <cstring>

namespace mock_onewire {
inline bool g_present = true;
inline bool g_search_found = true;
inline std::array<byte, 8> g_rom_addr = {0x28, 0xAA, 0xBB, 0xCC, 0x11, 0x22, 0x33, 0x00};
inline std::array<byte, 9> g_scratchpad = {0};
inline int g_read_index = 0;
inline int g_convert_count = 0;
inline int g_last_power_flag = -1;

inline byte computeCrc8(const byte* addr, byte len) {
  byte crc = 0;
  while (len--) {
    byte inbyte = *addr++;
    for (byte i = 8; i; i--) {
      byte mix = (crc ^ inbyte) & 0x01;
      crc >>= 1;
      if (mix) crc ^= 0x8C;
      inbyte >>= 1;
    }
  }
  return crc;
}

inline void setRomAddress(byte family, byte b1 = 0xAA, byte b2 = 0xBB, byte b3 = 0xCC,
                          byte b4 = 0x11, byte b5 = 0x22, byte b6 = 0x33, bool validCrc = true) {
  g_rom_addr = {family, b1, b2, b3, b4, b5, b6, 0x00};
  byte crc = computeCrc8(g_rom_addr.data(), 7);
  g_rom_addr[7] = validCrc ? crc : static_cast<byte>(crc ^ 0xFF);
}

inline void setDs18b20Temp(double celsius, byte cfg = 0x7F, bool validCrc = true) {
  int16_t raw = static_cast<int16_t>(std::lround(celsius * 16.0));
  g_scratchpad = {0};
  g_scratchpad[0] = static_cast<byte>(raw & 0xFF);
  g_scratchpad[1] = static_cast<byte>((raw >> 8) & 0xFF);
  g_scratchpad[4] = cfg;
  byte crc = computeCrc8(g_scratchpad.data(), 8);
  g_scratchpad[8] = validCrc ? crc : static_cast<byte>(crc ^ 0xFF);
}

inline void setDs18s20Temp(double celsius, bool validCrc = true) {
  int16_t wholeDeg = static_cast<int16_t>(std::floor(celsius));
  int16_t halfDeg = wholeDeg * 2;
  int fracSixteenths = static_cast<int>(std::lround((celsius - wholeDeg) * 16.0));
  g_scratchpad = {0};
  g_scratchpad[0] = static_cast<byte>(halfDeg & 0xFF);
  g_scratchpad[1] = static_cast<byte>((halfDeg >> 8) & 0xFF);
  g_scratchpad[6] = static_cast<byte>(12 - fracSixteenths); // count_remain
  g_scratchpad[7] = 0x10;                                   // count_per_c
  byte crc = computeCrc8(g_scratchpad.data(), 8);
  g_scratchpad[8] = validCrc ? crc : static_cast<byte>(crc ^ 0xFF);
}

inline void setRawScratchpad(const std::array<byte, 9>& raw) {
  g_scratchpad = raw;
}

inline void reset() {
  g_present = true;
  g_search_found = true;
  setRomAddress(0x28);
  setDs18b20Temp(22.5);
  g_read_index = 0;
  g_convert_count = 0;
  g_last_power_flag = -1;
}
}  // namespace mock_onewire

class OneWire {
 public:
  explicit OneWire(uint8_t) {}

  bool reset() {
    mock_onewire::g_read_index = 0;
    return mock_onewire::g_present;
  }

  void reset_search() {}

  bool search(byte* newAddr) {
    if (!mock_onewire::g_search_found) return false;
    std::memcpy(newAddr, mock_onewire::g_rom_addr.data(), 8);
    return true;
  }

  void select(const byte*) {}

  void write(byte v, byte power = 0) {
    if (v == 0x44) {
      mock_onewire::g_convert_count++;
      mock_onewire::g_last_power_flag = power;
    } else if (v == 0xBE) {
      mock_onewire::g_read_index = 0;
    }
  }

  byte read() {
    if (mock_onewire::g_read_index < 9) {
      return mock_onewire::g_scratchpad[mock_onewire::g_read_index++];
    }
    return 0xFF;
  }

  static byte crc8(const byte* addr, byte len) {
    return mock_onewire::computeCrc8(addr, len);
  }
};

#endif  // MOCK_ONEWIRE_H
