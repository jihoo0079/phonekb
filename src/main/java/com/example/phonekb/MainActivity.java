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
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

public class MainActivity extends Activity {
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private boolean registered;
    private boolean korean;
    private int modifier;
    private int mode;
    private TextView status;
    private LinearLayout panel;
    private LinearLayout keyboard;
    private final LinearLayout[] pages = new LinearLayout[4];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Button> buttons = new ArrayList<>();
    private final ArrayList<String[]> labels = new ArrayList<>();
    private final ArrayList<Button> modButtons = new ArrayList<>();
    private final ArrayList<Integer> modBits = new ArrayList<>();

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
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        status = new TextView(this);
        status.setText("준비 중");
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 0, 0, 40);
        panel.addView(status);
        menu("태블릿에서 찾게 하기", () ->
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)));
        menu("태블릿 연결", this::pickDevice);
        root.addView(panel, new LinearLayout.LayoutParams(-1, -1));

        keyboard = new LinearLayout(this);
        keyboard.setOrientation(LinearLayout.VERTICAL);
        buildKeyboard();
        root.addView(keyboard, new LinearLayout.LayoutParams(-1, -1));
        setContentView(root);
        showKeyboard(false);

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

    private void buildKeyboard() {
        for (int i = 0; i < 4; i++) {
            pages[i] = new LinearLayout(this);
            pages[i].setOrientation(LinearLayout.VERTICAL);
            keyboard.addView(pages[i], new LinearLayout.LayoutParams(-1, 0, 4));
            pages[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }
        letterPage(pages[0]);
        symbolPage(pages[1]);
        programPage(pages[2]);
        shortcutPage(pages[3]);

        LinearLayout r = row(keyboard);
        mod(r, 1.3f, 0x01, "Ctrl");
        Button next = button(r, "1/4", 1.3f);
        next.setOnClickListener(v -> {
            pages[mode].setVisibility(View.GONE);
            mode = (mode + 1) % 4;
            pages[mode].setVisibility(View.VISIBLE);
            next.setText((mode + 1) + "/4");
        });
        mod(r, 1, 0x04, "Alt");
        Button lang = button(r, "한/영", 1.5f);
        lang.setOnClickListener(v -> {
            send(0x02, 0x2C);
            korean = !korean;
            refresh();
        });
        lang.setOnLongClickListener(v -> {
            korean = !korean;
            refresh();
            return true;
        });
        key(r, 6.9f, 0x2C, 0, "Space");
        key(r, 1, 0x50, 0, "←");
        key(r, 1, 0x51, 0, "↓");
        key(r, 1, 0x4F, 0, "→");
        refresh();
    }

    private void letterPage(LinearLayout page) {
        LinearLayout r = row(page);
        key(r, 1, 0x29, 0, "Esc");
        String digits = "1234567890";
        String symbols = "!@#$%^&\u002A()";
        for (int i = 0; i < 10; i++) {
            String d = digits.substring(i, i + 1);
            String s = symbols.substring(i, i + 1);
            add(r, 1, 0x1E + i, 0, new String[]{d, s, d, s});
        }
        key(r, 2, 0x2A, 0, "⌫");

        r = row(page);
        key(r, 1.5f, 0x2B, 0, "Tab");
        letters(r, 1, "qwertyuiop", "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ", "ㅃㅉㄸㄲㅆㅛㅕㅑㅒㅖ");

        r = row(page);
        key(r, 1.8f, 0x39, 0, "Caps");
        letters(r, 1, "asdfghjkl", "ㅁㄴㅇㄹㅎㅗㅓㅏㅣ", "ㅁㄴㅇㄹㅎㅗㅓㅏㅣ");
        key(r, 2.2f, 0x28, 0, "↵");

        r = row(page);
        mod(r, 2.5f, 0x02, "⇧");
        letters(r, 1.5f, "zxcvbnm", "ㅋㅌㅊㅍㅠㅜㅡ", "ㅋㅌㅊㅍㅠㅜㅡ");
        upKey(r);
    }

    private void symbolPage(LinearLayout page) {
        LinearLayout r = row(page);
        String symbols = "!@#$%^&\u002A()";
        for (int i = 0; i < 10; i++)
            key(r, 1, 0x1E + i, 0x02, symbols.substring(i, i + 1));
        key(r, 2, 0x2A, 0, "⌫");

        r = row(page);
        key(r, 1, 0x35, 0, "`");
        key(r, 1, 0x35, 0x02, "~");
        key(r, 1, 0x2D, 0, "-");
        key(r, 1, 0x2D, 0x02, "\u005F");
        key(r, 1, 0x2E, 0, "=");
        key(r, 1, 0x2E, 0x02, "+");
        key(r, 1, 0x31, 0, "\\");
        key(r, 1, 0x31, 0x02, "|");

        r = row(page);
        key(r, 1, 0x2F, 0, "[");
        key(r, 1, 0x30, 0, "]");
        key(r, 1, 0x2F, 0x02, "{");
        key(r, 1, 0x30, 0x02, "}");
        key(r, 1, 0x33, 0, ";");
        key(r, 1, 0x33, 0x02, ":");
        key(r, 1, 0x34, 0, "'");
        key(r, 1, 0x34, 0x02, "\"");
        key(r, 2, 0x28, 0, "↵");

        r = row(page);
        key(r, 2.1f, 0x36, 0, ",");
        key(r, 2.1f, 0x37, 0, ".");
        key(r, 2.2f, 0x36, 0x02, "<");
        key(r, 2.2f, 0x37, 0x02, ">");
        key(r, 2.2f, 0x38, 0, "/");
        key(r, 2.2f, 0x38, 0x02, "?");
        upKey(r);
    }

    private void programPage(LinearLayout page) {
        LinearLayout r = row(page);
        for (int i = 0; i < 12; i++) key(r, 1, 0x3A + i, 0, "F" + (i + 1));

        r = row(page);
        key(r, 1, 0x29, 0, "Esc");
        key(r, 1, 0x2B, 0, "Tab");
        key(r, 1, 0x49, 0, "Ins");
        key(r, 1, 0x4C, 0, "Del");
        key(r, 1, 0x2A, 0, "⌫");

        r = row(page);
        key(r, 1, 0x4A, 0, "Home");
        key(r, 1, 0x4D, 0, "End");
        key(r, 1, 0x4B, 0, "PgUp");
        key(r, 1, 0x4E, 0, "PgDn");
        key(r, 1, 0x28, 0, "↵");

        r = row(page);
        mod(r, 3.25f, 0x01, "Ctrl");
        mod(r, 3.25f, 0x08, "Win/Cmd");
        mod(r, 3.25f, 0x04, "Alt");
        key(r, 3.25f, 0x46, 0, "PrtSc");
        upKey(r);
    }

    private void shortcutPage(LinearLayout page) {
        LinearLayout r = row(page);
        key(r, 1, 0x06, 0x01, "복사");
        key(r, 1, 0x19, 0x01, "붙여넣기");
        key(r, 1, 0x1B, 0x01, "잘라내기");
        key(r, 1, 0x04, 0x01, "전체 선택");

        r = row(page);
        key(r, 1, 0x1D, 0x01, "실행 취소");
        key(r, 1, 0x1D, 0x03, "다시 실행");
        key(r, 1, 0x16, 0x01, "저장");
        key(r, 1, 0x09, 0x01, "찾기");

        r = row(page);
        key(r, 1, 0x05, 0x01, "굵게");
        key(r, 1, 0x0C, 0x01, "기울임");
        key(r, 1, 0x18, 0x01, "밑줄");
        key(r, 1, 0x2B, 0x04, "앱 전환");

        r = row(page);
        key(r, 4.3f, 0x17, 0x01, "새 탭");
        key(r, 4.3f, 0x1A, 0x01, "탭 닫기");
        key(r, 4.4f, 0x15, 0x01, "새로고침");
        upKey(r);
    }

    private void upKey(LinearLayout r) {
        key(r, 1, 0x52, 0, "↑");
        r.addView(new View(this), new LinearLayout.LayoutParams(0, -1, 1));
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout r = new LinearLayout(this);
        parent.addView(r, new LinearLayout.LayoutParams(-1, 0, 1));
        return r;
    }

    private Button button(LinearLayout r, String text, float weight) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(0, 0, 0, 0);
        r.addView(button, new LinearLayout.LayoutParams(0, -1, weight));
        return button;
    }

    private void menu(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(v -> {
            try { action.run(); }
            catch (SecurityException e) { status.setText("블루투스 권한을 허용해 주세요"); }
        });
        panel.addView(button, new LinearLayout.LayoutParams(-1, 220));
    }

    private void key(LinearLayout r, float weight, int usage, int force, String text) {
        add(r, weight, usage, force, new String[]{text, text, text, text});
    }

    private void letters(LinearLayout r, float weight, String english, String ko, String koShift) {
        for (int i = 0; i < english.length(); i++) {
            char c = english.charAt(i);
            add(r, weight, 0x04 + c - 'a', 0, new String[]{
                String.valueOf(c), String.valueOf(Character.toUpperCase(c)),
                ko.substring(i, i + 1), koShift.substring(i, i + 1)});
        }
    }

    private void add(LinearLayout r, float weight, int usage, int force, String[] text) {
        Button button = button(r, text[0], weight);
        buttons.add(button);
        labels.add(text);
        Runnable repeat = new Runnable() {
            public void run() {
                send(modifier | force, usage);
                handler.postDelayed(this, 50);
            }
        };
        button.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.setPressed(true);
                send(modifier | force, usage);
                handler.postDelayed(repeat, 400);
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.setPressed(false);
                handler.removeCallbacks(repeat);
                if (modifier != 0) {
                    modifier = 0;
                    refresh();
                }
            }
            return true;
        });
    }

    private void mod(LinearLayout r, float weight, int bit, String text) {
        Button button = button(r, text, weight);
        button.setTag(text);
        modButtons.add(button);
        modBits.add(bit);
        button.setOnClickListener(v -> {
            modifier ^= bit;
            refresh();
        });
    }

    private void refresh() {
        int index = (korean ? 2 : 0) + ((modifier & 0x02) != 0 ? 1 : 0);
        for (int i = 0; i < buttons.size(); i++) buttons.get(i).setText(labels.get(i)[index]);
        for (int i = 0; i < modButtons.size(); i++) {
            Button button = modButtons.get(i);
            String mark = (modifier & modBits.get(i)) != 0 ? "● " : "";
            button.setText(mark + button.getTag());
        }
    }

    private void send(int mod, int usage) {
        if (hid == null || host == null) return;
        hid.sendReport(host, 1, new byte[]{(byte)mod, 0, (byte)usage, 0, 0, 0, 0, 0});
        hid.sendReport(host, 1, new byte[8]);
    }

    private void showKeyboard(boolean show) {
        panel.setVisibility(show ? View.GONE : View.VISIBLE);
        keyboard.setVisibility(show ? View.VISIBLE : View.GONE);
        setRequestedOrientation(show ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        fullScreen(show);
    }

    private void fullScreen(boolean on) {
        getWindow().getDecorView().setSystemUiVisibility(on
            ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            : 0);
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) fullScreen(host != null);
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
            public void onServiceDisconnected(int profile) {
                hid = null;
                host = null;
                showKeyboard(false);
            }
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
                if (!isRegistered) {
                    host = null;
                    showKeyboard(false);
                }
            }
            @Override public void onConnectionStateChanged(BluetoothDevice d, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    host = d;
                    showKeyboard(true);
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    host = null;
                    status.setText("연결 끊김");
                    showKeyboard(false);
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
