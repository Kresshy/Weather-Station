package com.kresshy.weatherstation.bluetooth;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.*;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Build;

import androidx.test.core.app.ApplicationProvider;

import com.kresshy.weatherstation.connection.ConnectionState;
import com.kresshy.weatherstation.connection.HardwareEventListener;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.S)
public class BleConnectionTest {

    private Context context;
    @Mock private HardwareEventListener listener;
    @Mock private BluetoothDevice bluetoothDevice;

    private BleConnection bleConnection;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        context = ApplicationProvider.getApplicationContext();
        bleConnection = new BleConnection(context);
    }

    @Test
    public void start_updatesStateToDisconnected() {
        bleConnection.start(listener);
        assertEquals(ConnectionState.disconnected, bleConnection.getState());
        verify(listener).onConnectionStateChange(ConnectionState.disconnected);
    }

    @Test
    public void stop_updatesStateToStopped() {
        bleConnection.start(listener);
        bleConnection.stop();
        assertEquals(ConnectionState.stopped, bleConnection.getState());
        verify(listener).onConnectionStateChange(ConnectionState.stopped);
    }

    @Test
    public void staleGattDisconnect_doesNotClobberActiveConnection() throws Exception {
        bleConnection.start(listener);

        android.bluetooth.BluetoothGatt activeGatt = mock(android.bluetooth.BluetoothGatt.class);
        android.bluetooth.BluetoothGatt staleGatt = mock(android.bluetooth.BluetoothGatt.class);
        BluetoothDevice dev = mock(BluetoothDevice.class);
        when(dev.getAddress()).thenReturn("AA:BB:CC:DD:EE:FF");
        when(staleGatt.getDevice()).thenReturn(dev);

        java.lang.reflect.Field gattField = BleConnection.class.getDeclaredField("bluetoothGatt");
        gattField.setAccessible(true);
        gattField.set(bleConnection, activeGatt);

        java.lang.reflect.Field stateField = BleConnection.class.getDeclaredField("state");
        stateField.setAccessible(true);
        stateField.set(bleConnection, ConnectionState.connected);

        java.lang.reflect.Field cbField = BleConnection.class.getDeclaredField("gattCallback");
        cbField.setAccessible(true);
        android.bluetooth.BluetoothGattCallback cb =
                (android.bluetooth.BluetoothGattCallback) cbField.get(bleConnection);

        cb.onConnectionStateChange(
                staleGatt,
                android.bluetooth.BluetoothGatt.GATT_SUCCESS,
                android.bluetooth.BluetoothProfile.STATE_DISCONNECTED);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        assertEquals(ConnectionState.connected, bleConnection.getState());
    }

    @Test
    public void failedServiceDiscovery_transitionsToDisconnected() throws Exception {
        bleConnection.start(listener);
        android.bluetooth.BluetoothGatt gatt = mock(android.bluetooth.BluetoothGatt.class);

        java.lang.reflect.Field gattField = BleConnection.class.getDeclaredField("bluetoothGatt");
        gattField.setAccessible(true);
        gattField.set(bleConnection, gatt);

        java.lang.reflect.Field stateField = BleConnection.class.getDeclaredField("state");
        stateField.setAccessible(true);
        stateField.set(bleConnection, ConnectionState.connecting);

        java.lang.reflect.Field cbField = BleConnection.class.getDeclaredField("gattCallback");
        cbField.setAccessible(true);
        android.bluetooth.BluetoothGattCallback cb =
                (android.bluetooth.BluetoothGattCallback) cbField.get(bleConnection);

        cb.onServicesDiscovered(gatt, android.bluetooth.BluetoothGatt.GATT_FAILURE);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        assertEquals(ConnectionState.disconnected, bleConnection.getState());
    }
}
