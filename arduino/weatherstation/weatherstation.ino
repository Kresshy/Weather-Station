#include <OneWire.h>
#include <ArduinoJson.h>

/**
 * Weather Station Firmware v2.4
 * Optimized for Arduino Nano / HC-05 & HM-10 Bluetooth
 *
 * High-precision, non-blocking weather monitor designed for
 * custom 4-cup carbon-fiber anemometers with 5-window optical encoders.
 */

// --- Configuration ---
#define PIN_ONEWIRE 5
#define PIN_ANEMOMETER 2
#define BAUDRATE 9600
#define SERIAL_TIMEOUT 300

// --- Timing Constants ---
const unsigned long SAMPLE_INTERVAL_MS = 500UL;       // Steady 2 Hz telemetry & wind sampling
const unsigned long TEMP_CONVERSION_MS = 750UL;       // Full 12-bit DS18B20 conversion time
const unsigned long SENSOR_RETRY_INTERVAL_MS = 5000UL; // Re-scan bus if sensor missing
const unsigned long MIN_PULSE_INTERVAL_US = 400UL;    // EMI / bounce filter (>100 m/s ceiling)

// --- Sensor Objects ---
OneWire oneWire(PIN_ONEWIRE);
// volatile unsigned int prevents overflow at high wind speeds (5 windows/rev, 2 edges/window)
volatile unsigned int pulseCount = 0;
volatile unsigned long lastPulseMicros = 0;

// --- State Variables ---
unsigned long previousMillis = 0;
unsigned long lastTempConversionMillis = 0;
unsigned long lastSensorRetryMillis = 0;
bool conversionInProgress = false;
double lastValidTemp = 20.0;
double lastValidWind = 0.0;
byte sensorAddr[8];
bool isSensorFound = false;
bool isFamilyS20 = false;     // True for DS18S20, False for DS18B20

// --- Calibration Constants (Custom 4-Cup 5-Window Carbon Anemometer) ---
// R = 28.5mm, 4 cups, 5 pulses/rev, K = 2.7
// Formula: v = (Hz * WIND_SCALE) + WIND_OFFSET
// Corrected: 0.097 / 0.85 = 0.114 (to fix 15% under-reporting)
const double WIND_SCALE = 0.114;   // Calculated: 0.114 m/s per pulse/sec
const double WIND_OFFSET = 0.05;   // Tunable: Minimal friction threshold

/**
 * Entry point: Configures hardware pins, serial communication,
 * and initializes the OneWire temperature sensor.
 */
void setup() {
  Serial.begin(BAUDRATE);
  Serial.setTimeout(SERIAL_TIMEOUT);

  // 1. Initialize Anemometer
  // Uses CHANGE interrupt to count both rising and falling edges
  pinMode(PIN_ANEMOMETER, INPUT_PULLUP);
  attachInterrupt(digitalPinToInterrupt(PIN_ANEMOMETER), onWindPulse, CHANGE);

  // 2. Initialize Temperature Sensor
  initializeTemperatureSensor();

  // Complete the first 12-bit conversion once during boot so the very first
  // telemetry frame reports real ambient temperature instead of the 20.0C default
  if (isSensorFound) {
    startTemperatureConversion(millis());
    delay(TEMP_CONVERSION_MS);
    double initialTemp = readTemperatureFromSensor();
    if (!isnan(initialTemp) && initialTemp != 85.0 && initialTemp > -35.0 && initialTemp < 65.0) {
      lastValidTemp = initialTemp;
    }
    startTemperatureConversion(millis());
  } else {
    lastSensorRetryMillis = millis();
  }

  // Reset pulse counter and start timing window cleanly after setup completes
  noInterrupts();
  pulseCount = 0;
  lastPulseMicros = micros();
  interrupts();
  previousMillis = millis();
}

/**
 * Main Loop: Orchestrates the non-blocking sampling cycle.
 * Wind and telemetry run at 500 ms; 12-bit DS18x20 conversions run at 750 ms.
 */
