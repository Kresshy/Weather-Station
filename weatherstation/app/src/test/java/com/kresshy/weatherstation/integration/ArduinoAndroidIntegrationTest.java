package com.kresshy.weatherstation.integration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Looper;

import androidx.lifecycle.MutableLiveData;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.google.gson.Gson;
import com.kresshy.weatherstation.bluetooth.BleConnection;
import com.kresshy.weatherstation.bluetooth.WeatherBluetoothManager;
import com.kresshy.weatherstation.bluetooth.WeatherConnectionControllerImpl;
import com.kresshy.weatherstation.connection.ConnectionManager;
import com.kresshy.weatherstation.domain.GetWeatherUiStateUseCase;
import com.kresshy.weatherstation.repository.WeatherRepository;
import com.kresshy.weatherstation.repository.WeatherRepositoryImpl;
import com.kresshy.weatherstation.weather.ThermalAnalyzer;
import com.kresshy.weatherstation.weather.WeatherMessageParser;
import com.kresshy.weatherstation.weather.WeatherUiState;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/**
 * End-to-end integration tests exercising the real byte-level pipeline from Arduino v2.4 serial
 * frames through {@link BleConnection}, {@link WeatherConnectionControllerImpl}, {@link
 * WeatherRepositoryImpl}, {@link WeatherMessageParser}, {@link ThermalAnalyzer}, and {@link
 * GetWeatherUiStateUseCase}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
public class ArduinoAndroidIntegrationTest {

    private Context context;
    private SharedPreferences sharedPreferences;
    private BleConnection bleConnection;
    private WeatherConnectionControllerImpl controller;
    private WeatherRepositoryImpl repository;
    private GetWeatherUiStateUseCase uiStateUseCase;
    private BluetoothGattCallback gattCallback;
    private BluetoothGatt mockGatt;
    private BluetoothGattCharacteristic mockChar;

    @Before
    public void setUp() throws Exception {
        context = ApplicationProvider.getApplicationContext();
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context);
        sharedPreferences
                .edit()
                .clear()
                .putBoolean(WeatherRepository.PREF_LAUNCH_DETECTOR_ENABLED, true)
                .putString(WeatherRepository.PREF_LAUNCH_DETECTOR_SENSITIVITY, "1.0")
                .putString("pref_interval", "300")
                .commit();

        bleConnection = new BleConnection(context);
        ConnectionManager connectionManager = new ConnectionManager(bleConnection);

        WeatherBluetoothManager mockBtManager = mock(WeatherBluetoothManager.class);
        when(mockBtManager.getDiscoveredDevices())
                .thenReturn(new MutableLiveData<>(new ArrayList<>()));
        when(mockBtManager.getDiscoveryStatus()).thenReturn(new MutableLiveData<>(""));
        when(mockBtManager.isDiscovering()).thenReturn(new MutableLiveData<>(false));
        when(mockBtManager.getBluetoothState())
                .thenReturn(new MutableLiveData<>(BluetoothAdapter.STATE_ON));

        controller =
                new WeatherConnectionControllerImpl(
                        context, connectionManager, null, mockBtManager, sharedPreferences);
        repository =
                new WeatherRepositoryImpl(
                        context,
                        new ThermalAnalyzer(),
                        new WeatherMessageParser(new Gson()),
                        sharedPreferences,
                        controller);
        uiStateUseCase = new GetWeatherUiStateUseCase(repository, controller);
        uiStateUseCase.execute().observeForever(state -> {});

        Field cbField = BleConnection.class.getDeclaredField("gattCallback");
        cbField.setAccessible(true);
        gattCallback = (BluetoothGattCallback) cbField.get(bleConnection);

        mockGatt = mock(BluetoothGatt.class);
        BluetoothDevice mockDevice = mock(BluetoothDevice.class);
        when(mockDevice.getAddress()).thenReturn("D4:36:39:91:A2:10");
        when(mockGatt.getDevice()).thenReturn(mockDevice);
        Field gattField = BleConnection.class.getDeclaredField("bluetoothGatt");
        gattField.setAccessible(true);
        gattField.set(bleConnection, mockGatt);

        mockChar = mock(BluetoothGattCharacteristic.class);
    }

    private void sendAs20ByteBleChunks(String payload) {
        byte[] all = payload.getBytes(StandardCharsets.UTF_8);
        for (int offset = 0; offset < all.length; offset += 20) {
            int len = Math.min(20, all.length - offset);
            byte[] chunk = new byte[len];
            System.arraycopy(all, offset, chunk, 0, len);
            gattCallback.onCharacteristicChanged(mockGatt, mockChar, chunk);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }

    @Test
    public void arduinoBootNoiseAnd20ByteBleChunks_reassembleIntoValidUiState() {
        String stream =
                "Status: DS18B20 detected.\n"
                    + "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":1.19,\"temperature\":22.50,\"nodeId\":0}]}_end\n";

        sendAs20ByteBleChunks(stream);

        WeatherUiState state = uiStateUseCase.execute().getValue();
        assertNotNull(state);
        assertNotNull(state.getLatestData());
        assertEquals(1.19, state.getLatestData().getWindSpeed(), 0.001);
        assertEquals(22.50, state.getLatestData().getTemperature(), 0.001);
    }

    @Test
    public void arduinoThermalPulseWithBleRssi_drivesLaunchDecisionEndToEnd() {
        gattCallback.onReadRemoteRssi(mockGatt, -62, BluetoothGatt.GATT_SUCCESS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();

        for (int i = 0; i <= 20; i++) {
            double wind = 5.0 - (i * 0.2);
            double temp = 22.0 + (i * 0.2);
            String frame =
                    String.format(
                            Locale.US,
                            "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":%.2f,\"temperature\":%.2f,\"nodeId\":0}]}_end\n",
                            wind,
                            temp);
            sendAs20ByteBleChunks(frame);
        }

        WeatherUiState state = uiStateUseCase.execute().getValue();
        assertNotNull(state);
        assertEquals(WeatherRepository.LaunchDecision.LAUNCH, state.getLaunchDecision());
        assertTrue("Expected thermalScore >= 70", state.getThermalScore() >= 70);
        assertEquals(-62, state.getLatestData().getRssi());
    }

    @Test
    public void incompleteJsonAndDs18b20ErrorMidStream_doNotCorruptHistory() {
        sendAs20ByteBleChunks(
                "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":2.50,\"temperature\":24.00,\"nodeId\":0}]}_end\n");
        // Incomplete JSON missing temperature (must NOT become 0.0)
        sendAs20ByteBleChunks(
                "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":2.50,\"nodeId\":0}]}_end\n");
        // DS18B20 power-on reset error
        sendAs20ByteBleChunks(
                "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":2.50,\"temperature\":85.00,\"nodeId\":0}]}_end\n");

        assertEquals(1, repository.getHistoricalWeatherData().size());
        assertEquals(24.0, repository.getHistoricalWeatherData().get(0).getTemperature(), 0.001);
    }

    @Test
    public void reconnectToNewStation_resetsOutlierAnchorAndAcceptsNewAmbientTemp() {
        sendAs20ByteBleChunks(
                "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":2.0,\"temperature\":5.0,\"nodeId\":0}]}_end\n");
        assertEquals(
                5.0, uiStateUseCase.execute().getValue().getLatestData().getTemperature(), 0.001);

        // Simulate new session connected
        repository.onConnected();

        sendAs20ByteBleChunks(
                "WS_{\"version\":2,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":2.0,\"temperature\":26.0,\"nodeId\":0}]}_end\n");
        assertEquals(
                26.0, uiStateUseCase.execute().getValue().getLatestData().getTemperature(), 0.001);
    }
}
