package com.kresshy.weatherstation.domain;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import android.bluetooth.BluetoothDevice;

import com.kresshy.weatherstation.bluetooth.WeatherConnectionController;

import org.junit.Test;

/** Unit tests for {@link PairDeviceUseCase}. */
public class PairDeviceUseCaseTest {

    @Test
    public void execute_delegatesToConnectionController() {
        WeatherConnectionController controller = mock(WeatherConnectionController.class);
        BluetoothDevice device = mock(BluetoothDevice.class);

        PairDeviceUseCase useCase = new PairDeviceUseCase(controller);
        useCase.execute(device);

        verify(controller).pairDevice(device);
    }
}
