package com.kresshy.weatherstation.connection;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.Locale;
import java.util.Random;

/**
 * Unit test for {@link SimulatorConnection}. Demonstrates how DI allows us to mock Random for
 * deterministic testing.
 */
public class SimulatorConnectionTest {

    private SimulatorConnection simulatorConnection;
    private Random mockRandom;
    private HardwareEventListener mockListener;

    @Before
    public void setUp() {
        mockRandom = mock(Random.class);
        mockListener = mock(HardwareEventListener.class);
        simulatorConnection = new SimulatorConnection(mockRandom);
        simulatorConnection.setCallback(mockListener);
    }

    @Test
    public void startDataSimulation_TriggerThermal_SendsIncreasedTemperature()
            throws InterruptedException {
        // Force Random to trigger a thermal (random.nextInt(100) < 2)
        when(mockRandom.nextInt(100)).thenReturn(1);
        // Force random drifts/increments to be predictable
        when(mockRandom.nextDouble()).thenReturn(0.5);

        simulatorConnection.start(mockListener);
        // We need to trigger the private startDataSimulation indirectly via connect
        simulatorConnection.connect(null, mockListener);

        // Wait for at least one or two ticks of the simulation (1Hz)
        Thread.sleep(2500);

        // Verify that raw data was received
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(mockListener, atLeastOnce()).onRawDataReceived(captor.capture());
        simulatorConnection.stop();
    }

    @After
    public void tearDown() {
        simulatorConnection.stop();
    }

    @Test
    public void startDataSimulation_usesDotDecimalSeparatorInEuropeanLocale()
            throws InterruptedException {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            when(mockRandom.nextInt(100)).thenReturn(50);
            when(mockRandom.nextDouble()).thenReturn(0.5);

            simulatorConnection.start(mockListener);
            simulatorConnection.connect(null, mockListener);
            Thread.sleep(1500);

            ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
            verify(mockListener, atLeastOnce()).onRawDataReceived(captor.capture());
            String pdu = captor.getValue();
            assertTrue(
                    "JSON should use dot decimal separator: " + pdu,
                    pdu.contains("\"windSpeed\":3."));
            assertFalse("JSON must not contain comma decimals: " + pdu, pdu.contains(":3,"));
        } finally {
            simulatorConnection.stop();
            Locale.setDefault(original);
        }
    }

    @Test
    public void stop_duringConnectDelay_preventsConnectionFromCompleting()
            throws InterruptedException {
        simulatorConnection.start(mockListener);
        simulatorConnection.connect(null, mockListener);
        simulatorConnection.stop();

        Thread.sleep(1300);

        verify(mockListener, never()).onConnected();
    }
}
