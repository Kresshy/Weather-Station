package com.kresshy.weatherstation.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.kresshy.weatherstation.bluetooth.WeatherConnectionController;
import com.kresshy.weatherstation.fakes.FakeWeatherRepository;
import com.kresshy.weatherstation.repository.WeatherRepository;
import com.kresshy.weatherstation.weather.ProcessedWeatherData;
import com.kresshy.weatherstation.weather.WeatherData;

import dagger.hilt.android.testing.HiltAndroidRule;
import dagger.hilt.android.testing.HiltAndroidTest;
import dagger.hilt.android.testing.HiltTestApplication;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;

import javax.inject.Inject;

/** Unit tests for {@link WeatherService}. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner.class)
@Config(application = HiltTestApplication.class, sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
public class WeatherServiceTest {

    @Rule public HiltAndroidRule hiltRule = new HiltAndroidRule(this);

    @Inject WeatherRepository weatherRepository;

    private WeatherConnectionController mockController;
    private NotificationManager mockNotificationManager;
    private SharedPreferences sharedPreferences;

    @Before
    public void setUp() {
        hiltRule.inject();
        mockController = mock(WeatherConnectionController.class);
        mockNotificationManager = mock(NotificationManager.class);
        sharedPreferences =
                PreferenceManager.getDefaultSharedPreferences(
                        ApplicationProvider.getApplicationContext());
        sharedPreferences.edit().clear().commit();
    }

    private ServiceController<WeatherService> createService() {
        ServiceController<WeatherService> controller =
                Robolectric.buildService(WeatherService.class);
        controller.create();
        WeatherService service = controller.get();
        service.connectionController = mockController;
        service.notificationManager = mockNotificationManager;
        service.sharedPreferences = sharedPreferences;
        return controller;
    }

    @Test
    public void onStartCommand_initialLaunchStartsConnection() {
        ServiceController<WeatherService> controller = createService();
        controller.startCommand(0, 1);

        verify(mockController, times(1)).startConnection();
        controller.destroy();
        verify(mockController, times(1)).stopConnection();
    }

    @Test
    public void onStartCommand_reconnectActionStartsConnection() {
        ServiceController<WeatherService> controller = createService();
        Intent reconnect = new Intent(WeatherService.ACTION_RECONNECT);
        controller.get().onStartCommand(reconnect, 0, 1);

        verify(mockController, times(1)).startConnection();
        controller.destroy();
    }

    @Test
    public void onStartCommand_stopActionDoesNotStartConnection() {
        ServiceController<WeatherService> controller = createService();
        Intent stop = new Intent(WeatherService.ACTION_STOP);
        controller.get().onStartCommand(stop, 0, 1);

        verify(mockController, never()).startConnection();
    }

    @Test
    public void onTaskRemoved_disablesBluetoothOnlyWhenPreferenceEnabled() {
        when(mockController.isBluetoothEnabled()).thenReturn(true);

        ServiceController<WeatherService> controller = createService();
        sharedPreferences.edit().putBoolean("pref_disable_bluetooth_on_quit", false).commit();
        controller.get().onTaskRemoved(new Intent());
        verify(mockController, never()).disableBluetooth();

        sharedPreferences.edit().putBoolean("pref_disable_bluetooth_on_quit", true).commit();
        controller.get().onTaskRemoved(new Intent());
        verify(mockController, times(1)).disableBluetooth();
    }

    @Test
    public void processedData_throttlesDuplicateNotificationUpdates() {
        ServiceController<WeatherService> controller = createService();
        controller.startCommand(0, 1);
        FakeWeatherRepository fakeRepo = (FakeWeatherRepository) weatherRepository;

        // Post identical readings rapidly -> should notify at most once
        ProcessedWeatherData data =
                new ProcessedWeatherData(
                        new WeatherData(2.5, 22.1),
                        WeatherRepository.LaunchDecision.WAITING,
                        0.0,
                        0.0,
                        0);
        fakeRepo.setProcessedWeatherData(data);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        fakeRepo.setProcessedWeatherData(data);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        fakeRepo.setProcessedWeatherData(data);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        verify(mockNotificationManager, times(1)).notify(eq(1), any());
        controller.destroy();
    }
}
