package com.kresshy.weatherstation.connection;

import android.os.Parcelable;

import timber.log.Timber;

import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

/**
 * A mock connection that generates simulated weather data. Useful for testing UI logic and thermal
 * analysis without physical hardware. Simulates realistic air conditions, including occasional
 * thermal pulses.
 */
public class SimulatorConnection implements Connection {
    private volatile ConnectionState state = ConnectionState.stopped;
    private ScheduledExecutorService executor;
    private final java.util.Random random;
    private HardwareEventListener listener;

    /**
     * Initializes the SimulatorConnection with a random number generator.
     *
     * @param random The generator used to produce realistic fluctuations in simulated weather data.
     */
    @Inject
    public SimulatorConnection(java.util.Random random) {
        this.random = random;
    }

    // Simulation state
    private double currentTemp = 22.0;
    private double currentWind = 3.0;
    private boolean thermalActive = false;
    private int thermalTicks = 0;

    /**
     * Starts the simulator service. This prepares the mock environment and notifies the listener
     * that the system is ready but disconnected.
     *
     * @param listener The listener to receive state updates.
     */
    @Override
    public void start(HardwareEventListener listener) {
        this.listener = listener;
        state = ConnectionState.disconnected;
        listener.onConnectionStateChange(state);
        Timber.d("Simulator started");
    }

    /**
     * Initiates a mock connection to a virtual device. This simulates the connection process,
     * including a brief delay, to mimic the behavior of physical hardware.
     *
     * @param device The virtual device to connect to.
     * @param listener The listener to receive connection and data events.
     */
    @Override
    public synchronized void connect(Parcelable device, HardwareEventListener listener) {
        this.listener = listener;
        shutdownExecutor();
        state = ConnectionState.connecting;
        if (this.listener != null) {
            this.listener.onConnectionStateChange(state);
        }

        // Simulate connection delay on a managed executor
        executor = Executors.newSingleThreadScheduledExecutor();
        executor.schedule(
                () -> {
                    synchronized (SimulatorConnection.this) {
                        if (state != ConnectionState.connecting) {
                            return;
                        }
                        state = ConnectionState.connected;
                        if (this.listener != null) {
                            this.listener.onConnectionStateChange(state);
                            this.listener.onConnected();
                            startDataSimulation();
                        }
                    }
                },
                1,
                TimeUnit.SECONDS);
    }

    /** Starts a background thread that generates weather PDUs at 1Hz. */
    private void startDataSimulation() {
        if (executor == null || executor.isShutdown()) {
            executor = Executors.newSingleThreadScheduledExecutor();
        }
        executor.scheduleAtFixedRate(
                () -> {
                    if (state != ConnectionState.connected || listener == null) return;

                    // --- Realistic Air Simulation ---
                    // 2% chance to start a thermal
                    if (random.nextInt(100) < 2 && !thermalActive) {
                        thermalActive = true;
                        thermalTicks = 45; // 45 second thermal pulse
                        Timber.d("SIMULATOR: Strong Thermal Pulse Starting!");
                    }

                    if (thermalActive) {
                        // Rising temp, falling wind
                        currentTemp += 0.04 + (random.nextDouble() * 0.02);
                        currentWind -= 0.15 + (random.nextDouble() * 0.1);
                        thermalTicks--;
                        if (thermalTicks <= 0 || currentWind < 0.1) thermalActive = false;
                    } else {
                        // Drift back to baseline (22°C, 3m/s)
                        currentTemp +=
                                (22.0 - currentTemp) * 0.01 + (random.nextDouble() - 0.5) * 0.02;
                        currentWind +=
                                (3.0 - currentWind) * 0.01 + (random.nextDouble() - 0.5) * 0.1;
                    }

                    // Clamp values
                    currentWind = Math.max(0.1, currentWind);

                    // Construct PDU string matching the station contract: "WS_{JSON}_end"
                    String json =
                            String.format(
                                    Locale.US,
                                    "{\"version\":1,\"numberOfNodes\":1,\"measurements\":[{\"windSpeed\":%.2f,\"temperature\":%.2f,\"nodeId\":0}]}",
                                    currentWind,
                                    currentTemp);

                    String pdu = "WS_" + json + "_end";
                    if (listener != null) {
                        listener.onRawDataReceived(pdu);
                    }
                },
                0,
                1,
                TimeUnit.SECONDS); // 1Hz update rate
    }

    /**
     * Stops the simulation and shuts down the background data generator. This should be called to
     * clean up resources when the simulation is no longer required.
     */
    @Override
    public synchronized void stop() {
        state = ConnectionState.stopped;
        shutdownExecutor();
    }

    private void shutdownExecutor() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    /**
     * Simulates writing data to the hardware. In the simulator, this simply logs the output for
     * diagnostic purposes.
     *
     * @param out The byte array to be written.
     */
    @Override
    public void write(byte[] out) {
        Timber.d("Simulator received write: " + new String(out));
    }

    /**
     * Retrieves the current state of the simulator. This is used by the system to monitor the mock
     * connection's status.
     *
     * @return The current {@link ConnectionState}.
     */
    @Override
    public ConnectionState getState() {
        return state;
    }

    /**
     * Updates the hardware event listener. This ensures that data generated by the simulator is
     * routed to the correct consumer.
     *
     * @param listener The new listener implementation.
     */
    @Override
    public void setCallback(HardwareEventListener listener) {
        this.listener = listener;
    }
}
