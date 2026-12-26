package com.kresshy.weatherstation.activity;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Dialog;
import android.content.SharedPreferences;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;

import com.kresshy.weatherstation.R;
import com.kresshy.weatherstation.databinding.ActivityMainBinding;
import com.kresshy.weatherstation.weather.WeatherViewModel;

import dagger.hilt.android.testing.HiltAndroidRule;
import dagger.hilt.android.testing.HiltAndroidTest;
import dagger.hilt.android.testing.HiltTestApplication;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import javax.inject.Inject;

/** Unit tests for {@link UIEventDelegate}. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner.class)
@Config(application = HiltTestApplication.class, sdk = 34)
public class UIEventDelegateTest {

    @Rule public HiltAndroidRule hiltRule = new HiltAndroidRule(this);

    @Inject SharedPreferences sharedPreferences;

    @Before
    public void init() {
        hiltRule.inject();
    }

    @Test
    public void showLocationServicesDialog_usesMaterialAlertDialog() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        ActivityMainBinding binding =
                                ActivityMainBinding.inflate(activity.getLayoutInflater());
                        WeatherViewModel viewModel =
                                new ViewModelProvider(activity).get(WeatherViewModel.class);
                        UIEventDelegate delegate =
                                new UIEventDelegate(
                                        activity, binding, sharedPreferences, viewModel);

                        ShadowDialog.reset();
                        delegate.showLocationServicesDialog();

                        Dialog dialog = ShadowDialog.getLatestDialog();
                        assertNotNull("Expected a dialog to be shown", dialog);
                        assertTrue(
                                "Dialog should be an AppCompat/Material AlertDialog",
                                dialog instanceof AlertDialog);
                    });
        }
    }

    @Test
    public void showReconnectDialogIfNeeded_usesMaterialAlertDialogWhenEnabled() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        sharedPreferences
                                .edit()
                                .putBoolean("pref_reconnect", true)
                                .putString(
                                        activity.getString(R.string.PREFERENCE_DEVICE_ADDRESS),
                                        "AA:BB:CC:DD:EE:FF")
                                .commit();

                        ActivityMainBinding binding =
                                ActivityMainBinding.inflate(activity.getLayoutInflater());
                        WeatherViewModel viewModel =
                                new ViewModelProvider(activity).get(WeatherViewModel.class);
                        UIEventDelegate delegate =
                                new UIEventDelegate(
                                        activity, binding, sharedPreferences, viewModel);

                        ShadowDialog.reset();
                        delegate.showReconnectDialogIfNeeded();

                        Dialog dialog = ShadowDialog.getLatestDialog();
                        assertNotNull("Expected reconnect dialog to be shown", dialog);
                        assertTrue(
                                "Reconnect dialog should be an AppCompat/Material AlertDialog",
                                dialog instanceof AlertDialog);
                    });
        }
    }

    @Test
    public void showReconnectDialogIfNeeded_doesNothingWhenDisabled() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        sharedPreferences.edit().putBoolean("pref_reconnect", false).commit();

                        ActivityMainBinding binding =
                                ActivityMainBinding.inflate(activity.getLayoutInflater());
                        WeatherViewModel viewModel =
                                new ViewModelProvider(activity).get(WeatherViewModel.class);
                        UIEventDelegate delegate =
                                new UIEventDelegate(
                                        activity, binding, sharedPreferences, viewModel);

                        ShadowDialog.reset();
                        delegate.showReconnectDialogIfNeeded();

                        assertNull(ShadowDialog.getLatestDialog());
                    });
        }
    }

    @Test
    public void showLocationServicesDialog_doesNotStackDuplicateDialogs() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        ActivityMainBinding binding =
                                ActivityMainBinding.inflate(activity.getLayoutInflater());
                        WeatherViewModel viewModel =
                                new ViewModelProvider(activity).get(WeatherViewModel.class);
                        UIEventDelegate delegate =
                                new UIEventDelegate(
                                        activity, binding, sharedPreferences, viewModel);

                        ShadowDialog.reset();
                        delegate.showLocationServicesDialog();
                        delegate.showLocationServicesDialog();

                        assertTrue(
                                "Should only show one Location Services dialog at a time",
                                ShadowDialog.getShownDialogs().size() == 1);
                    });
        }
    }

    @Test
    public void showReconnectDialogIfNeeded_skipsWhenAlreadyConnected() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        sharedPreferences
                                .edit()
                                .putBoolean("pref_reconnect", true)
                                .putString(
                                        activity.getString(R.string.PREFERENCE_DEVICE_ADDRESS),
                                        "AA:BB:CC:DD:EE:FF")
                                .commit();

                        ((com.kresshy.weatherstation.fakes.FakeWeatherConnectionController)
                                        activity.connectionController)
                                .setConnectionState(
                                        com.kresshy.weatherstation.connection.ConnectionState
                                                .connected);
                        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

                        ActivityMainBinding binding =
                                ActivityMainBinding.inflate(activity.getLayoutInflater());
                        WeatherViewModel viewModel =
                                new ViewModelProvider(activity).get(WeatherViewModel.class);
                        UIEventDelegate delegate =
                                new UIEventDelegate(
                                        activity, binding, sharedPreferences, viewModel);

                        ShadowDialog.reset();
                        delegate.showReconnectDialogIfNeeded();

                        assertNull(
                                "Should not prompt reconnect when already connected",
                                ShadowDialog.getLatestDialog());
                    });
        }
    }
}
