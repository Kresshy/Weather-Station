package com.kresshy.weatherstation.bluetooth;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;

import androidx.annotation.NonNull;

import com.kresshy.weatherstation.connection.Connection;
import com.kresshy.weatherstation.connection.ConnectionState;
import com.kresshy.weatherstation.connection.HardwareEventListener;
import com.kresshy.weatherstation.util.PermissionHelper;

import timber.log.Timber;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import javax.inject.Inject;

/**
 * Manages Bluetooth Low Energy (BLE) connections to the Weather Station. Supports standard Nordic
 * UART service (NUS) and other common BLE-to-Serial modules via dynamic property-based discovery.
 */
public class BleConnection implements Connection {

    private final Context context;
    private HardwareEventListener listener;
    private volatile ConnectionState state = ConnectionState.stopped;
    private BluetoothGatt bluetoothGatt;
    private BluetoothGattCharacteristic uartWriteCharacteristic;

    // Well-known UART Service UUIDs for prioritization
    private static final UUID NUS_SERVICE_UUID =
            UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID NUS_RX_UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    private static final UUID NUS_TX_UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e");

    private static final UUID HM10_SERVICE_UUID =
            UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb");
    private static final UUID HM10_CHAR_UUID =
            UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb");

    // CCCD UUID for enabling notifications
    private static final UUID CLIENT_CHARACTERISTIC_CONFIG_UUID =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private final StringBuilder messageBuffer = new StringBuilder();
    private final Object bufferLock = new Object();
    private static final int MAX_BUFFER_LENGTH = 4096;
    private static final String END_MARKER = "_end";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final long RSSI_POLL_INTERVAL_MS = 5000L;
    private final Runnable rssiPollRunnable =
            new Runnable() {
                @Override
                public void run() {
                    BluetoothGatt gatt = bluetoothGatt;
                    if (state == ConnectionState.connected
                            && gatt != null
                            && PermissionHelper.hasConnectPermission(context)) {
                        gatt.readRemoteRssi();
                        mainHandler.postDelayed(this, RSSI_POLL_INTERVAL_MS);
                    }
                }
            };

    /**
     * Constructs a new BleConnection.
     *
     * @param context The application context.
     */
    @Inject
    public BleConnection(@dagger.hilt.android.qualifiers.ApplicationContext Context context) {
        this.context = context;
    }

    @Override
    public void start(HardwareEventListener listener) {
        this.listener = listener;
        this.state = ConnectionState.disconnected;
        listener.onConnectionStateChange(ConnectionState.disconnected);
    }

    @Override
    public void connect(Parcelable device, HardwareEventListener listener) {
        if (!(device instanceof BluetoothDevice)) return;
        BluetoothDevice btDevice = (BluetoothDevice) device;

        // Ensure any previous connection is fully closed before re-connecting
        if (bluetoothGatt != null) {
            Timber.d("Closing existing GATT before new connection attempt");
            if (PermissionHelper.hasConnectPermission(context)) {
                bluetoothGatt.disconnect();
                bluetoothGatt.close();
            }
            bluetoothGatt = null;
        }
        clearMessageBuffer();

        this.listener = listener;
        this.state = ConnectionState.connecting;
        listener.onConnectionStateChange(ConnectionState.connecting);

        if (PermissionHelper.hasConnectPermission(context)) {
            bluetoothGatt = btDevice.connectGatt(context, false, gattCallback);
        } else {
            Timber.e("Missing BLUETOOTH_CONNECT permission for BLE");
            listener.onToastMessage("Missing Permissions");
        }
    }

    @Override
    public void stop() {
        mainHandler.removeCallbacks(rssiPollRunnable);
        if (bluetoothGatt != null) {
            if (PermissionHelper.hasConnectPermission(context)) {
                bluetoothGatt.disconnect();
                bluetoothGatt.close();
            }
            bluetoothGatt = null;
        }
        clearMessageBuffer();
        uartWriteCharacteristic = null;
        state = ConnectionState.stopped;
        if (listener != null) {
            listener.onConnectionStateChange(ConnectionState.stopped);
        }
    }

    private void clearMessageBuffer() {
        synchronized (bufferLock) {
            messageBuffer.setLength(0);
        }
    }

