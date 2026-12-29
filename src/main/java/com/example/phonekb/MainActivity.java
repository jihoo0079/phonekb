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
    private int modifier;
    private Button shift;
    private Button ctrl;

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

        LinearLayout r = row(root);
        key(r, "태블릿에서 찾게 하기", 1, () ->
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)));
        key(r, "태블릿 연결", 1, this::pickDevice);

        r = row(root);
        code(r, "Esc", 0x29, 1);
        String digits = "1234567890";
        for (int i = 0; i < 10; i++) code(r, digits.substring(i, i + 1), 0x1E + i, 1);
        code(r, "-", 0x2D, 1);
        code(r, "=", 0x2E, 1);
        code(r, "⌫", 0x2A, 2);

        r = row(root);
        code(r, "Tab", 0x2B, 1);
        letters(r, "qwertyuiop", "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ");

        r = row(root);
        letters(r, "asdfghjkl", "ㅁㄴㅇㄹㅎㅗㅓㅏㅣ");
        code(r, ";", 0x33, 1);
        code(r, "'", 0x34, 1);
        code(r, "Enter", 0x28, 2);

        r = row(root);
        shift = key(r, "Shift", 2, () -> toggle(0x02));
        letters(r, "zxcvbnm", "ㅋㅌㅊㅍㅠㅜㅡ");
        code(r, ",", 0x36, 1);
        code(r, ".", 0x37, 1);
        code(r, "/", 0x38, 1);
        code(r, "↑", 0x52, 1);

        r = row(root);
        ctrl = key(r, "Ctrl", 1.5f, () -> toggle(0x01));
        key(r, "한/영", 1.5f, () -> send(0x02, 0x2C));
        code(r, "Space", 0x2C, 6);
        code(r, "←", 0x50, 1);
        code(r, "↓", 0x51, 1);
        code(r, "→", 0x4F, 1);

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

    private LinearLayout row(LinearLayout root) {
        LinearLayout r = new LinearLayout(this);
        root.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        return r;
    }

    private Button key(LinearLayout row, String text, float weight, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);
        button.setOnClickListener(v -> {
            try { action.run(); }
            catch (SecurityException e) { status.setText("블루투스 권한을 허용해 주세요"); }
        });
        row.addView(button, new LinearLayout.LayoutParams(0, -1, weight));
        return button;
    }

    private void code(LinearLayout row, String text, int usage, float weight) {
        key(row, text, weight, () -> {
            send(modifier, usage);
            modifier = 0;
            showModifier();
        });
    }

    private void letters(LinearLayout row, String english, String korean) {
        for (int i = 0; i < english.length(); i++) {
            char c = english.charAt(i);
            code(row, c + " " + korean.charAt(i), 0x04 + c - 'a', 1);
        }
    }

    private void toggle(int bit) {
        modifier ^= bit;
        showModifier();
    }

    private void showModifier() {
        shift.setText((modifier & 0x02) != 0 ? "● Shift" : "Shift");
        ctrl.setText((modifier & 0x01) != 0 ? "● Ctrl" : "Ctrl");
    }

    private void send(int mod, int usage) {
        if (hid == null || host == null) {
            status.setText("먼저 태블릿을 연결하세요");
            return;
        }
        hid.sendReport(host, 1, new byte[]{(byte)mod, 0, (byte)usage, 0, 0, 0, 0, 0});
        hid.sendReport(host, 1, new byte[8]);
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
}
