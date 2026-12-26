package com.kresshy.weatherstation.bluetooth;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Build;
import android.view.View;
import android.widget.FrameLayout;

import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;

import com.kresshy.weatherstation.R;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

/** Unit tests for {@link BluetoothDeviceRecyclerAdapter}. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = Build.VERSION_CODES.R)
public class BluetoothDeviceRecyclerAdapterTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.setTheme(R.style.AppTheme);
    }

    @Test
    public void bindsHeadersBleBadgesAndPairActions() {
        BluetoothDevice bleUnpaired = mock(BluetoothDevice.class);
        when(bleUnpaired.getName()).thenReturn("WS-HM10");
        when(bleUnpaired.getAddress()).thenReturn("D4:36:39:91:A2:10");
        when(bleUnpaired.getBondState()).thenReturn(BluetoothDevice.BOND_NONE);
        when(bleUnpaired.getType()).thenReturn(BluetoothDevice.DEVICE_TYPE_LE);

        SimulatorDevice simulator =
                new SimulatorDevice("Simulator Station", SimulatorDevice.SIMULATOR_ADDRESS);

        List<BluetoothDeviceRecyclerAdapter.DisplayItem> items =
                Arrays.asList(
                        new BluetoothDeviceRecyclerAdapter.DisplayItem("Paired Devices"),
                        new BluetoothDeviceRecyclerAdapter.DisplayItem(simulator),
                        new BluetoothDeviceRecyclerAdapter.DisplayItem("Available Devices"),
                        new BluetoothDeviceRecyclerAdapter.DisplayItem(bleUnpaired));

        BluetoothDeviceRecyclerAdapter adapter = new BluetoothDeviceRecyclerAdapter(context, items);
        BluetoothDeviceRecyclerAdapter.OnDeviceClickListener deviceClickListener =
                mock(BluetoothDeviceRecyclerAdapter.OnDeviceClickListener.class);
        BluetoothDeviceRecyclerAdapter.OnPairClickListener pairClickListener =
                mock(BluetoothDeviceRecyclerAdapter.OnPairClickListener.class);
        adapter.setOnDeviceClickListener(deviceClickListener);
        adapter.setOnPairClickListener(pairClickListener);

        FrameLayout parent = new FrameLayout(context);

        // Header item
        RecyclerView.ViewHolder headerHolder =
                adapter.onCreateViewHolder(parent, adapter.getItemViewType(0));
        adapter.onBindViewHolder(headerHolder, 0);
        assertEquals(4, adapter.getItemCount());

        // Simulator item (paired, no BLE badge, no PAIR button)
        RecyclerView.ViewHolder simHolder =
                adapter.onCreateViewHolder(parent, adapter.getItemViewType(1));
        adapter.onBindViewHolder(simHolder, 1);
        assertEquals(View.GONE, simHolder.itemView.findViewById(R.id.badge_ble).getVisibility());
        assertEquals(
                View.GONE, simHolder.itemView.findViewById(R.id.btn_pair_device).getVisibility());
        simHolder.itemView.performClick();
        verify(deviceClickListener).onDeviceClick(simulator);

        // Unpaired BLE item (BLE badge visible, PAIR button visible and clickable)
        RecyclerView.ViewHolder bleHolder =
                adapter.onCreateViewHolder(parent, adapter.getItemViewType(3));
        adapter.onBindViewHolder(bleHolder, 3);
        assertEquals(View.VISIBLE, bleHolder.itemView.findViewById(R.id.badge_ble).getVisibility());
        View pairBtn = bleHolder.itemView.findViewById(R.id.btn_pair_device);
        assertEquals(View.VISIBLE, pairBtn.getVisibility());
        pairBtn.performClick();
        verify(pairClickListener).onPairClick(bleUnpaired);
    }
}
