package com.kresshy.weatherstation.bluetooth;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Parcelable;

import androidx.annotation.Nullable;

import com.kresshy.weatherstation.connection.Connection;
import com.kresshy.weatherstation.connection.ConnectionState;
import com.kresshy.weatherstation.connection.HardwareEventListener;
import com.kresshy.weatherstation.util.PermissionHelper;

import timber.log.Timber;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import javax.inject.Inject;

/**
 * Manages Bluetooth Classic (RFCOMM) connections to the Weather Station. Uses background threads to
 * handle accepting, connecting, and data transmission.
 */
public class BluetoothConnection implements Connection {
    private ConnectionState state;
    private final Context context;
    private HardwareEventListener listener;

    private static final String NAME = "WeatherStation";
    private static final UUID MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private BluetoothDevice bluetoothDevice = null;

    private final ExecutorService executorService = Executors.newCachedThreadPool();
    private Future<?> connectFuture;
    private Future<?> connectedFuture;

    private ConnectRunnable connectRunnable;
    private ConnectedRunnable connectedRunnable;

    private final BluetoothAdapter bluetoothAdapter;

    /**
     * Constructs a new BluetoothConnection.
     *
     * @param context The application context.
     * @param bluetoothAdapter The system Bluetooth adapter.
     */
    @Inject
    public BluetoothConnection(
            @dagger.hilt.android.qualifiers.ApplicationContext Context context,
            @Nullable BluetoothAdapter bluetoothAdapter) {
        this.state = ConnectionState.stopped;
        this.context = context;
        this.bluetoothAdapter = bluetoothAdapter;
    }

    /**
     * Prepares the connection service. This clears any active background tasks and sets the initial
     * state to disconnected.
     *
     * @param listener The listener to receive hardware events.
     */
    private static final int MAX_BUFFER_LENGTH = 4096;

    public synchronized void start(HardwareEventListener listener) {
        Timber.d("START SERVICE");
        this.listener = listener;

        cancelTasks();

        state = ConnectionState.disconnected;
        if (this.listener != null) {
            this.listener.onConnectionStateChange(ConnectionState.disconnected);
        }
    }

    /**
     * Initiates an outgoing RFCOMM connection to the specified Bluetooth device.
     *
     * @param device The target Bluetooth device.
     * @param listener The listener to receive hardware events.
     */
    public synchronized void connect(Parcelable device, HardwareEventListener listener) {
        Timber.d("connect to: " + device);
        this.listener = listener;

        state = ConnectionState.connecting;
        bluetoothDevice = (BluetoothDevice) device;

        cancelTasks();

        // Start the task to connect with the given device
        connectRunnable = new ConnectRunnable(bluetoothDevice);
        connectFuture = executorService.submit(connectRunnable);
        Timber.d("SUBMIT ConnectRunnable " + device);

        if (this.listener != null) {
            this.listener.onConnectionStateChange(ConnectionState.connecting);
        }
    }

    /**
     * Finalizes the connection process once an RFCOMM socket is successfully established. This
     * transitions the service to the connected state and begins data monitoring.
     *
     * @param socket The connected BluetoothSocket.
     */
    public synchronized void connected(BluetoothSocket socket) {
        Timber.d("connected");

        // Cancel the thread that completed the connection attempt
        if (connectFuture != null) {
            connectFuture.cancel(true);
            connectFuture = null;
            connectRunnable = null; // Do NOT call cancel() as it closes the socket
        }

        // Cancel any thread currently running a connection
        if (connectedFuture != null) {
            connectedFuture.cancel(true);
            if (connectedRunnable != null) connectedRunnable.cancel();
            connectedFuture = null;
            connectedRunnable = null;
        }

        // Start the task to manage the connection and perform transmissions
        connectedRunnable = new ConnectedRunnable(socket);
        connectedFuture = executorService.submit(connectedRunnable);
        Timber.d("SUBMIT ConnectedRunnable");

        state = ConnectionState.connected;
        if (listener != null) {
            listener.onConnectionStateChange(ConnectionState.connected);
        }
    }

    /** Shuts down all active connection tasks and closes the underlying sockets and streams. */
    public synchronized void stop() {
        Timber.d("stop");
        cancelAllTasks();
        state = ConnectionState.stopped;
        if (listener != null) {
            listener.onConnectionStateChange(ConnectionState.stopped);
        }
    }

    private synchronized void handleConnectionLost() {
        if (state == ConnectionState.stopped) {
            return;
        }
        state = ConnectionState.disconnected;
        if (listener != null) {
            listener.onConnectionStateChange(ConnectionState.disconnected);
        }
    }

    private void cancelAllTasks() {
        if (connectFuture != null) {
            connectFuture.cancel(true);
            if (connectRunnable != null) connectRunnable.cancel();
            connectFuture = null;
            connectRunnable = null;
        }

        if (connectedFuture != null) {
            connectedFuture.cancel(true);
            if (connectedRunnable != null) connectedRunnable.cancel();
            connectedFuture = null;
            connectedRunnable = null;
        }
    }

    private void cancelTasks() {
        cancelAllTasks();
    }

    /**
     * Transmits raw bytes to the connected weather station.
     *
     * @param out The data payload to send.
     */
    public void write(byte[] out) {
        ConnectedRunnable r;
        synchronized (this) {
            if (state != ConnectionState.connected) return;
            r = connectedRunnable;
        }
        if (r != null) {
            r.write(out);
        }
    }

    /**
     * Provides the current state of the Bluetooth connection.
     *
     * @return The current ConnectionState.
     */
    public synchronized ConnectionState getState() {
        return state;
    }

    /**
     * Updates the active event listener.
     *
     * @param listener The new listener.
     */
    @Override
    public void setCallback(HardwareEventListener listener) {
        this.listener = listener;
    }