void loop() {
  unsigned long currentMillis = millis();

  // Periodically retry OneWire discovery if no sensor was found at boot
  if (!isSensorFound && (currentMillis - lastSensorRetryMillis >= SENSOR_RETRY_INTERVAL_MS)) {
    lastSensorRetryMillis = currentMillis;
    initializeTemperatureSensor();
    if (isSensorFound) {
      startTemperatureConversion(currentMillis);
    }
  }

  // Check if a 12-bit temperature conversion has completed (non-blocking)
  if (isSensorFound) {
    if (!conversionInProgress) {
      startTemperatureConversion(currentMillis);
    } else if (currentMillis - lastTempConversionMillis >= TEMP_CONVERSION_MS) {
      double newTemp = readTemperatureFromSensor();

      // Sanity Filter: ignore NaN (CRC/bus error), 85.0 (power-on default), out-of-range
      if (!isnan(newTemp) && newTemp != 85.0 && newTemp > -35.0 && newTemp < 65.0) {
        lastValidTemp = newTemp;
      }

      // Start the next 12-bit conversion cycle
      startTemperatureConversion(currentMillis);
    }
  }

  // Check if it's time for the next wind sample & telemetry frame
  if (currentMillis - previousMillis >= SAMPLE_INTERVAL_MS) {
    double timeDeltaSeconds = (currentMillis - previousMillis) / 1000.0;

    // Safety check to prevent division by zero
    if (timeDeltaSeconds < 0.001) timeDeltaSeconds = 0.001;

    // 1. Calculate Wind Speed (Atomic read of pulseCount)
    noInterrupts();
    unsigned int currentPulses = pulseCount;
    pulseCount = 0;
    interrupts();

    // Convert edges (CHANGE) to full pulses and calculate frequency
    double frequency = (currentPulses / 2.0) / timeDeltaSeconds;

    // Apply linear calibration if moving (> 0.01 Hz), otherwise 0
    double wind = (frequency > 0.01) ? (frequency * WIND_SCALE + WIND_OFFSET) : 0.0;

    // Basic noise filtering: speeds > 50m/s are likely electrical noise
    if (wind >= 0 && wind < 50.0) {
      lastValidWind = wind;
    }

    // 2. Transmit the data frame to the Android app
    sendTelemetryPacket(lastValidWind, lastValidTemp);

    // 3. Advance sampling timestamp
    previousMillis = currentMillis;
  }
}

/**
 * Interrupt Service Routine (ISR) triggered by the anemometer.
 * Rejects sub-400us EMI/bounce edges (rollover-safe unsigned subtraction).
 */
void onWindPulse() {
  unsigned long now = micros();
  if (now - lastPulseMicros >= MIN_PULSE_INTERVAL_US) {
    lastPulseMicros = now;
    pulseCount++;
  }
}

/**
 * Scans the OneWire bus for a DS18x20 series sensor.
 */
void initializeTemperatureSensor() {
  oneWire.reset_search();
  if (!oneWire.search(sensorAddr)) {
    Serial.println(F("Status: No OneWire sensors found."));
    oneWire.reset_search();
    isSensorFound = false;
    conversionInProgress = false;
    return;
  }

  if (OneWire::crc8(sensorAddr, 7) != sensorAddr[7]) {
    Serial.println(F("Error: OneWire CRC failed."));
    isSensorFound = false;
    conversionInProgress = false;
    return;
  }

  if (sensorAddr[0] == 0x10) {
    isFamilyS20 = true;
    isSensorFound = true;
    Serial.println(F("Status: DS18S20 detected."));
  } else if (sensorAddr[0] == 0x28) {
    isFamilyS20 = false;
    isSensorFound = true;
    Serial.println(F("Status: DS18B20 detected."));
  } else {
    Serial.println(F("Error: Unsupported OneWire device family."));
    isSensorFound = false;
    conversionInProgress = false;
  }
}

void startTemperatureConversion(unsigned long nowMillis) {
  if (!oneWire.reset()) {
    conversionInProgress = false;
    return;
  }
  oneWire.select(sensorAddr);
  oneWire.write(0x44, 0); // Normal 3-wire power (no parasitic strong pull-up)
  lastTempConversionMillis = nowMillis;
  conversionInProgress = true;
}

double readTemperatureFromSensor() {
  byte data[9];
  if (!oneWire.reset()) {
    return NAN;
  }
  oneWire.select(sensorAddr);
  oneWire.write(0xBE);

  for (int i = 0; i < 9; i++) {
    data[i] = oneWire.read();
  }

  // Validate scratchpad CRC8 to reject EMI corruption or disconnected bus reads
  if (OneWire::crc8(data, 8) != data[8]) {
    return NAN;
  }

  int16_t raw = ((int16_t)data[1] << 8) | data[0];
  if (isFamilyS20) {
    raw = raw << 3;
    if (data[7] == 0x10) {
      raw = (raw & 0xFFF0) + 12 - data[6];
    }
  } else {
    // Mask undefined low bits if sensor is configured for <12-bit resolution
    byte cfg = (data[4] & 0x60);
    if (cfg == 0x00) raw = raw & ~7;       // 9-bit
    else if (cfg == 0x20) raw = raw & ~3;  // 10-bit
    else if (cfg == 0x40) raw = raw & ~1;  // 11-bit
  }
  return (double)raw / 16.0;
}

void sendTelemetryPacket(double wind, double temp) {
  StaticJsonBuffer<200> jsonBuffer;
  JsonObject& root = jsonBuffer.createObject();

  root["version"] = 2;
  root["numberOfNodes"] = 1;

  JsonArray& measurements = root.createNestedArray("measurements");
  JsonObject& m0 = measurements.createNestedObject();
  m0["windSpeed"] = wind;
  m0["temperature"] = temp;
  m0["nodeId"] = 0;

  Serial.print(F("WS_"));
  root.printTo(Serial);
  Serial.println(F("_end"));
}