    @Override
    public void write(byte[] out) {
        if (uartWriteCharacteristic != null
                && bluetoothGatt != null
                && state == ConnectionState.connected) {
            if (PermissionHelper.hasConnectPermission(context)) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    bluetoothGatt.writeCharacteristic(
                            uartWriteCharacteristic,
                            out,
                            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                } else {
                    uartWriteCharacteristic.setValue(out);
                    bluetoothGatt.writeCharacteristic(uartWriteCharacteristic);
                }
            }
        }
    }

    @Override
    public ConnectionState getState() {
        return state;
    }

    @Override
    public void setCallback(HardwareEventListener listener) {
        this.listener = listener;
    }

    private final BluetoothGattCallback gattCallback =
            new BluetoothGattCallback() {
                @Override
                public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        Timber.d(
                                "BLE Connected: %s, discovering services...",
                                gatt.getDevice().getAddress());
                        if (PermissionHelper.hasConnectPermission(context)) {
                            gatt.discoverServices();
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        Timber.d("BLE Disconnected: %s", gatt.getDevice().getAddress());
                        if (PermissionHelper.hasConnectPermission(context)) {
                            gatt.close();
                        }
                        if (bluetoothGatt != null && bluetoothGatt != gatt) {
                            Timber.d("Ignoring disconnect callback from stale GATT instance");
                            return;
                        }
                        bluetoothGatt = null;
                        uartWriteCharacteristic = null;
                        mainHandler.removeCallbacks(rssiPollRunnable);
                        clearMessageBuffer();
                        state = ConnectionState.disconnected;
                        mainHandler.post(
                                () -> {
                                    if (listener != null) {
                                        listener.onConnectionStateChange(
                                                ConnectionState.disconnected);
                                        listener.onToastMessage("BLE Connection Lost");
                                    }
                                });
                    }
                }

                @Override
                public void onServicesDiscovered(BluetoothGatt gatt, int status) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        Timber.d("BLE Services discovered for %s", gatt.getDevice().getAddress());
                        boolean found = setupUartCharacteristic(gatt);
                        if (!found) {
                            Timber.e(
                                    "No UART service found on BLE device: %s",
                                    gatt.getDevice().getAddress());
                            mainHandler.post(
                                    () -> {
                                        if (listener != null)
                                            listener.onToastMessage("Incompatible BLE device");
                                    });
                            stop();
                        }
                    } else {
                        Timber.e("BLE Service discovery failed with status: %d", status);
                        failConnecting(gatt);
                    }
                }

                @Override
                public void onDescriptorWrite(
                        BluetoothGatt gatt,
                        android.bluetooth.BluetoothGattDescriptor descriptor,
                        int status) {
                    if (CLIENT_CHARACTERISTIC_CONFIG_UUID.equals(descriptor.getUuid())) {
                        if (status == BluetoothGatt.GATT_SUCCESS) {
                            Timber.i("BLE Notification channel confirmed ready.");
                            notifyConnected();
                        } else {
                            Timber.e("BLE CCCD write failed with status: %d", status);
                            failConnecting(gatt);
                        }
                    }
                }

                @Override
                public void onReadRemoteRssi(BluetoothGatt gatt, int rssi, int status) {
                    if (status == BluetoothGatt.GATT_SUCCESS && gatt == bluetoothGatt) {
                        mainHandler.post(
                                () -> {
                                    if (listener != null) {
                                        listener.onRssiUpdated(rssi);
                                    }
                                });
                    }
                }

                @Override
                public void onCharacteristicChanged(
                        BluetoothGatt gatt, BluetoothGattCharacteristic characteristic) {
                    // This overload is called on Android 12 (API 31) and older.
                    // The newer overload (with byte[] value) is called on Android 13+.
                    if (android.os.Build.VERSION.SDK_INT
                            < android.os.Build.VERSION_CODES.TIRAMISU) {
                        processRawData(characteristic.getValue());
                    }
                }

                @Override
                public void onCharacteristicChanged(
                        @NonNull BluetoothGatt gatt,
                        @NonNull BluetoothGattCharacteristic characteristic,
                        @NonNull byte[] value) {
                    // This overload is called on Android 13 (API 33) and newer.
                    processRawData(value);
                }
            };

    // Well-known System Service UUIDs to ignore during dynamic discovery
    private static final UUID SERVICE_GENERIC_ACCESS =
            UUID.fromString("00001800-0000-1000-8000-00805f9b34fb");
    private static final UUID SERVICE_GENERIC_ATTRIBUTE =
            UUID.fromString("00001801-0000-1000-8000-00805f9b34fb");

    private boolean setupUartCharacteristic(BluetoothGatt gatt) {
        if (!PermissionHelper.hasConnectPermission(context)) return false;

        BluetoothGattCharacteristic rxCandidate = null;
        BluetoothGattCharacteristic txCandidate = null;

        // 1. Try Known Profiles First (Nordic NUS)
        BluetoothGattService nus = gatt.getService(NUS_SERVICE_UUID);
        if (nus != null) {
            rxCandidate = nus.getCharacteristic(NUS_RX_UUID);
            txCandidate = nus.getCharacteristic(NUS_TX_UUID);
            if (rxCandidate != null) {
                Timber.d("Latching onto Nordic NUS profile");
            }
        }

        // 2. Try HM-10
        if (rxCandidate == null) {
            BluetoothGattService hm10 = gatt.getService(HM10_SERVICE_UUID);
            if (hm10 != null) {
                rxCandidate = hm10.getCharacteristic(HM10_CHAR_UUID);
                txCandidate = rxCandidate; // HM-10 uses same char for RX/TX
                if (rxCandidate != null) {
                    Timber.d("Latching onto HM-10 UART profile");
                }
            }
        }

        // 3. Dynamic Fallback: Search by properties, excluding system services
        if (rxCandidate == null) {
            for (BluetoothGattService service : gatt.getServices()) {
                UUID serviceUuid = service.getUuid();

                // Skip well-known system services that might have Notify/Write (like Service
                // Changed)
                if (serviceUuid.equals(SERVICE_GENERIC_ACCESS)
                        || serviceUuid.equals(SERVICE_GENERIC_ATTRIBUTE)) {
                    continue;
                }

                BluetoothGattCharacteristic currentRx = null;
                BluetoothGattCharacteristic currentTx = null;

                for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                    int props = characteristic.getProperties();

                    // Look for Notify/Indicate (App RX)
                    if (currentRx == null
                            && ((props & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                                    || (props & BluetoothGattCharacteristic.PROPERTY_INDICATE)
                                            != 0)) {
                        currentRx = characteristic;
                    }

                    // Look for Write (App TX)
                    if (currentTx == null
                            && ((props & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                                    || (props
                                                    & BluetoothGattCharacteristic
                                                            .PROPERTY_WRITE_NO_RESPONSE)
                                            != 0)) {
                        currentTx = characteristic;
                    }
                }

                // If we found a pair in this non-system service, use it
                if (currentRx != null) {
                    rxCandidate = currentRx;
                    txCandidate = currentTx;
                    Timber.i("Found potential Dynamic UART service: %s", serviceUuid);
                    break;
                }
            }
        }

        if (rxCandidate != null) {
            uartWriteCharacteristic = txCandidate;
            enableNotifications(gatt, rxCandidate);
            return true;
        }

        return false;
    }

    private void notifyConnected() {
        state = ConnectionState.connected;
        mainHandler.removeCallbacks(rssiPollRunnable);
        mainHandler.post(rssiPollRunnable);
        mainHandler.post(
                () -> {
                    if (listener != null) {
                        listener.onConnected();
                        listener.onConnectionStateChange(ConnectionState.connected);
                    }
                });
    }

    private void failConnecting(BluetoothGatt gatt) {
        mainHandler.removeCallbacks(rssiPollRunnable);
        if (PermissionHelper.hasConnectPermission(context)) {
            gatt.disconnect();
            gatt.close();
        }
        if (bluetoothGatt == gatt) {
            bluetoothGatt = null;
        }
        uartWriteCharacteristic = null;
        clearMessageBuffer();
        state = ConnectionState.disconnected;
        mainHandler.post(
                () -> {
                    if (listener != null) {
                        listener.onConnectionStateChange(ConnectionState.disconnected);
                    }
                });
    }

    private void enableNotifications(
            BluetoothGatt gatt, BluetoothGattCharacteristic characteristic) {
        if (!PermissionHelper.hasConnectPermission(context)) return;

        gatt.setCharacteristicNotification(characteristic, true);
        android.bluetooth.BluetoothGattDescriptor descriptor =
                characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG_UUID);
        if (descriptor != null) {
            int props = characteristic.getProperties();
            boolean useIndication =
                    (props & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
                            && (props & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0;
            byte[] value =
                    useIndication
                            ? android.bluetooth.BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                            : android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value);
            } else {
                descriptor.setValue(value);
                gatt.writeDescriptor(descriptor);
            }
            Timber.d("CCCD notification enabled for %s", characteristic.getUuid());
        } else {
            Timber.w(
                    "No CCCD descriptor on %s; assuming notifications active",
                    characteristic.getUuid());
            notifyConnected();
        }
    }

    private void processRawData(byte[] data) {
        if (data == null || data.length == 0) return;

        String incoming = new String(data, StandardCharsets.UTF_8);
        if (incoming.trim().isEmpty()) return;

        Timber.v("BLE Data Received: %s", incoming);
        synchronized (bufferLock) {
            messageBuffer.append(incoming);
            if (messageBuffer.length() > MAX_BUFFER_LENGTH) {
                messageBuffer.delete(0, messageBuffer.length() - MAX_BUFFER_LENGTH);
            }

            int endIdx = messageBuffer.indexOf(END_MARKER);
            while (endIdx != -1) {
                int startWS = messageBuffer.lastIndexOf("WS_", endIdx);
                int startLegacy = messageBuffer.lastIndexOf("start_", endIdx);
                int startIdx = Math.max(startWS, startLegacy);

                if (startIdx != -1) {
                    String fullMessage =
                            messageBuffer.substring(startIdx, endIdx + END_MARKER.length());
                    Timber.d("Parsed BLE PDU: %s", fullMessage);
                    mainHandler.post(
                            () -> {
                                if (listener != null) listener.onRawDataReceived(fullMessage);
                            });
                    messageBuffer.delete(0, endIdx + END_MARKER.length());
                } else {
                    messageBuffer.delete(0, endIdx + END_MARKER.length());
                }
                endIdx = messageBuffer.indexOf(END_MARKER);
            }
        }
    }
}