    /** Thread that attempts to initiate an outgoing RFCOMM connection. */
    private class ConnectRunnable implements Runnable {
        private final BluetoothSocket socket;
        private final BluetoothDevice device;

        public ConnectRunnable(BluetoothDevice device) {
            BluetoothSocket tmp = null;
            this.device = device;
            try {
                if (!PermissionHelper.hasConnectPermission(context)) {
                    listener.onLogMessage(
                            "ConnectRunnable Constructor, Missing Permissions: BLUETOOTH_CONNECT");
                }
                tmp = device.createRfcommSocketToServiceRecord(MY_UUID);
            } catch (IOException e) {
                Timber.d("Cannot create RfcommSocket " + e.getMessage());
            }
            socket = tmp;
        }

        @Override
        public void run() {
            if (!PermissionHelper.hasScanPermission(context)) {
                listener.onToastMessage("Missing Permissions: BLUETOOTH_SCAN");
            }
            if (bluetoothAdapter != null) {
                bluetoothAdapter.cancelDiscovery();
            }

            try {
                if (socket == null) {
                    handleConnectionLost();
                    return;
                }
                socket.connect();
                Timber.d("CONNECT_OK");
                connected(socket);
            } catch (IOException connectException) {
                Timber.e("CONNECT_FAIL " + connectException.getMessage() + " ATTEMPTING FALLBACK");
                try {
                    socket.close();
                } catch (IOException e) {
                    Timber.e("Closing failed primary socket");
                }
                try {
                    BluetoothSocket fallbackSocket =
                            device.createRfcommSocketToServiceRecord(MY_UUID);
                    fallbackSocket.connect();
                    connected(fallbackSocket);
                } catch (IOException connectException2) {
                    Timber.e("FALLBACK CONNECT_FAIL " + connectException2.getMessage());
                    if (listener != null) {
                        listener.onToastMessage("Failed to connect...");
                    }
                    handleConnectionLost();
                }
            }
        }

        public void cancel() {
            try {
                if (socket != null) socket.close();
            } catch (IOException e) {
                Timber.e("Failed to close the socket " + e.getMessage());
            }
        }
    }

    /** Thread that manages an established RFCOMM connection, reading and writing data. */
    private class ConnectedRunnable implements Runnable {
        private final BluetoothSocket socket;
        private final InputStream inputStream;
        private final OutputStream outputStream;
        private volatile boolean isRunning = true;

        public ConnectedRunnable(BluetoothSocket socket) {
            this.socket = socket;
            InputStream tmpInputStream = null;
            OutputStream tmpOutputStream = null;
            listener.onConnected();

            try {
                tmpInputStream = socket.getInputStream();
                tmpOutputStream = socket.getOutputStream();
                Timber.d("STREAMS_OK");
            } catch (IOException e) {
                Timber.e("STREAMS_FAIL " + e.getMessage());
            }

            inputStream = tmpInputStream;
            outputStream = tmpOutputStream;
        }

        @Override
        public void run() {
            byte[] buffer = new byte[1024];
            int bytes;
            StringBuilder curMsg = new StringBuilder();
            String endMarker = "_end";

            while (isRunning) {
                try {
                    if (!socket.isConnected() || inputStream == null) {
                        throw new IOException("Socket disconnected");
                    }

                    // Blocking read: 0% idle CPU, immediate wakeup on data, and immediate
                    // EOF/IOException when the remote HC-05 powers off or goes out of range.
                    bytes = inputStream.read(buffer);
                    if (bytes == -1) {
                        throw new IOException("Bluetooth stream closed (EOF)");
                    }
                    if (bytes == 0) {
                        continue;
                    }
                    curMsg.append(new String(buffer, 0, bytes, Charset.forName("UTF-8")));

                    if (curMsg.length() > MAX_BUFFER_LENGTH) {
                        curMsg.delete(0, curMsg.length() - MAX_BUFFER_LENGTH);
                    }

                    int endIdx = curMsg.indexOf(endMarker);
                    while (endIdx != -1) {
                        // Find the best start marker before this end marker
                        int startWS = curMsg.lastIndexOf("WS_", endIdx);
                        int startLegacy = curMsg.lastIndexOf("start_", endIdx);
                        int startIdx = Math.max(startWS, startLegacy);

                        if (startIdx != -1) {
                            // Extract the full frame including start and end markers
                            String fullMessage =
                                    curMsg.substring(startIdx, endIdx + endMarker.length());
                            Timber.d("New weather data available " + fullMessage);
                            if (listener != null) {
                                listener.onRawDataReceived(fullMessage);
                            }

                            // Discard processed data including the junk before startIdx
                            curMsg.delete(0, endIdx + endMarker.length());
                        } else {
                            // No start marker found, but we have an end marker.
                            // Discard up to endIdx + length to stay clean.
                            curMsg.delete(0, endIdx + endMarker.length());
                        }

                        endIdx = curMsg.indexOf(endMarker);
                    }
                } catch (Exception e) {
                    boolean unexpectedLoss = isRunning;
                    Timber.e("Connection lost: " + e.getMessage());
                    isRunning = false;
                    if (unexpectedLoss) {
                        handleConnectionLost();
                    }
                    break;
                }
            }
        }

        public void write(byte[] bytes) {
            try {
                if (outputStream != null) {
                    outputStream.write(bytes);
                    Timber.d("WRITE_OK");
                }
            } catch (IOException e) {
                Timber.e("WRITE_FAIL " + e.getMessage());
            }
        }

        public void cancel() {
            isRunning = false;
            try {
                if (socket != null) socket.close();
            } catch (IOException e) {
                Timber.e("Failed to close the socket " + e.getMessage());
            }
        }
    }
}
