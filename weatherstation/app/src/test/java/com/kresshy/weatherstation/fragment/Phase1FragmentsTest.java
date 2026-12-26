package com.kresshy.weatherstation.fragment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;

import com.kresshy.weatherstation.R;
import com.kresshy.weatherstation.activity.WSActivity;

import dagger.hilt.android.testing.HiltAndroidRule;
import dagger.hilt.android.testing.HiltAndroidTest;
import dagger.hilt.android.testing.HiltTestApplication;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;

/** Fragment UI hygiene tests for Settings, LogManager, and BluetoothDeviceList. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner.class)
@Config(application = HiltTestApplication.class, sdk = 34)
public class Phase1FragmentsTest {

    @Rule public HiltAndroidRule hiltRule = new HiltAndroidRule(this);

    @Before
    public void init() {
        hiltRule.inject();
    }

    @Test
    public void settingsFragment_doesNotForceHardcodedWhiteBackground() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        navHost.getNavController().navigate(R.id.settingsFragment);
                        navHost.getChildFragmentManager().executePendingTransactions();

                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof SettingsFragment);
                        assertNotNull(current.getView());

                        if (current.getView().getBackground() instanceof ColorDrawable) {
                            int color =
                                    ((ColorDrawable) current.getView().getBackground()).getColor();
                            assertTrue(
                                    "SettingsFragment should not force Color.WHITE",
                                    color != Color.WHITE);
                        }
                    });
        }
    }

    @Test
    public void logManagerFragment_showsEmptyStateWhenNoLogs() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        File logsDir = new File(activity.getExternalFilesDir(null), "logs");
                        if (logsDir.exists()) {
                            File[] existing = logsDir.listFiles();
                            if (existing != null) {
                                for (File f : existing) {
                                    f.delete();
                                }
                            }
                        }

                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        navHost.getNavController().navigate(R.id.logManagerFragment);
                        navHost.getChildFragmentManager().executePendingTransactions();

                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof LogManagerFragment);
                        View root = current.requireView();

                        assertEquals(
                                View.VISIBLE,
                                root.findViewById(R.id.emptyLogsView).getVisibility());
                        assertEquals(
                                View.GONE, root.findViewById(R.id.recyclerView).getVisibility());
                    });
        }
    }

    @Test
    public void logManagerFragment_hidesEmptyStateWhenLogsExist() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        File logsDir = new File(activity.getExternalFilesDir(null), "logs");
                        logsDir.mkdirs();
                        File logFile = new File(logsDir, "test-log.html");
                        try {
                            assertTrue(logFile.createNewFile() || logFile.exists());
                        } catch (IOException e) {
                            throw new AssertionError(e);
                        }

                        try {
                            NavHostFragment navHost =
                                    (NavHostFragment)
                                            activity.getSupportFragmentManager()
                                                    .findFragmentById(R.id.nav_host_fragment);
                            assertNotNull(navHost);
                            navHost.getNavController().navigate(R.id.logManagerFragment);
                            navHost.getChildFragmentManager().executePendingTransactions();

                            Fragment current =
                                    navHost.getChildFragmentManager()
                                            .getPrimaryNavigationFragment();
                            assertTrue(current instanceof LogManagerFragment);
                            View root = current.requireView();

                            assertEquals(
                                    View.GONE,
                                    root.findViewById(R.id.emptyLogsView).getVisibility());
                            assertEquals(
                                    View.VISIBLE,
                                    root.findViewById(R.id.recyclerView).getVisibility());
                        } finally {
                            logFile.delete();
                        }
                    });
        }
    }

    @Test
    public void bluetoothDeviceListFragment_showsEmptyStateWhenNoDevices() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        navHost.getNavController().navigate(R.id.bluetoothDeviceListFragment);
                        navHost.getChildFragmentManager().executePendingTransactions();

                        Fragment current =
                                navHost.getChildFragmentManager().getPrimaryNavigationFragment();
                        assertTrue(current instanceof BluetoothDeviceListFragment);
                        View root = current.requireView();

                        assertEquals(
                                View.VISIBLE,
                                root.findViewById(R.id.emptyDevicesView).getVisibility());
                        assertEquals(
                                View.GONE,
                                root.findViewById(R.id.recyclerview_bluetooth_devices)
                                        .getVisibility());
                    });
        }
    }
}
