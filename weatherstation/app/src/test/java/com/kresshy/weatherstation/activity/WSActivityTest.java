package com.kresshy.weatherstation.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.test.core.app.ActivityScenario;

import com.kresshy.weatherstation.R;
import com.kresshy.weatherstation.fakes.FakeWeatherRepository;
import com.kresshy.weatherstation.repository.WeatherRepository;

import dagger.hilt.android.testing.HiltAndroidRule;
import dagger.hilt.android.testing.HiltAndroidTest;
import dagger.hilt.android.testing.HiltTestApplication;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import javax.inject.Inject;

/**
 * UI Integration tests for {@link WSActivity}. Verifies that the activity correctly handles
 * dependency injection and navigation transitions.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner.class)
@Config(application = HiltTestApplication.class, sdk = 34)
public class WSActivityTest {

    @Rule public HiltAndroidRule hiltRule = new HiltAndroidRule(this);

    @Inject WeatherRepository weatherRepository;

    @Before
    public void init() {
        hiltRule.inject();
    }

    /** Verifies that Hilt correctly injects the {@link FakeWeatherRepository} into the activity. */
    @Test
    public void activityLaunch_InjectsFakeRepository() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        assertNotNull(activity.weatherRepository);
                        assertNotNull(activity.connectionController);
                        assertTrue(
                                "Repository should be the fake one",
                                activity.weatherRepository instanceof FakeWeatherRepository);
                    });
        }
    }

    /** Verifies that unreachable GraphViewFragment is not present in the navigation graph. */
    @Test
    public void navGraph_doesNotContainGraphViewFragment() {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        NavHostFragment navHost =
                                (NavHostFragment)
                                        activity.getSupportFragmentManager()
                                                .findFragmentById(R.id.nav_host_fragment);
                        assertNotNull(navHost);
                        NavController navController = navHost.getNavController();
                        for (NavDestination destination : navController.getGraph()) {
                            assertFalse(
                                    "GraphViewFragment should be removed from nav_graph",
                                    destination.toString().contains("GraphViewFragment"));
                        }
                    });
        }
    }

    /** Verifies that unused legacy permissions are removed and required permissions remain. */
    @Test
    public void manifest_excludesUnusedPermissionsAndKeepsRequired() throws Exception {
        try (ActivityScenario<WSActivity> scenario = ActivityScenario.launch(WSActivity.class)) {
            scenario.onActivity(
                    activity -> {
                        try {
                            PackageInfo info =
                                    activity.getPackageManager()
                                            .getPackageInfo(
                                                    activity.getPackageName(),
                                                    PackageManager.GET_PERMISSIONS);
                            Set<String> declared =
                                    new HashSet<>(Arrays.asList(info.requestedPermissions));

                            assertFalse(declared.contains(Manifest.permission.INTERNET));
                            assertFalse(declared.contains(Manifest.permission.ACCESS_WIFI_STATE));
                            assertFalse(declared.contains(Manifest.permission.CHANGE_WIFI_STATE));
                            assertFalse(
                                    declared.contains(Manifest.permission.ACCESS_NETWORK_STATE));
                            assertFalse(
                                    declared.contains(Manifest.permission.CHANGE_NETWORK_STATE));
                            assertFalse(declared.contains(Manifest.permission.WAKE_LOCK));
                            assertFalse(
                                    declared.contains(Manifest.permission.WRITE_EXTERNAL_STORAGE));

                            assertTrue(declared.contains(Manifest.permission.BLUETOOTH_CONNECT));
                            assertTrue(declared.contains(Manifest.permission.BLUETOOTH_SCAN));
                            assertTrue(declared.contains(Manifest.permission.ACCESS_FINE_LOCATION));
                            assertTrue(declared.contains(Manifest.permission.FOREGROUND_SERVICE));
                            assertTrue(declared.contains(Manifest.permission.POST_NOTIFICATIONS));
                        } catch (PackageManager.NameNotFoundException e) {
                            throw new AssertionError(e);
                        }
                    });
        }
    }
}
