package com.kresshy.weatherstation.weather;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import timber.log.Timber;

import javax.inject.Inject;
import javax.inject.Singleton;

/**
 * Parses raw string messages from the weather station into WeatherData objects. Supports both
 * modern JSON format and legacy space-separated formats.
 */
@Singleton
public class WeatherMessageParser {

    private final Gson gson;

    /**
     * Initializes the parser with a GSON instance for JSON processing.
     *
     * @param gson The GSON instance used for deserialization.
     */
    @Inject
    public WeatherMessageParser(Gson gson) {
        this.gson = gson;
    }

    /**
     * Parses a raw string message received from the hardware sensor. This method is the primary
     * entry point for converting raw communication into domain objects. It automatically handles
     * protocol framing and supports both modern JSON and legacy formats.
     *
     * @param rawData The raw message string from the sensor.
     * @return A parsed WeatherData object, or null if parsing fails or data is invalid.
     */
    public WeatherData parse(String rawData) {
        if (rawData == null || rawData.trim().isEmpty()) {
            return null;
        }

        // 1. Robust Frame Extraction
        // The protocol uses "WS_{DATA}_end" or "start_{DATA}_end".
        // We find the last occurrences to handle cases where multiple frames or junk are in the
        // buffer.
        String pdu = "";
        int endIdx = rawData.lastIndexOf("_end");
        if (endIdx != -1) {
            int startIdx = rawData.lastIndexOf("WS_", endIdx);
            if (startIdx != -1) {
                pdu = rawData.substring(startIdx + 3, endIdx);
            } else {
                startIdx = rawData.lastIndexOf("start_", endIdx);
                if (startIdx != -1) {
                    pdu = rawData.substring(startIdx + 6, endIdx);
                }
            }
        }

        pdu = pdu.trim();
        if (pdu.isEmpty()) {
            // Fallback for extremely legacy formats that might lack framing
            pdu =
                    rawData.trim()
                            .replace("WS_", "")
                            .replace("start_", "")
                            .replace("_end", "")
                            .trim();
        }

        if (pdu.isEmpty()) return null;

        try {
            Timber.d("Parsing cleaned PDU: %s", pdu);

            // 2. Try JSON parsing (Modern format)
            if (pdu.startsWith("{")) {
                try {
                    Measurement measurement = gson.fromJson(pdu, Measurement.class);
                    if (measurement != null && measurement.getWeatherDataForNode(0) != null) {
                        return measurement.getWeatherDataForNode(0);
                    }
                } catch (JsonSyntaxException e) {
                    Timber.w("Failed to parse JSON, falling back to legacy: %s", pdu);
                }
            }

            // 3. Fallback to legacy space-separated format
            return parseLegacy(pdu);

        } catch (Exception e) {
            Timber.e(e, "Error parsing message: %s", rawData);
        }

        return null;
    }

    /** Parses legacy format: "{windSpeed} {temperature}" or "{windSpeed} {temperature} {nodeId}" */
    private WeatherData parseLegacy(String pdu) {
        try {
            // Split by any common delimiter: whitespace, comma, or semicolon.
            // Note: If comma is used as a decimal separator in the locale,
            // this regex will split the number. We rely on the heuristic that
            // the firmware sends dot or space-separated values.
            String[] parts = pdu.split("[\\s,;]+");

            if (parts.length >= 2) {
                Double windSpeed = parseDoubleOrNull(parts[0]);
                Double temperature = parseDoubleOrNull(parts[1]);
                if (windSpeed == null || temperature == null) {
                    return null;
                }

                int nodeId = 0;
                if (parts.length >= 3) {
                    try {
                        nodeId = Integer.parseInt(parts[2].trim());
                    } catch (NumberFormatException ignored) {
                    }
                }

                return new WeatherData(windSpeed, temperature, nodeId);
            }
        } catch (Exception e) {
            Timber.e(e, "Invalid legacy format: %s", pdu);
        }
        return null;
    }

    private Double parseDoubleOrNull(String value) {
        if (value == null) return null;
        try {
            double parsed = Double.parseDouble(value.replace(',', '.'));
            if (Double.isNaN(parsed) || Double.isInfinite(parsed)) {
                return null;
            }
            return parsed;
        } catch (NumberFormatException e) {
            Timber.w("Failed to parse double in legacy message: %s", value);
            return null;
        }
    }
}
