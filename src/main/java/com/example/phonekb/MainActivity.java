package com.example.phonekb;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private boolean registered;
    private TextView status;

    private static final byte[] DESCRIPTOR = {
        0x05,0x01, 0x09,0x06, (byte)0xA1,0x01, (byte)0x85,0x01,
        0x05,0x07, 0x19,(byte)0xE0, 0x29,(byte)0xE7, 0x15,0x00, 0x25,0x01,
        0x75,0x01, (byte)0x95,0x08, (byte)0x81,0x02,
        (byte)0x95,0x01, 0x75,0x08, (byte)0x81,0x01,
        (byte)0x95,0x06, 0x75,0x08, 0x15,0x00, 0x25,0x65,
        0x05,0x07, 0x19,0x00, 0x29,0x65, (byte)0x81,0x00, (byte)0xC0
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setText("준비 중");
        root.addView(status);
        addButton(root, "1. 태블릿에서 내 폰 찾게 하기", () ->
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)));
        addButton(root, "2. 페어링된 태블릿 연결", this::pickDevice);
        addButton(root, "a", () -> tap((byte)0x04));
        setContentView(root);

        adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        } else {
            start();
        }
    }

    private void addButton(LinearLayout root, String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(v -> {
            try { action.run(); }
            catch (SecurityException e) { status.setText("블루투스 권한을 허용해 주세요"); }
        });
        root.addView(button);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) start();
        else status.setText("블루투스 권한이 필요해요");
    }

    private void start() {
        if (adapter == null || !adapter.isEnabled()) {
            status.setText("블루투스를 켜고 앱을 다시 실행하세요");
            return;
        }
        boolean ok = adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                hid = (BluetoothHidDevice) proxy;
                register();
            }
            public void onServiceDisconnected(int profile) { hid = null; }
        }, BluetoothProfile.HID_DEVICE);
        if (!ok) status.setText("이 폰은 블루투스 키보드 기능을 지원하지 않아요");
    }

    private void register() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
            "PhoneKB", "Keyboard", "me", BluetoothHidDevice.SUBCLASS1_KEYBOARD, DESCRIPTOR);
        hid.registerApp(sdp, null, null, getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override public void onAppStatusChanged(BluetoothDevice d, boolean isRegistered) {
                registered = isRegistered;
                status.setText(isRegistered ? "키보드 준비 완료" : "키보드 등록 안 됨");
            }
            @Override public void onConnectionStateChanged(BluetoothDevice d, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    host = d;
                    status.setText("연결됨");
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    host = null;
                    status.setText("연결 끊김");
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (hid != null && !registered) register();
    }

    private void pickDevice() {
        if (hid == null) return;
        ArrayList<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        String[] names = new String[devices.size()];
        for (int i = 0; i < names.length; i++) names[i] = devices.get(i).getName();
        new AlertDialog.Builder(this).setTitle("태블릿 선택")
            .setItems(names, (dialog, i) -> hid.connect(devices.get(i))).show();
    }

    private void tap(byte key) {
        if (hid == null || host == null) {
            status.setText("먼저 태블릿을 연결하세요");
            return;
        }
        hid.sendReport(host, 1, new byte[]{0, 0, key, 0, 0, 0, 0, 0});
        hid.sendReport(host, 1, new byte[8]);
    }
}
