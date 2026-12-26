package com.kresshy.weatherstation.fragment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;
import android.os.Looper;
import android.text.TextUtils;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;

import com.github.mikephil.charting.charts.LineChart;
import com.kresshy.weatherstation.R;
import com.kresshy.weatherstation.activity.WSActivity;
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
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import javax.inject.Inject;

/** UI contrast and layout tests for {@link DashboardFragment} (Phase 3 airfield tuning). */
@HiltAndroidTest
@RunWith(RobolectricTestRunner.class)
@Config(application = HiltTestApplication.class, sdk = 34)
public class DashboardUiContrastTest {

    @Rule public HiltAndroidRule hiltRule = new HiltAndroidRule(this);

    @Inject WeatherRepository weatherRepository;

    @Before
    public void init() {
        hiltRule.inject();
    }

    @Test
    public void launchStatusText_isSingleLineWithEllipsizeEnd() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        TextView statusText =
                                current.requireView().findViewById(R.id.launchStatusText);
                        assertEquals(1, statusText.getMaxLines());
                        assertEquals(TextUtils.TruncateAt.END, statusText.getEllipsize());
                    });
        }
    }

    @Test
    public void potentialThermal_usesDarkTextForSunlightContrast() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        FakeWeatherRepository fakeRepo = (FakeWeatherRepository) weatherRepository;
                        WeatherData sample = new WeatherData(2.5, 24.5, -65);
                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        sample,
                                        WeatherRepository.LaunchDecision.POTENTIAL,
                                        0.4,
                                        -0.2,
                                        62));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        TextView statusText =
                                current.requireView().findViewById(R.id.launchStatusText);
                        assertNotEquals(
                                "POTENTIAL amber banner should use dark text, not white",
                                Color.WHITE,
                                statusText.getCurrentTextColor());

                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        sample,
                                        WeatherRepository.LaunchDecision.LAUNCH,
                                        0.8,
                                        -0.5,
                                        88));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        assertEquals(
                                "LAUNCH green banner should use white text",
                                Color.WHITE,
                                statusText.getCurrentTextColor());
                    });
        }
    }

    @Test
    public void charts_useVisibleNonWhiteDescriptions() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        LineChart windChart =
                                current.requireView().findViewById(R.id.windSpeedChart);
                        LineChart tempChart =
                                current.requireView().findViewById(R.id.temperatureChart);

                        assertNotEquals(Color.WHITE, windChart.getDescription().getTextColor());
                        assertNotEquals(Color.WHITE, tempChart.getDescription().getTextColor());
                    });
        }
    }

    @Test
    public void nonDataStateUpdate_doesNotAppendDuplicateChartEntries() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        FakeWeatherRepository fakeRepo = (FakeWeatherRepository) weatherRepository;
                        WeatherData sample = new WeatherData(2.5, 24.5, -65);
                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        sample,
                                        WeatherRepository.LaunchDecision.LAUNCH,
                                        0.5,
                                        -0.2,
                                        80));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        // Trigger non-data state changes (should NOT duplicate chart entries)
                        fakeRepo.setLaunchDetectorEnabled(false);
                        Shadows.shadowOf(Looper.getMainLooper()).idle();
                        fakeRepo.setLaunchDetectorEnabled(true);
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        LineChart windChart =
                                current.requireView().findViewById(R.id.windSpeedChart);
                        assertEquals(1, windChart.getData().getDataSetByIndex(0).getEntryCount());
                    });
        }
    }

    @Test
    public void charts_enableAutoScaleMinMaxAndReleaseInitialMinLock() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        LineChart windChart =
                                current.requireView().findViewById(R.id.windSpeedChart);
                        LineChart tempChart =
                                current.requireView().findViewById(R.id.temperatureChart);
                        assertTrue(windChart.isAutoScaleMinMaxEnabled());
                        assertTrue(tempChart.isAutoScaleMinMaxEnabled());

                        FakeWeatherRepository fakeRepo = (FakeWeatherRepository) weatherRepository;
                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        new WeatherData(0.0, 20.0, -65),
                                        WeatherRepository.LaunchDecision.WAITING,
                                        0.0,
                                        0.0,
                                        0));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        new WeatherData(3.0, 22.0, -65),
                                        WeatherRepository.LaunchDecision.WAITING,
                                        0.2,
                                        0.1,
                                        30));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        assertTrue(
                                "Wind Y-axis minimum should auto-scale after >1 entry",
                                !windChart.getAxisLeft().isAxisMinCustom());
                        assertTrue(
                                "Temp Y-axis minimum should auto-scale after >1 entry",
                                !tempChart.getAxisLeft().isAxisMinCustom());
                    });
        }
    }

    @Test
    public void lastUpdatedText_showsStaleWarningAfterFiveSecondsWithoutData() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof DashboardFragment);

                        FakeWeatherRepository fakeRepo = (FakeWeatherRepository) weatherRepository;
                        fakeRepo.setProcessedWeatherData(
                                new ProcessedWeatherData(
                                        new WeatherData(2.5, 22.0, -65),
                                        WeatherRepository.LaunchDecision.WAITING,
                                        0.0,
                                        0.0,
                                        10));
                        Shadows.shadowOf(Looper.getMainLooper()).idle();

                        TextView lastUpdated =
                                current.requireView().findViewById(R.id.lastUpdatedText);
                        assertTrue(
                                "Fresh reading should not show Stale",
                                !lastUpdated.getText().toString().contains("Stale"));

                        Shadows.shadowOf(Looper.getMainLooper())
                                .idleFor(6, java.util.concurrent.TimeUnit.SECONDS);

                        assertTrue(
                                "After >5s without data, should show Stale indicator",
                                lastUpdated.getText().toString().contains("Stale"));
                    });
        }
    }
}
