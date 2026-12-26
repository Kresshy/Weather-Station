#include "Arduino.h"
#include "OneWire.h"
#include "ArduinoJson.h"

#include <cassert>
#include <cmath>
#include <iostream>
#include <string>

// Forward declarations matching Arduino IDE auto-prototyping
void onWindPulse();
void initializeTemperatureSensor();
void startTemperatureConversion(unsigned long nowMillis);
double readTemperatureFromSensor();
void sendTelemetryPacket(double wind, double temp);

// Include the actual firmware sketch under test
#include "../weatherstation/weatherstation.ino"

static void resetFirmwareState() {
  mock_arduino::reset();
  mock_onewire::reset();
  pulseCount = 0;
  lastPulseMicros = 0;
  previousMillis = 0;
  lastTempConversionMillis = 0;
  lastSensorRetryMillis = 0;
  conversionInProgress = false;
  lastValidTemp = 20.0;
  lastValidWind = 0.0;
  isSensorFound = false;
  isFamilyS20 = false;
}

static bool approxEqual(double a, double b, double eps = 0.02) {
  return std::fabs(a - b) <= eps;
}

static void test_setupCompletesInitialConversionAndAvoidsFake20C() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(5.25);

  setup();

  assert(isSensorFound);
  assert(!isFamilyS20);
  assert(approxEqual(lastValidTemp, 5.25));
  assert(mock_onewire::g_last_power_flag == 0); // 3-wire power, no parasitic pull-up
  assert(mock_onewire::g_convert_count == 2);   // initial + next cycle started

  // First telemetry frame at +500ms must report 5.25C, NOT 20.0C
  mock_arduino::g_serial_output.clear();
  mock_arduino::advanceMillis(500);
  loop();

  assert(mock_arduino::g_serial_output.find("WS_{") != std::string::npos);
  assert(mock_arduino::g_serial_output.find("\"temperature\":5.25") != std::string::npos);
  assert(mock_arduino::g_serial_output.find("_end") != std::string::npos);
}

static void test_windSpeedCalibrationBenchTest10Hz() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(22.0);
  setup();
  mock_arduino::g_serial_output.clear();

  // 10 Hz = 10 pulses/sec = 20 edges/sec -> 10 edges in 500 ms (50 ms apart)
  for (int i = 0; i < 10; ++i) {
    mock_arduino::advanceMillis(50);
    onWindPulse();
  }
  loop();

  // Expected: 10 Hz * 0.114 + 0.05 = 1.19 m/s
  assert(approxEqual(lastValidWind, 1.19, 0.01));
}

static void test_windSpeedStationaryReportsZeroWithoutOffset() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(22.0);
  setup();

  mock_arduino::advanceMillis(500);
  loop();

  assert(approxEqual(lastValidWind, 0.0, 0.0001));
}

static void test_windIsrRejectsSub400usEmiGlitchesAndHandlesRollover() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(22.0);
  setup();

  // Rapid 100us EMI bursts should be ignored
  mock_arduino::g_micros = 10000;
  lastPulseMicros = 10000;
  pulseCount = 0;
  mock_arduino::g_micros = 10100;
  onWindPulse();
  mock_arduino::g_micros = 10350;
  onWindPulse();
  assert(pulseCount == 0);

  // Valid edge at +450us should count
  mock_arduino::g_micros = 10450;
  onWindPulse();
  assert(pulseCount == 1);

  // Rollover safety across 32-bit unsigned long wrap
  lastPulseMicros = ~0UL - 200UL;
  mock_arduino::g_micros = 300UL; // elapsed = 501us >= 400us
  onWindPulse();
  assert(pulseCount == 2);
}

static void test_decoupled750msConversionNotAbortedAt500ms() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(21.0);
  setup();
  int conversionsAfterSetup = mock_onewire::g_convert_count;

  // Sensor now reads 23.5C, but at +500ms conversion isn't done yet
  mock_onewire::setDs18b20Temp(23.5);
  mock_arduino::advanceMillis(500);
  loop();
  assert(mock_onewire::g_convert_count == conversionsAfterSetup); // NOT aborted!
  assert(approxEqual(lastValidTemp, 21.0));

  // At +750ms total (+250ms more), conversion finishes and reads 23.5C
  mock_arduino::advanceMillis(250);
  loop();
  assert(mock_onewire::g_convert_count == conversionsAfterSetup + 1);
  assert(approxEqual(lastValidTemp, 23.5));
}

static void test_crcAndPresenceRejectCorruptedAndDisconnectedReads() {
  resetFirmwareState();
  mock_onewire::setDs18b20Temp(24.0);
  setup();

  // All-0x00 disconnected bus (previously produced 0.0C!)
  mock_onewire::setRawScratchpad({0, 0, 0, 0, 0, 0, 0, 0, 0});
  mock_onewire::g_present = false;
  mock_arduino::advanceMillis(750);
  loop();
  assert(approxEqual(lastValidTemp, 24.0));

  // All-0xFF corrupted bus (bad CRC, previously produced -0.0625C!)
  mock_onewire::g_present = true;
  mock_onewire::setRawScratchpad({0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF});
  mock_arduino::advanceMillis(750);
  loop();
  assert(approxEqual(lastValidTemp, 24.0));

  // Power-on reset 85.0C (valid CRC, rejected by sanity filter)
  mock_onewire::setDs18b20Temp(85.0, 0x7F, true);
  mock_arduino::advanceMillis(750);
  loop();
  assert(approxEqual(lastValidTemp, 24.0));

  // Negative winter temp -5.25C (valid CRC, accepted!)
  mock_onewire::setDs18b20Temp(-5.25, 0x7F, true);
  mock_arduino::advanceMillis(750);
  loop();
  assert(approxEqual(lastValidTemp, -5.25));
}

static void test_sensorAutoRecoveryWhenMissingAtBoot() {
  resetFirmwareState();
  mock_onewire::g_search_found = false;
  setup();
  assert(!isSensorFound);

  // Plug sensor in after boot; after 5000ms retry discovers it
  mock_onewire::g_search_found = true;
  mock_onewire::setDs18b20Temp(18.75);
  mock_arduino::advanceMillis(5000);
  loop();
  assert(isSensorFound);

  // After 750ms conversion completes, real temperature is read
  mock_arduino::advanceMillis(750);
  loop();
  assert(approxEqual(lastValidTemp, 18.75));
}

static void test_ds18s20AndUnsupportedFamilyHandling() {
  resetFirmwareState();
  mock_onewire::setRomAddress(0x10); // DS18S20
  mock_onewire::setDs18s20Temp(19.5);
  setup();
  assert(isSensorFound);
  assert(isFamilyS20);
  assert(approxEqual(lastValidTemp, 19.5));

  resetFirmwareState();
  mock_onewire::setRomAddress(0x99); // Unknown family
  setup();
  assert(!isSensorFound);
}

int main() {
  test_setupCompletesInitialConversionAndAvoidsFake20C();
  test_windSpeedCalibrationBenchTest10Hz();
  test_windSpeedStationaryReportsZeroWithoutOffset();
  test_windIsrRejectsSub400usEmiGlitchesAndHandlesRollover();
  test_decoupled750msConversionNotAbortedAt500ms();
  test_crcAndPresenceRejectCorruptedAndDisconnectedReads();
  test_sensorAutoRecoveryWhenMissingAtBoot();
  test_ds18s20AndUnsupportedFamilyHandling();

  std::cout << "All 8 Arduino firmware tests passed!" << std::endl;
  return 0;
}
