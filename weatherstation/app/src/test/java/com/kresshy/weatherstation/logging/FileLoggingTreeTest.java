package com.kresshy.weatherstation.logging;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Unit tests for {@link FileLoggingTree}. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
public class FileLoggingTreeTest {

    private Context context;
    private File logsDir;
    private FileLoggingTree tree;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        logsDir = new File(context.getExternalFilesDir(null), "logs");
        cleanDir(logsDir);
        tree = new FileLoggingTree(context);
    }

    @After
    public void tearDown() {
        cleanDir(logsDir);
    }

    private void cleanDir(File dir) {
        if (dir != null && dir.exists()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
        }
    }

    @Test
    public void log_writesHtmlEntryToLogsDirectory() throws Exception {
        tree.log(Log.INFO, "TestTag", "Airfield test message", null);
        // Wait briefly for the single-threaded executor to flush
        Thread.sleep(300);

        File[] files = logsDir.listFiles((d, name) -> name.endsWith(".html"));
        assertTrue("Expected an HTML log file to be created", files != null && files.length == 1);

        String content = new String(Files.readAllBytes(files[0].toPath()), StandardCharsets.UTF_8);
        assertTrue(content.contains("TestTag"));
        assertTrue(content.contains("Airfield test message"));
    }

    @Test
    public void cleanup_deletesExpiredLogsAndKeepsRecentLogs() throws Exception {
        logsDir.mkdirs();
        File oldLog = new File(logsDir, "old.html");
        File recentLog = new File(logsDir, "recent.html");
        assertTrue(oldLog.createNewFile());
        assertTrue(recentLog.createNewFile());

        long tenDaysAgo = System.currentTimeMillis() - (10L * 24 * 60 * 60 * 1000);
        assertTrue(oldLog.setLastModified(tenDaysAgo));

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().putString("pref_logging_days", "3").commit();

        tree.cleanup();
        Thread.sleep(300);

        assertFalse("Old log file should be deleted", oldLog.exists());
        assertTrue("Recent log file should be kept", recentLog.exists());
    }
}
