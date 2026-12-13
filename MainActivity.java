package com.wifiscan.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.DhcpInfo;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    interface Task {
        void run() throws Exception;
    }

    interface Callback {
        void got(String s);
    }

    private static final int RADAR = 1, DEVICES = 2, HUNT = 3, SPEED = 4, AUDIT = 5, TOOLS = 6, INFO = 7, BT = 8, MORE = 9;
    private static final String[] TAB_NAMES = {"", "RADAR", "DEVICES", "HUNT", "SPEED", "AUDIT", "TOOLS", "INFO", "BT", "MORE"};

    private static final int[] PORTS = {21, 22, 23, 53, 80, 139, 443, 445, 554, 631,
            5555, 7000, 8008, 8009, 8080, 9100, 62078};

    // device row fields
    private static final int IP = 0, MAC = 1, HOST = 2, VEN = 3, TYPE = 4, PING = 5, OPEN = 6,
            TAG = 7, FLAG = 8, NAME = 9;

    private static final String[][] SERVICES = {
            {"21", "FTP"}, {"22", "SSH"}, {"23", "Telnet"}, {"25", "SMTP"}, {"53", "DNS"},
            {"80", "HTTP"}, {"110", "POP3"}, {"111", "RPC"}, {"135", "MS-RPC"},
            {"139", "NetBIOS"}, {"143", "IMAP"}, {"443", "HTTPS"}, {"445", "SMB file sharing"},
            {"515", "Printer LPD"}, {"548", "Apple file sharing"}, {"554", "Camera stream RTSP"},
            {"631", "Printer IPP"}, {"993", "IMAPS"}, {"1723", "VPN PPTP"}, {"1883", "MQTT smart home"},
            {"3306", "MySQL"}, {"3389", "Remote Desktop"}, {"5000", "UPnP / NAS web"},
            {"5432", "PostgreSQL"}, {"5555", "Android ADB"}, {"5900", "VNC screen share"},
            {"6379", "Redis"}, {"7000", "AirPlay"}, {"7547", "Router remote mgmt TR-069"},
            {"8000", "Web (alt)"}, {"8008", "Chromecast"},
            {"8009", "Chromecast"}, {"8080", "Web (alt)"}, {"8443", "HTTPS (alt)"},
            {"8888", "Web (alt)"}, {"9000", "Web / media"}, {"9100", "Printer RAW"},
            {"32400", "Plex media"}, {"62078", "iPhone sync"}};

    private static final String[] TOOL_ITEMS = {
            ">> PING\nSend pings to any address, for example google.com",
            ">> LIVE PING GRAPH\nWatch the connection to a server live on a graph",
            ">> TRACEROUTE\nSee every hop between you and a server",
            ">> DNS LOOKUP\nFind the IP addresses of a website",
            ">> IP LOOKUP\nWho owns an IP or website: provider and location",
            ">> PORT SCAN\nCheck common ports of any host you own",
            ">> PORT RANGE SCAN\nScan your own host from port A to port B",
            ">> WEBSITE CHECK\nIs a site up? Speed, server and SSL certificate dates",
            ">> DNS SPEED TEST\nFind which DNS server is fastest for you",
            ">> SUBNET CALCULATOR\nYour network range, mask and host count",
            ">> WAKE-ON-LAN\nTurn on a PC by its MAC address",
            ">> MAC LOOKUP\nFind the maker of any MAC address",
            ">> PASSWORD GENERATOR\nMake strong random passwords for your Wi-Fi",
            ">> OPEN ROUTER PAGE\nOpen your router settings in the browser"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private Button[] tabs = new Button[10];
    private TextView info;
    private ProgressBar bar;
    private FrameLayout visual;
    private RadarView radar;
    private ChannelView channels;
    private GraphView graph;
    private ListView listView;
    private ArrayAdapter<String> adapter;

    private volatile int mode = 0;
    private volatile boolean hunting = false;
    private final ThreadLocal<Integer> owner = new ThreadLocal<Integer>();
    private final AtomicInteger running = new AtomicInteger();
    private volatile double lastSmooth = -60;
    private volatile int lastFreq = 2437;
    private volatile boolean soundOn = true;
    private volatile String huntBssid = null;
    private volatile int huntKind = 0;
    private volatile List<String[]> btRows = new ArrayList<String[]>();
    private volatile long lastBtShow = 0L;
    private volatile boolean btBaseline = false;
    private volatile boolean btDone = false;
    private volatile boolean watching = false;
    private volatile boolean appActive = true;
    private volatile boolean btLive = false;
    private volatile boolean btScanning = false;
    private volatile int btFilter = 0;
    private volatile TreeMap<String, String[]> btFound = null;
    private List<String> shownItems = new ArrayList<String>();
    private TextView ovFilter, ovLive;
    private volatile String huntName = "";
    private volatile List<String[]> netRows = new ArrayList<String[]>();
    private volatile boolean scanDone = false;
    private boolean toolGraph = false;
    private TextView ovToggle, ovPlus, ovMinus, ovSound, ovCal, ovMark;
    private final List<String[]> walkSpots = new ArrayList<String[]>();
    private volatile boolean walking = false;
    private volatile double walkRssi = -70;
    private volatile boolean typing = true;
    private volatile int scanToken = 0;
    private boolean showChannels = false;
    private int pending = 0;

    private volatile List<String[]> devices = new ArrayList<String[]>();

    // ------------------------------------------------------------------
    // UI
    // ------------------------------------------------------------------
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("hawk", MODE_PRIVATE);
        soundOn = prefs.getBoolean("sound", true);
        RadarView.feet = prefs.getBoolean("feet", false);
        getWindow().setStatusBarColor(Hx.BG);
        getWindow().setNavigationBarColor(Hx.BG);

        int pad = (int) Hx.dp(this, 8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Hx.BG);
        root.setPadding(pad, pad, pad, pad);

        FrameLayout header = new FrameLayout(this);
        header.addView(new MatrixView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView title = new TextView(this);
        title.setText("NETHAWK");
        title.setTextSize(22);
        title.setTextColor(Hx.GREEN);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        title.setLetterSpacing(0.3f);
        title.setShadowLayer(14f, 0f, 0f, Hx.GREEN);
        header.addView(title, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Hx.dp(this, 52)));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        for (int m = 1; m <= 4; m++) {
            tabs[m] = makeTab(m);
            row1.addView(tabs[m], tabParams());
        }
        root.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        for (int m = 5; m <= 9; m++) {
            tabs[m] = makeTab(m);
            row2.addView(tabs[m], tabParams());
        }
        root.addView(row2);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        if (bar.getIndeterminateDrawable() != null) {
            bar.getIndeterminateDrawable().setColorFilter(Hx.GREEN, PorterDuff.Mode.SRC_IN);
        }
        bar.setVisibility(View.INVISIBLE);
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Hx.dp(this, 4)));

        info = new TextView(this);
        info.setTextSize(12);
        info.setTextColor(Hx.GREEN);
        info.setTypeface(Typeface.MONOSPACE);
        info.setMaxLines(11);
        info.setPadding(0, pad, 0, pad);
        root.addView(info);

        visual = new FrameLayout(this);
        radar = new RadarView(this);
        channels = new ChannelView(this);
        graph = new GraphView(this);
        visual.addView(radar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        visual.addView(channels, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        visual.addView(graph, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        visual.setVisibility(View.GONE);
        radar.setOnBlipListener(new RadarView.OnBlipListener() {
            @Override
            public void onBlip(RadarView.Blip bl) {
                setInfo(bl.info);
            }
        });
        ovToggle = overlay("CHANNELS", Gravity.TOP | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showChannels = !showChannels;
                applyVisual();
            }
        });
        ovPlus = overlay("+", Gravity.BOTTOM | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                radar.zoomIn();
            }
        });
        ovMinus = overlay("-", Gravity.BOTTOM | Gravity.RIGHT, 46, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                radar.zoomOut();
            }
        });
        ovSound = overlay("SOUND ON", Gravity.TOP | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                soundOn = !soundOn;
                prefs.edit().putBoolean("sound", soundOn).apply();
                ovSound.setText(soundOn ? "SOUND ON" : "SOUND OFF");
            }
        });
        ovCal = overlay("SET 1 m", Gravity.BOTTOM | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calibrate();
            }
        });
        ovMark = overlay("MARK SPOT", Gravity.BOTTOM | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                markSpot();
            }
        });
        ovFilter = overlay("SHOW: ALL", Gravity.TOP | Gravity.LEFT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btFilter = (btFilter + 1) % 4;
                String[] names = {"SHOW: ALL", "SHOW: NAMED", "SHOW: PAIRED", "SHOW: TRACKERS"};
                ovFilter.setText(names[btFilter]);
                TreeMap<String, String[]> f = btFound;
                if (f != null) showBt(f, true);
            }
        });
        ovLive = overlay("LIVE: OFF", Gravity.TOP | Gravity.RIGHT, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                btLive = !btLive;
                ovLive.setText(btLive ? "LIVE: ON" : "LIVE: OFF");
                if (mode == BT) startTab(BT);
            }
        });
        ovSound.setText(soundOn ? "SOUND ON" : "SOUND OFF");
        root.addView(visual, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Hx.dp(this, 230)));

        listView = new ListView(this);
        listView.setDivider(new ColorDrawable(Color.TRANSPARENT));
        listView.setDividerHeight((int) Hx.dp(this, 6));
        listView.setSelector(new ColorDrawable(0x2200FF41));
        adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1,
                new ArrayList<String>()) {
            @Override
            public View getView(int pos, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convert, parent);
                String s = getItem(pos);
                int col = Hx.TEXT;
                if (s.startsWith("[FAIL]") || s.contains("[NEW!]") || s.contains("OPEN (no password")) {
                    col = Hx.RED;
                } else if (s.startsWith("[WARN]") || s.contains("WEP") || s.contains("WPA (old)")) {
                    col = Hx.AMBER;
                } else if (s.startsWith("[ OK ]")) {
                    col = Hx.GREEN;
                } else if (s.startsWith(">>")) {
                    col = Hx.CYAN;
                }
                t.setTextColor(col);
                t.setTextSize(12);
                t.setTypeface(Typeface.MONOSPACE);
                GradientDrawable g = new GradientDrawable();
                g.setColor(Hx.PANEL);
                g.setStroke(1, col == Hx.TEXT ? Hx.DIM : col);
                g.setCornerRadius(Hx.dp(MainActivity.this, 8));
                t.setBackground(g);
                int pd = (int) Hx.dp(MainActivity.this, 10);
                t.setPadding(pd, pd, pd, pd);
                return t;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                if (mode == MORE) runMore(pos);
                else if (mode == BT) showBtMenu(pos);
                else if (mode == RADAR) showNetMenu(pos);
                else if (mode == DEVICES) showDeviceMenu(pos);
                else if (mode == TOOLS) runTool(pos);
            }
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        for (int m = 1; m <= 9; m++) styleTab(tabs[m], false);
        typeBanner("root@nethawk:~# ./start\n"
                + "[+] RADAR DEVICES HUNT SPEED AUDIT TOOLS INFO BT MORE\n"
                + "[+] tap a tab to begin\n"
                + "[!] use only on networks you own or may test\n");
        if (prefs.getBoolean("guard_on", false)) guardStart();
    }

    @Override
    protected void onPause() {
        appActive = false;
        boolean was = hunting || walking;
        hunting = false;
        walking = false;
        super.onPause();
        if (was) setInfo("> stopped because you left the app. Open a tab to start again.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        appActive = true;
    }

    private LinearLayout.LayoutParams tabParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int m = (int) Hx.dp(this, 2);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private TextView overlay(String text, int gravity, int rightMarginDp, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(11);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setTextColor(Hx.GREEN);
        int pd = (int) Hx.dp(this, 8);
        t.setPadding(pd, pd / 2, pd, pd / 2);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xCC0A170D);
        g.setStroke(1, Hx.GREEN);
        g.setCornerRadius(Hx.dp(this, 6));
        t.setBackground(g);
        t.setOnClickListener(l);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, gravity);
        int m = (int) Hx.dp(this, 6);
        lp.setMargins(m, m, m + (int) Hx.dp(this, rightMarginDp), m);
        t.setVisibility(View.GONE);
        visual.addView(t, lp);
        return t;
    }

    private void calibrate() {
        if (!hunting) {
            setInfo("> start HUNT first, stand 1 m from the router, then tap SET 1 m");
            return;
        }
        if (huntKind == 1) {
            prefs.edit().putFloat("btref", (float) lastSmooth).apply();
            setInfo(String.format(Locale.US,
                    "[ OK ] calibrated: %.0f dBm now counts as 1 metre for Bluetooth.", lastSmooth));
            return;
        }
        float ref = (float) lastSmooth;
        prefs.edit().putFloat(lastFreq < 4900 ? "ref24" : "ref5", ref).apply();
        setInfo(String.format(Locale.US,
                "[ OK ] calibrated: %.0f dBm now counts as 1 metre.\nDistances are more accurate in your home now.", ref));
    }

    private Button makeTab(final int m) {
        Button bt = new Button(this);
        bt.setText(TAB_NAMES[m]);
        bt.setTextSize(10);
        bt.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        bt.setPadding(0, 0, 0, 0);
        bt.setMinHeight(0);
        bt.setMinimumHeight((int) Hx.dp(this, 38));
        bt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onTab(m);
            }
        });
        return bt;
    }

    private void styleTab(Button bt, boolean sel) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(sel ? Hx.GREEN : Hx.PANEL);
        g.setStroke((int) Hx.dp(this, 1), sel ? Hx.GREEN : Hx.DIM);
        g.setCornerRadius(Hx.dp(this, 8));
        bt.setBackground(g);
        bt.setTextColor(sel ? Color.BLACK : Hx.GREEN);
    }

    private void typeBanner(final String text) {
        typing = true;
        final int[] i = {0};
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (!typing) return;
                if (i[0] <= text.length()) {
                    info.setText(text.substring(0, i[0]) + "_");
                    i[0]++;
                    ui.postDelayed(this, 12);
                } else {
                    info.setText(text);
                }
            }
        });
    }

    private void selectTab(int m) {
        mode = m;
        scanToken++;
        toolGraph = false;
        for (int i = 1; i <= 9; i++) styleTab(tabs[i], i == m);
        applyVisual();
        setItems(new ArrayList<String>());
    }

    private void applyVisual() {
        boolean radarOn = (mode == RADAR && !showChannels) || mode == BT;
        boolean vis = mode == RADAR || mode == HUNT || mode == SPEED || mode == BT
                || ((mode == TOOLS || mode == MORE) && toolGraph);
        visual.setVisibility(vis ? View.VISIBLE : View.GONE);
        radar.setVisibility(radarOn ? View.VISIBLE : View.GONE);
        channels.setVisibility(mode == RADAR && showChannels ? View.VISIBLE : View.GONE);
        graph.setVisibility(mode == HUNT || mode == SPEED || mode == TOOLS || mode == MORE ? View.VISIBLE : View.GONE);
        ovToggle.setVisibility(mode == RADAR ? View.VISIBLE : View.GONE);
        ovToggle.setText(showChannels ? "RADAR" : "CHANNELS");
        ovPlus.setVisibility(radarOn ? View.VISIBLE : View.GONE);
        ovMinus.setVisibility(radarOn ? View.VISIBLE : View.GONE);
        ovSound.setVisibility(mode == HUNT ? View.VISIBLE : View.GONE);
        ovCal.setVisibility(mode == HUNT ? View.VISIBLE : View.GONE);
        ovMark.setVisibility(mode == MORE && walking ? View.VISIBLE : View.GONE);
        ovFilter.setVisibility(mode == BT ? View.VISIBLE : View.GONE);
        ovLive.setVisibility(mode == BT ? View.VISIBLE : View.GONE);
    }

    private String[] permList() {
        List<String> l = new ArrayList<String>();
        l.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (Build.VERSION.SDK_INT >= 31) {
            l.add(Manifest.permission.BLUETOOTH_SCAN);
            l.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        return l.toArray(new String[0]);
    }

    private boolean needPerm() {
        if (Build.VERSION.SDK_INT < 23) return false;
        for (String p : permList()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return true;
        }
        return false;
    }

    private void onTab(int m) {
        if (m == HUNT && hunting) {
            hunting = false;
            setInfo("> hunt stopped");
            return;
        }
        hunting = false;
        if (m == HUNT) {
            huntBssid = null;
            huntKind = 0;
        }
        if (needPerm()) {
            pending = m;
            requestPermissions(permList(), 1);
            return;
        }
        startTab(m);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (pending != 0) {
            int a = pending;
            pending = 0;
            startTab(a);
        }
    }

    private void startTab(int m) {
        selectTab(m);
        switch (m) {
            case RADAR:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        nearby();
                    }
                });
                break;
            case DEVICES:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        devicesScan();
                    }
                });
                break;
            case HUNT:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        hunt();
                    }
                });
                break;
            case SPEED:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        speedTest();
                    }
                });
                break;
            case AUDIT:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        audit();
                    }
                });
                break;
            case MORE:
                showMore();
                break;
            case BT:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        btScan();
                    }
                });
                break;
            case TOOLS:
                setInfo("[+] TOOLS: tap a tool below");
                setItems(new ArrayList<String>(Arrays.asList(TOOL_ITEMS)));
                break;
            default:
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        netInfo();
                    }
                });
        }
    }

    private void exec(final Task t) {
        final int g = scanToken;
        running.incrementAndGet();
        updateBar();
        new Thread(new Runnable() {
            @Override
            public void run() {
                owner.set(Integer.valueOf(g));
                try {
                    t.run();
                } catch (Exception e) {
                    setInfo("[FAIL] " + e);
                } finally {
                    running.decrementAndGet();
                    updateBar();
                }
            }
        }).start();
    }

    private void updateBar() {
        ui.post(new Runnable() {
            @Override
            public void run() {
                bar.setVisibility(running.get() > 0 ? View.VISIBLE : View.INVISIBLE);
            }
        });
    }

    private boolean stale() {
        Integer o = owner.get();
        return o != null && o.intValue() != scanToken;
    }

    private void gset(float[] d, float mn, float mx, String t, String u) {
        if (stale()) return;
        graph.setData(d, mn, mx, t, u);
    }

    private void setInfo(final String s) {
        if (stale()) return;
        typing = false;
        ui.post(new Runnable() {
            @Override
            public void run() {
                info.setText(s);
            }
        });
    }

    private void setItems(final List<String> items) {
        if (stale()) return;
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (items.equals(shownItems)) return;
                int first = listView.getFirstVisiblePosition();
                View v = listView.getChildAt(0);
                int top = v == null ? 0 : v.getTop();
                shownItems = new ArrayList<String>(items);
                adapter.clear();
                adapter.addAll(items);
                adapter.notifyDataSetChanged();
                listView.setSelectionFromTop(first, top);
            }
        });
    }

    private void showText(String s) {
        setItems(new ArrayList<String>(Arrays.asList(s)));
    }

    private void showDialog(final String title, final String msg) {
        if (stale()) return;
        ui.post(new Runnable() {
            @Override
            public void run() {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(title)
                        .setMessage(msg)
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    private void prompt(final String title, final String def, final Callback cb) {
        final EditText et = new EditText(this);
        et.setText(def);
        et.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(et)
                .setPositiveButton("GO", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        cb.got(et.getText().toString().trim());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private WifiManager wifi() {
        return (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    // ------------------------------------------------------------------
    // RADAR (nearby networks)
    // ------------------------------------------------------------------
    private List<ScanResult> scanWifi(int waitSec) throws Exception {
        WifiManager wm = wifi();
        final CountDownLatch latch = new CountDownLatch(1);
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                latch.countDown();
            }
        };
        registerReceiver(rc, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        try {
            wm.startScan();
            latch.await(waitSec, TimeUnit.SECONDS);
        } finally {
            try {
                unregisterReceiver(rc);
            } catch (Exception ignored) {
            }
        }
        List<ScanResult> raw = wm.getScanResults();
        if (raw == null || raw.isEmpty()) return null;
        List<ScanResult> res = new ArrayList<ScanResult>(raw);
        Collections.sort(res, new Comparator<ScanResult>() {
            @Override
            public int compare(ScanResult a, ScanResult b) {
                return b.level - a.level;
            }
        });
        return res;
    }

    private static int bestChannel(List<ChannelView.Net> nets) {
        int[] cands = {1, 6, 11};
        int best = 1;
        double bestScore = Double.MAX_VALUE;
        for (int c : cands) {
            double sc = 0;
            for (ChannelView.Net n : nets) {
                int d = Math.abs(n.ch - c);
                if (d <= 4) sc += (1.0 - d / 5.0) * Math.pow(10, n.rssi / 10.0);
            }
            if (sc < bestScore) {
                bestScore = sc;
                best = c;
            }
        }
        return best;
    }

    private void nearby() throws Exception {
        WifiManager wm = wifi();
        if (!wm.isWifiEnabled()) {
            setInfo("[FAIL] Wi-Fi is switched off. Turn it on and try again.");
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        boolean locOn = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        setInfo("> scanning the air ..." + (locOn ? ""
                : "\n[WARN] switch ON Location in phone settings, Android needs it for this."));
        List<ScanResult> res = scanWifi(5);
        if (res == null) {
            setInfo("[FAIL] No networks found. Check that Location is ON and allowed.");
            return;
        }
        WifiInfo cur = wm.getConnectionInfo();
        String curB = cur != null ? cur.getBSSID() : null;

        final List<String[]> nets = new ArrayList<String[]>();
        List<RadarView.Blip> blips = new ArrayList<RadarView.Blip>();
        List<ChannelView.Net> cn = new ArrayList<ChannelView.Net>();
        int open = 0, n24 = 0, n5 = 0;
        for (int i = 0; i < res.size(); i++) {
            ScanResult s = res.get(i);
            boolean me = curB != null && curB.equalsIgnoreCase(s.BSSID);
            String name = (s.SSID == null || s.SSID.length() == 0) ? "(hidden network)" : s.SSID;
            int ch = channel(s.frequency);
            boolean g24 = s.frequency < 4900;
            String sec = security(s.capabilities);
            boolean isOpen = sec.startsWith("OPEN");
            if (isOpen) open++;
            if (g24) {
                n24++;
                cn.add(new ChannelView.Net(ch, s.level, me));
            } else {
                n5++;
            }
            RadarView.Blip bl = new RadarView.Blip();
            bl.label = name;
            bl.dist = dist(s.level, s.frequency);
            String key = s.BSSID == null ? name : s.BSSID;
            bl.angle = (float) (Math.abs(key.hashCode() % 360) * Math.PI / 180.0);
            bl.color = me ? Hx.CYAN : (isOpen ? Hx.RED : (sec.contains("WEP") ? Hx.AMBER : Hx.GREEN));
            bl.strong = i < 5;
            blips.add(bl);
            String details = String.format(Locale.US, "%d dBm (%s)  ~%s  ch %d  %s  %s MHz",
                    s.level, quality(s.level), dstr(bl.dist), ch, g24 ? "2.4GHz" : "5GHz", width(s.channelWidth));
            String bssid = s.BSSID == null ? "" : s.BSSID.toUpperCase(Locale.US);
            String ven = "";
            if (bssid.length() >= 8 && !isRandom(bssid)) {
                String cv = cachedVendor(bssid);
                if (cv != null) ven = cv;
            }
            bl.info = "> " + name + (me ? "  (YOU ARE HERE)" : "") + "\n" + sec + "\n" + details + "\n" + bssid;
            nets.add(new String[]{name + (me ? "   <== YOU ARE HERE" : ""), bssid, details, sec, ven});
        }
        int best = bestChannel(cn);
        final String header = "[+] Networks: " + nets.size() + "   open: " + open
                + "   2.4GHz: " + n24 + "   5GHz: " + n5
                + "\n[+] best 2.4GHz channel for your router: " + best
                + "\n[+] pinch or +/- to zoom, tap a dot for details, double-tap = fit all";
        netRows = nets;
        if (!stale()) {
            radar.setBlips(blips);
            channels.setData(cn, best);
        }
        setInfo(header);
        showNets(nets);

        final int token = scanToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                int done = 0;
                for (String[] n : nets) {
                    if (token != scanToken || done >= 10) break;
                    if (n[1].length() < 8 || isRandom(n[1]) || n[4].length() > 0) continue;
                    n[4] = fetchVendor(n[1]);
                    done++;
                    showNets(nets);
                    try {
                        Thread.sleep(1100);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        }).start();
    }

    private void showNetMenu(int pos) {
        final List<String[]> rows = netRows;
        if (pos < 0 || pos >= rows.size()) return;
        final String[] n = rows.get(pos);
        if (n[1].length() < 8) return;
        CharSequence[] opts = {"Find where this signal comes from", "Show details"};
        new AlertDialog.Builder(this)
                .setTitle(n[0].replace("   <== YOU ARE HERE", ""))
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            huntBssid = n[1];
                            huntKind = 0;
                            huntName = n[0].replace("   <== YOU ARE HERE", "");
                            hunting = false;
                            selectTab(HUNT);
                            exec(new Task() {
                                @Override
                                public void run() throws Exception {
                                    hunt();
                                }
                            });
                        } else {
                            showDialog("Network details", n[0] + "\n" + n[1]
                                    + (n[4].length() > 0 ? "\nMaker: " + n[4] : "")
                                    + "\n" + n[2] + "\nSecurity: " + n[3]);
                        }
                    }
                })
                .show();
    }

    private void showNets(List<String[]> nets) {
        if (mode != RADAR) return;
        List<String> out = new ArrayList<String>();
        for (String[] n : nets) {
            out.add(n[0] + "\n" + n[1] + (n[4].length() == 0 ? "" : "  " + n[4])
                    + "\n" + n[2] + "\n" + n[3]);
        }
        setItems(out);
    }

    // ------------------------------------------------------------------
    // DEVICES
    // ------------------------------------------------------------------
    private String[] newDevice(String ip, String mac, String tag, boolean baseline) {
        String[] d = new String[10];
        boolean me = mac.startsWith("(");
        d[IP] = ip;
        d[MAC] = mac;
        d[HOST] = me ? "-" : "...";
        String cv = me ? "-" : cachedVendor(mac);
        d[VEN] = cv == null ? "..." : cv;
        d[TYPE] = me ? "This phone" : "...";
        d[PING] = me ? "-" : "...";
        d[OPEN] = me ? "-" : "...";
        d[TAG] = tag;
        d[FLAG] = (!me && baseline && !prefs.contains("f_" + mac)) ? "NEW" : "";
        d[NAME] = me ? "" : prefs.getString("n_" + mac, "");
        return d;
    }

    private static int lastOctet(String ip) {
        return Integer.parseInt(ip.substring(ip.lastIndexOf('.') + 1));
    }

    private void udpSweep(String base, int skipLast, Set<Integer> have) {
        try {
            DatagramSocket ds = new DatagramSocket();
            byte[] data = new byte[]{0};
            for (int i = 1; i <= 254; i++) {
                if (i == skipLast || have.contains(i)) continue;
                try {
                    ds.send(new DatagramPacket(data, 1, InetAddress.getByName(base + i), 9));
                } catch (Exception ignored) {
                }
            }
            ds.close();
        } catch (Exception ignored) {
        }
    }

    private boolean mergeArp(TreeMap<Integer, String[]> byIp, String base, String gateway,
                             boolean baseline) {
        boolean ok = true;
        try {
            BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"));
            r.readLine();
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.trim().split("\\s+");
                if (p.length < 4) continue;
                String ip = p[0], flags = p[2], mac = p[3].toUpperCase(Locale.US);
                if (!ip.startsWith(base) || "0x0".equals(flags)
                        || mac.equals("00:00:00:00:00:00")) continue;
                int last = lastOctet(ip);
                if (!byIp.containsKey(last)) {
                    byIp.put(last, newDevice(ip, mac, ip.equals(gateway) ? "Router" : "", baseline));
                }
            }
            r.close();
        } catch (Exception e) {
            ok = false;
        }
        return ok;
    }

    private void publish(TreeMap<Integer, String[]> byIp) {
        devices = new ArrayList<String[]>(byIp.values());
        showDevices();
    }

    private void devicesScan() throws Exception {
        devices = new ArrayList<String[]>();
        scanDone = false;
        WifiManager wm = wifi();
        WifiInfo wi = wm.getConnectionInfo();
        DhcpInfo dh = wm.getDhcpInfo();
        if (wi == null || wi.getIpAddress() == 0) {
            setInfo("[FAIL] Not connected to Wi-Fi.\nConnect to a network first, then press DEVICES.");
            return;
        }
        final String myIp = intToIp(wi.getIpAddress());
        final String gateway = dh != null ? intToIp(dh.gateway) : "";
        final String base = myIp.substring(0, myIp.lastIndexOf('.') + 1);
        final int myLast = lastOctet(myIp);
        int rssi = wi.getRssi();
        int freq = wi.getFrequency() > 0 ? wi.getFrequency() : 2437;
        String ssid = wi.getSSID() == null ? "?" : wi.getSSID().replace("\"", "");
        StringBuilder h = new StringBuilder();
        h.append(String.format(Locale.US, "[+] %s  router %s\n", ssid, wi.getBSSID()));
        h.append(String.format(Locale.US, "[+] signal %d dBm (%s)  ch %d  %d Mbps  ~%s\n",
                rssi, quality(rssi), channel(freq), wi.getLinkSpeed(), dstr(dist(rssi, freq))));
        h.append("[+] me ").append(myIp);
        if (dh != null) h.append("   router ").append(gateway);
        h.append("\n");
        final String head = h.toString();
        final boolean baseline = prefs.getBoolean("baseline", false);

        final TreeMap<Integer, String[]> byIp = new TreeMap<Integer, String[]>();
        byIp.put(myLast, newDevice(myIp, "(this phone)", "This phone", baseline));
        publish(byIp);

        setInfo(head + "> sweeping " + base + "0/24 ...");
        udpSweep(base, myLast, new HashSet<Integer>());
        Thread.sleep(600);
        boolean arpOk = mergeArp(byIp, base, gateway, baseline);
        publish(byIp);
        setInfo(head + "> found " + byIp.size() + " so far, second sweep ...");
        udpSweep(base, myLast, byIp.keySet());
        Thread.sleep(700);
        mergeArp(byIp, base, gateway, baseline);
        publish(byIp);

        if (byIp.size() <= 1) {
            setInfo(head + "[WARN] No other devices visible."
                    + (arpOk ? "" : "\nThis Android version blocks the device table (Android 10+)."));
            return;
        }

        setInfo(head + "> checking " + byIp.size() + " devices ...");
        final long[] lastShow = {0L};
        ExecutorService pool = Executors.newFixedThreadPool(48);
        for (final String[] d : devices) {
            if (d[TAG].equals("This phone")) continue;
            pool.submit(new Runnable() {
                @Override
                public void run() {
                    inspect(d);
                    long now = System.currentTimeMillis();
                    synchronized (lastShow) {
                        if (now - lastShow[0] > 200L) {
                            lastShow[0] = now;
                            showDevices();
                        }
                    }
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(25, TimeUnit.SECONDS);
        pool.shutdownNow();
        showDevices();

        int newCount = 0;
        for (String[] d : devices) if (d[FLAG].equals("NEW")) newCount++;
        String summary = "[+] devices: " + devices.size() + "   NEW: " + newCount
                + (baseline ? "" : "\n[+] first scan: all devices saved as known. Next scans flag strangers.");
        setInfo(head + summary + "\n[+] tap a device for options");

        // remember devices
        SharedPreferences.Editor ed = prefs.edit();
        long now = System.currentTimeMillis();
        for (String[] d : devices) {
            if (d[MAC].startsWith("(")) continue;
            if (!prefs.contains("f_" + d[MAC])) ed.putLong("f_" + d[MAC], now);
            ed.putLong("l_" + d[MAC], now);
            ed.putString("t_" + d[MAC], d[TYPE]);
        }
        ed.putBoolean("baseline", true);
        ed.apply();
        scanDone = true;
        showDevices();

        // maker names fill in afterwards
        final int token = scanToken;
        final List<String[]> snap = devices;
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (String[] d : snap) {
                    if (token != scanToken) break;
                    if (d[MAC].startsWith("(") || !d[VEN].equals("...")) continue;
                    d[VEN] = fetchVendor(d[MAC]);
                    d[TYPE] = guessType(d);
                    showDevices();
                    try {
                        Thread.sleep(1100);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        }).start();
    }

    private void inspect(String[] d) {
        String ip = d[IP];
        try {
            InetAddress a = InetAddress.getByName(ip);
            long t = System.nanoTime();
            boolean ok = a.isReachable(400);
            long ms = (System.nanoTime() - t) / 1000000L;
            d[PING] = ok ? ms + " ms" : "-";
            StringBuilder ports = new StringBuilder();
            for (int p : PORTS) {
                try {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(ip, p), 180);
                    s.close();
                    if (ports.length() > 0) ports.append(",");
                    ports.append(p);
                } catch (Exception ignored) {
                }
            }
            d[OPEN] = ports.toString();
            d[TYPE] = guessType(d);
            String hn = a.getCanonicalHostName();
            d[HOST] = (hn != null && !hn.equals(ip)) ? hn : "-";
            if (d[HOST].equals("-")) {
                String nb = netbiosName(ip);
                if (nb != null) d[HOST] = nb + " (NetBIOS)";
            }
            d[TYPE] = guessType(d);
        } catch (Exception e) {
            if (d[HOST].equals("...")) d[HOST] = "-";
            if (d[PING].equals("...")) d[PING] = "-";
            if (d[OPEN].equals("...")) d[OPEN] = "";
            d[TYPE] = guessType(d);
        }
    }

    private void showDevices() {
        if (mode != DEVICES) return;
        List<String[]> snap = devices;
        List<String> out = new ArrayList<String>();
        SimpleDateFormat f = new SimpleDateFormat("d MMM HH:mm", Locale.US);
        for (String[] d : snap) {
            StringBuilder s = new StringBuilder();
            s.append(d[IP]);
            if (d[TAG].length() > 0) s.append("  [").append(d[TAG]).append("]");
            if (d[FLAG].equals("NEW")) s.append("  [NEW!]");
            if (d[NAME].length() > 0) s.append("\n* ").append(d[NAME]);
            s.append("\n").append(d[MAC]);
            if (!d[HOST].equals("-") && !d[HOST].equals("...")) s.append("\nName : ").append(d[HOST]);
            if (!d[VEN].equals("-")) s.append("\nMaker: ").append(d[VEN]);
            s.append("\nType : ").append(d[TYPE]);
            if (!d[PING].equals("-")) s.append("\nPing : ").append(d[PING]);
            if (d[OPEN].length() > 0 && !d[OPEN].equals("-") && !d[OPEN].equals("...")) {
                s.append("   Ports: ").append(d[OPEN]);
            }
            long fs = prefs.getLong("f_" + d[MAC], 0L);
            if (fs > 0 && d[FLAG].length() == 0) s.append("\nFirst seen: ").append(f.format(new Date(fs)));
            out.add(s.toString());
        }
        if (scanDone) {
            Set<String> present = new HashSet<String>();
            for (String[] d : snap) present.add(d[MAC]);
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (!k.startsWith("f_")) continue;
                String mac = k.substring(2);
                if (present.contains(mac)) continue;
                String nm = prefs.getString("n_" + mac, "");
                long ls = prefs.getLong("l_" + mac, prefs.getLong(k, 0L));
                out.add("[OFFLINE] " + (nm.length() > 0 ? nm : mac) + "\n" + mac
                        + "\nType : " + prefs.getString("t_" + mac, "?")
                        + "\nLast seen: " + f.format(new Date(ls)));
            }
        }
        setItems(out);
    }

    private String netbiosName(String ip) {
        try {
            byte[] q = new byte[50];
            q[0] = 0x12;
            q[1] = 0x34;
            q[5] = 1;
            q[12] = 0x20;
            q[13] = 'C';
            q[14] = 'K';
            for (int i = 15; i < 45; i++) q[i] = 'A';
            q[45] = 0;
            q[47] = 0x21;
            q[49] = 1;
            DatagramSocket ds = new DatagramSocket();
            ds.setSoTimeout(350);
            ds.send(new DatagramPacket(q, q.length, InetAddress.getByName(ip), 137));
            byte[] buf = new byte[600];
            DatagramPacket rp = new DatagramPacket(buf, buf.length);
            ds.receive(rp);
            ds.close();
            if (rp.getLength() > 57 && buf[56] > 0) {
                String nm = new String(buf, 57, 15, "US-ASCII").trim();
                return nm.length() > 0 ? nm : null;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private String guessType(String[] d) {
        String tag = d[TAG];
        if (tag.equals("Router")) return "Router / gateway";
        if (tag.equals("This phone")) return "This phone";
        String h = d[HOST].toLowerCase(Locale.US);
        String v = d[VEN].toLowerCase(Locale.US);
        String p = "," + d[OPEN] + ",";
        if (p.contains(",62078,")) return "Apple iPhone / iPad";
        if (p.contains(",554,")) return "IP camera / DVR";
        if (p.contains(",9100,") || p.contains(",631,")) return "Printer";
        if (p.contains(",8008,") || p.contains(",8009,")) return "Chromecast / Google TV";
        if (p.contains(",7000,")) return "Apple TV / AirPlay";
        if (p.contains(",5555,")) return "Android (debug port open)";
        if (h.contains("iphone") || h.contains("ipad")) return "Apple iPhone / iPad";
        if (v.contains("apple")) return "Apple device";
        if (v.contains("raspberry")) return "Raspberry Pi";
        if (v.contains("espressif")) return "Smart-home / IoT device";
        if (v.contains("samsung") || v.contains("huawei") || v.contains("xiaomi")
                || v.contains("oppo") || v.contains("oneplus") || v.contains("motorola")
                || h.contains("android") || h.contains("galaxy")) {
            return "Android phone / tablet / TV";
        }
        if (v.contains("amazon")) return "Amazon Echo / Fire device";
        if (v.contains("sony") || v.contains("lg elec")) return "TV / game console?";
        if (v.contains("tp-link") || v.contains("netgear") || v.contains("d-link")
                || v.contains("zyxel") || v.contains("asustek")) {
            return "Network device / extender";
        }
        if (p.contains(",445,") || p.contains(",139,")) return "Windows PC / NAS";
        if (p.contains(",22,")) return "Linux / server / NAS";
        if (isRandom(d[MAC])) return "Phone / tablet (private MAC)";
        if (p.contains(",80,") || p.contains(",443,") || p.contains(",8080,")) {
            return "Device with web page (IoT / TV)";
        }
        return "Unknown";
    }

    private void showDeviceMenu(int pos) {
        final List<String[]> snap = devices;
        if (pos < 0 || pos >= snap.size()) return;
        final String[] d = snap.get(pos);
        CharSequence[] opts = {"Deep port scan", "Name this device", "Ping this device", "Full details"};
        new AlertDialog.Builder(this)
                .setTitle(d[IP])
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            exec(new Task() {
                                @Override
                                public void run() throws Exception {
                                    setInfo("> deep scanning " + d[IP] + " ...");
                                    String txt = portScanText(d[IP]);
                                    setInfo("[+] deep scan of " + d[IP] + " finished");
                                    showDialog("Deep scan " + d[IP], txt);
                                }
                            });
                        } else if (which == 1) {
                            prompt("Name for " + d[IP], d[NAME], new Callback() {
                                @Override
                                public void got(String s) {
                                    d[NAME] = s;
                                    prefs.edit().putString("n_" + d[MAC], s).apply();
                                    showDevices();
                                }
                            });
                        } else if (which == 2) {
                            exec(new Task() {
                                @Override
                                public void run() throws Exception {
                                    setInfo("> pinging " + d[IP] + " ...");
                                    String txt = pingText(d[IP]);
                                    setInfo("[+] ping finished");
                                    showDialog("Ping " + d[IP], txt);
                                }
                            });
                        } else {
                            StringBuilder s = new StringBuilder();
                            s.append("IP: ").append(d[IP]).append("\nMAC: ").append(d[MAC])
                                    .append("\nHostname: ").append(d[HOST])
                                    .append("\nMaker: ").append(d[VEN])
                                    .append("\nType: ").append(d[TYPE])
                                    .append("\nPing: ").append(d[PING])
                                    .append("\nOpen ports: ").append(d[OPEN]);
                            if (d[NAME].length() > 0) s.append("\nYour label: ").append(d[NAME]);
                            showDialog("Details " + d[IP], s.toString());
                        }
                    }
                })
                .show();
    }

    // ------------------------------------------------------------------
    // HUNT (live signal meter with geiger beeps)
    // ------------------------------------------------------------------
    private void beep(final int hz, int ms) {
        if (!appActive) return;
        try {
            int rate = 22050;
            int n = rate * ms / 1000;
            short[] buf = new short[n];
            for (int i = 0; i < n; i++) {
                double env = Math.min(1.0, Math.min(i, n - i) / (rate * 0.006));
                buf[i] = (short) (Math.sin(2 * Math.PI * hz * i / rate) * 14000 * env);
            }
            final AudioTrack at = new AudioTrack(AudioManager.STREAM_MUSIC, rate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, n * 2,
                    AudioTrack.MODE_STATIC);
            at.write(buf, 0, n);
            at.play();
            ui.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        at.release();
                    } catch (Exception ignored) {
                    }
                }
            }, ms + 120);
        } catch (Exception ignored) {
        }
    }

    private static double median(List<Double> l) {
        List<Double> c = new ArrayList<Double>(l);
        Collections.sort(c);
        return c.get(c.size() / 2).doubleValue();
    }

    private static String zone(double r) {
        if (r >= -45) return "RIGHT NEXT TO IT";
        if (r >= -55) return "same room, close";
        if (r >= -65) return "same room, far side";
        if (r >= -75) return "NEXT ROOM or behind a wall";
        if (r >= -85) return "FAR AWAY, several walls";
        return "barely reachable";
    }

    private void hunt() throws Exception {
        final WifiManager wm = wifi();
        hunting = true;
        final double[] latest = {Double.NaN};
        final boolean[] fresh = {false};
        final int[] latestFreq = {0};
        final boolean targeted = huntBssid != null;
        final boolean bt = huntKind == 1;
        final String tName = huntName;
        WifiInfo cur0 = wm.getConnectionInfo();
        final String targetB = targeted ? huntBssid : (cur0 == null ? null : cur0.getBSSID());
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                try {
                    String b = targetB;
                    List<ScanResult> r = wm.getScanResults();
                    if (r != null && b != null) {
                        for (ScanResult s : r) {
                            if (b.equalsIgnoreCase(s.BSSID)) {
                                synchronized (latest) {
                                    latest[0] = s.level;
                                    latestFreq[0] = s.frequency;
                                    fresh[0] = true;
                                }
                                break;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
                if (hunting) {
                    try {
                        wm.startScan();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        BroadcastReceiver brc = null;
        android.bluetooth.le.ScanCallback bleCb = null;
        android.bluetooth.le.BluetoothLeScanner bleScanner = null;
        final BluetoothAdapter btAd = bt ? BluetoothAdapter.getDefaultAdapter() : null;
        if (!bt) {
            registerReceiver(rc, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        } else if (btAd != null) {
            brc = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    String a = i.getAction();
                    if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                        short rs = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, (short) -100);
                        if (d != null && targetB != null && targetB.equalsIgnoreCase(d.getAddress())) {
                            synchronized (latest) {
                                latest[0] = rs;
                                fresh[0] = true;
                            }
                        }
                    } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a) && hunting) {
                        try {
                            btAd.startDiscovery();
                        } catch (Exception ignored) {
                        }
                    }
                }
            };
            IntentFilter bf = new IntentFilter();
            bf.addAction(BluetoothDevice.ACTION_FOUND);
            bf.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
            registerReceiver(brc, bf);
            bleCb = new android.bluetooth.le.ScanCallback() {
                @Override
                public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                    BluetoothDevice d = r.getDevice();
                    if (d != null && targetB != null && targetB.equalsIgnoreCase(d.getAddress())) {
                        synchronized (latest) {
                            latest[0] = r.getRssi();
                            fresh[0] = true;
                        }
                    }
                }
            };
            try {
                btAd.cancelDiscovery();
                btAd.startDiscovery();
            } catch (Exception ignored) {
            }
            try {
                bleScanner = btAd.getBluetoothLeScanner();
                if (bleScanner != null) {
                    android.bluetooth.le.ScanSettings fast = new android.bluetooth.le.ScanSettings.Builder()
                            .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build();
                    bleScanner.startScan(null, fast, bleCb);
                }
            } catch (Exception e) {
                bleScanner = null;
            }
        }
        try {
            if (!bt) wm.startScan();
            setItems(new ArrayList<String>(Arrays.asList(
                    "[+] HOW TO HUNT\nWalk slowly. Beeps get FASTER and HIGHER when you are closer to the signal source. Turn the media volume up.\n\nFor exact distances: stand 1 metre from the router and tap SET 1 m on the graph.")));
            final List<Float> hist = new ArrayList<Float>();
            final List<Double> win = new ArrayList<Double>();
            double smooth = Double.NaN;
            double prevText = Double.NaN;
            double maxSeen = -200;
            long lastBeep = 0L;
            long lastText = 0L;
            long lastSample = 0L;
            while (hunting && !stale()) {
                WifiInfo wi = wm.getConnectionInfo();
                if (!targeted && (wi == null || wi.getNetworkId() == -1)) {
                    setInfo("[FAIL] Not connected to Wi-Fi. Connect first, or pick a network on RADAR.");
                    break;
                }
                int freq = (wi != null && wi.getFrequency() > 0) ? wi.getFrequency() : 2437;
                if (targeted && latestFreq[0] > 0) freq = latestFreq[0];
                lastFreq = freq;
                long now = System.currentTimeMillis();
                double sample = Double.NaN;
                synchronized (latest) {
                    if (fresh[0]) {
                        sample = latest[0];
                        fresh[0] = false;
                    }
                }
                if (!targeted && Double.isNaN(sample) && now - lastSample > 2500L && wi != null) {
                    sample = wi.getRssi();
                }
                if (!Double.isNaN(sample)) {
                    lastSample = now;
                    win.add(Double.valueOf(sample));
                    if (win.size() > (bt ? 7 : 3)) win.remove(0);
                    double med = median(win);
                    smooth = Double.isNaN(smooth) ? med : smooth * 0.5 + med * 0.5;
                    lastSmooth = smooth;
                    maxSeen = Math.max(maxSeen, smooth);
                }
                if (Double.isNaN(smooth)) {
                    if (targeted && now - lastText >= 1000L) {
                        lastText = now;
                        setInfo("> looking for " + tName + " ...\nIf this stays empty, move closer or check Location is ON.");
                    }
                    Thread.sleep(100);
                    continue;
                }
                double closeness = Math.max(0.0, Math.min(1.0, (smooth + 95.0) / 60.0));
                long interval = 110L + (long) (1500.0 * Math.pow(1.0 - closeness, 1.5));
                int hz = 350 + (int) (1500.0 * closeness);
                if (soundOn && now - lastBeep >= interval) {
                    lastBeep = now;
                    beep(hz, 70);
                }
                if (now - lastText >= 400L) {
                    lastText = now;
                    int n = (int) Math.round(closeness * 30);
                    StringBuilder bars = new StringBuilder("[");
                    for (int i = 0; i < 30; i++) bars.append(i < n ? '#' : '-');
                    bars.append("]");
                    String trend = "...";
                    if (!Double.isNaN(prevText)) {
                        if (smooth - prevText > 1.5) trend = "WARMER  (getting closer)";
                        else if (prevText - smooth > 1.5) trend = "COLDER  (moving away)";
                        else trend = "steady";
                    }
                    prevText = smooth;
                    String ssid = targeted ? tName
                            : (wi.getSSID() == null ? "?" : wi.getSSID().replace("\"", ""));
                    if (targeted && now - lastSample > 10000L) ssid = ssid + "  (SIGNAL LOST?)";
                    setInfo(String.format(Locale.US,
                            "> SIGNAL HUNTER\nTarget: %s\nSignal: %.0f dBm   about %s\nZone  : %s\n%s\nTrend : %s   (best so far %.0f)",
                            ssid, smooth, dstr(bt ? btDist(smooth) : dist((int) Math.round(smooth), freq)),
                            bt ? btZone(smooth) : zone(smooth), bars, trend, maxSeen));
                    hist.add(Float.valueOf((float) smooth));
                    if (hist.size() > 70) hist.remove(0);
                    float[] arr = new float[hist.size()];
                    for (int i = 0; i < arr.length; i++) arr[i] = hist.get(i).floatValue();
                    gset(arr, -100f, -20f, "SIGNAL STRENGTH", "dBm");
                }
                Thread.sleep(80);
            }
        } finally {
            try {
                if (!bt) unregisterReceiver(rc);
                if (brc != null) unregisterReceiver(brc);
            } catch (Exception ignored) {
            }
            try {
                if (bleScanner != null && bleCb != null) bleScanner.stopScan(bleCb);
                if (btAd != null) btAd.cancelDiscovery();
            } catch (Exception ignored) {
            }
            if (!stale()) hunting = false;
        }
    }

    // ------------------------------------------------------------------
    // BLUETOOTH
    // ------------------------------------------------------------------
    private double btDist(double rssi) {
        double ref = prefs.getFloat("btref", -59f);
        return Math.max(0.3, Math.pow(10, (ref - rssi) / 25.0));
    }

    private static String btZone(double r) {
        if (r >= -50) return "RIGHT NEXT TO IT";
        if (r >= -62) return "very close";
        if (r >= -72) return "same room";
        if (r >= -82) return "NEXT ROOM or far side";
        return "far away / barely reachable";
    }

    private static String btType(BluetoothDevice d) {
        try {
            BluetoothClass bc = d.getBluetoothClass();
            if (bc == null) return "BLE device";
            switch (bc.getMajorDeviceClass()) {
                case BluetoothClass.Device.Major.AUDIO_VIDEO:
                    return "Audio (headphones / speaker / car)";
                case BluetoothClass.Device.Major.PHONE:
                    return "Phone";
                case BluetoothClass.Device.Major.COMPUTER:
                    return "Computer";
                case BluetoothClass.Device.Major.PERIPHERAL:
                    return "Keyboard / mouse / gamepad";
                case BluetoothClass.Device.Major.WEARABLE:
                    return "Wearable / watch";
                case BluetoothClass.Device.Major.HEALTH:
                    return "Health device";
                case BluetoothClass.Device.Major.IMAGING:
                    return "Printer / camera";
                case BluetoothClass.Device.Major.TOY:
                    return "Toy";
                case BluetoothClass.Device.Major.NETWORKING:
                    return "Network device";
                default:
                    return "Other Bluetooth device";
            }
        } catch (Exception e) {
            return "Bluetooth device";
        }
    }

    private static String company(int id) {
        switch (id) {
            case 0x004C:
                return "Apple";
            case 0x0006:
                return "Microsoft";
            case 0x0075:
                return "Samsung";
            case 0x00E0:
                return "Google";
            case 0x0087:
                return "Garmin";
            case 0x009E:
                return "Bose";
            case 0x012D:
                return "Sony";
            case 0x0059:
                return "Nordic";
            case 0x0002:
                return "Intel";
            case 0x000A:
                return "Qualcomm";
            case 0x000F:
                return "Broadcom";
            default:
                return String.format(Locale.US, "company 0x%04X", id);
        }
    }

    private static String uuidName(String u) {
        if (u.length() < 8 || !u.endsWith("-0000-1000-8000-00805f9b34fb")) return null;
        String s = u.substring(4, 8);
        if (s.equals("180f")) return "battery service";
        if (s.equals("180d")) return "heart rate";
        if (s.equals("1812")) return "keyboard/mouse (HID)";
        if (s.equals("fe2c")) return "Google Fast Pair";
        if (s.equals("fd6f")) return "exposure notification";
        if (s.equals("feaa")) return "Eddystone beacon";
        if (s.equals("180a")) return "device info";
        return null;
    }

    private String[] btRow(String name, String addr, String rssi, String kind, String type, String pair) {
        String[] r = new String[10];
        r[0] = name == null ? "" : name;
        r[1] = addr;
        r[2] = rssi;
        r[3] = kind;
        r[4] = type;
        r[5] = pair;
        r[6] = "";
        r[7] = "";
        r[8] = (btBaseline && !isRandom(addr) && !prefs.contains("bf_" + addr)) ? "NEW" : "";
        r[9] = prefs.getString("bn_" + addr, "");
        return r;
    }

    private void addBt(TreeMap<String, String[]> found, BluetoothDevice d, String bleName, int rssi,
                       String kind, String adv, String hint) {
        String addr = d.getAddress();
        if (addr == null) return;
        String name = bleName;
        boolean bonded = false;
        try {
            if (name == null || name.length() == 0) name = d.getName();
            bonded = d.getBondState() == BluetoothDevice.BOND_BONDED;
        } catch (Exception ignored) {
        }
        synchronized (found) {
            String[] row = found.get(addr);
            if (row == null) {
                row = btRow(name, addr, String.valueOf(rssi), kind, btType(d), bonded ? "paired" : "");
                found.put(addr, row);
            } else {
                if (row[0].length() == 0 && name != null) row[0] = name;
                if (!row[3].contains(kind)) row[3] = row[3] + "+" + kind;
                int oldR = btRssi(row);
                row[2] = String.valueOf(oldR <= -200 ? rssi : (int) Math.round(oldR * 0.7 + rssi * 0.3));
                if (bonded) row[5] = "paired";
                if (row[4].equals("BLE device")) row[4] = btType(d);
            }
            if (adv != null && adv.length() > 0 && !row[7].contains(adv)) {
                row[7] = row[7].length() == 0 ? adv : row[7] + ", " + adv;
            }
            if (hint != null) row[4] = hint;
        }
    }

    private static int btRssi(String[] r) {
        try {
            return Integer.parseInt(r[2]);
        } catch (Exception e) {
            return -200;
        }
    }

    private void showBt(TreeMap<String, String[]> found, boolean force) {
        if (mode != BT || watching) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastBtShow < 300L) return;
        lastBtShow = now;
        List<String[]> rows;
        synchronized (found) {
            rows = new ArrayList<String[]>(found.values());
        }
        Collections.sort(rows, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return btRssi(b) - btRssi(a);
            }
        });
        if (btFilter != 0) {
            List<String[]> fl = new ArrayList<String[]>();
            for (String[] r : rows) {
                boolean keep = btFilter == 1 ? (r[0].length() > 0 || r[9].length() > 0)
                        : (btFilter == 2 ? r[5].length() > 0 : r[4].contains("tracker"));
                if (keep) fl.add(r);
            }
            rows = fl;
        }
        boolean fit = btRows.isEmpty();
        btRows = rows;
        SimpleDateFormat df = new SimpleDateFormat("d MMM HH:mm", Locale.US);
        List<String> out = new ArrayList<String>();
        List<RadarView.Blip> blips = new ArrayList<RadarView.Blip>();
        int shown = 0;
        int newCount = 0;
        int trackers = 0;
        for (String[] r : rows) {
            int rs = btRssi(r);
            String nm = r[0].length() == 0
                    ? (r[7].length() > 0 ? "(unnamed " + r[7].split(",")[0] + ")" : "(no name)") : r[0];
            boolean trk = r[4].contains("tracker");
            if (trk) trackers++;
            if (r[8].equals("NEW")) newCount++;
            StringBuilder sb = new StringBuilder();
            if (trk) sb.append("[WARN] ");
            sb.append(r[9].length() > 0 ? "* " + r[9] : nm);
            if (r[5].length() > 0) sb.append("   [paired]");
            if (r[8].equals("NEW")) sb.append("   [NEW!]");
            if (r[9].length() > 0 && r[0].length() > 0) sb.append("\nname : ").append(r[0]);
            sb.append("\n").append(r[1]);
            if (r[6].length() > 0) sb.append("  ").append(r[6]);
            if (rs > -200) {
                sb.append(String.format(Locale.US, "\n%d dBm (%s)  ~%s   %s", rs, quality(rs + 10),
                        dstr(btDist(rs)), r[3]));
            } else {
                sb.append("\nnot in range right now");
            }
            sb.append("\nType : ").append(r[4]);
            if (r[7].length() > 0) sb.append("\nAdv  : ").append(r[7]);
            long fs = prefs.getLong("bf_" + r[1], 0L);
            if (fs > 0 && r[8].length() == 0) sb.append("\nFirst seen: ").append(df.format(new Date(fs)));
            out.add(sb.toString());
            if (rs > -200) {
                RadarView.Blip bl = new RadarView.Blip();
                bl.label = r[9].length() > 0 ? r[9]
                        : (r[0].length() == 0 ? r[1].substring(Math.max(0, r[1].length() - 5)) : r[0]);
                bl.dist = btDist(rs);
                bl.angle = (float) (Math.abs(r[1].hashCode() % 360) * Math.PI / 180.0);
                bl.color = trk ? Hx.RED : (r[5].length() > 0 ? Hx.CYAN : (isRandom(r[1]) ? Hx.AMBER : Hx.GREEN));
                bl.strong = shown < 5;
                bl.info = "> " + nm + "\n" + r[1] + "\n"
                        + String.format(Locale.US, "%d dBm  ~%s", rs, dstr(btDist(rs))) + "\n" + r[4];
                blips.add(bl);
                shown++;
            }
        }
        if (btDone) {
            Set<String> present = new HashSet<String>();
            for (String[] r : rows) present.add(r[1]);
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (!k.startsWith("bn_")) continue;
                String mac = k.substring(3);
                if (present.contains(mac)) continue;
                out.add("[OFFLINE] * " + prefs.getString(k, "") + "\n" + mac
                        + "\nType : " + prefs.getString("bt_" + mac, "?")
                        + "\nLast seen: " + df.format(new Date(prefs.getLong("bl_" + mac, 0L))));
            }
        }
        if (fit) radar.setBlips(blips);
        else radar.updateBlips(blips);
        setItems(out);
        setInfo("[+] Bluetooth devices: " + rows.size() + "  (in range: " + shown + ")   NEW: " + newCount
                + (trackers > 0 ? "\n[WARN] " + trackers + " possible tracker(s) nearby, marked red on the radar" : "")
                + "\n[+] tap a device: find it, watch it, or name it\n"
                + "[+] green = normal, cyan = paired, amber = private address");
    }

    private void btScan() throws Exception {
        final BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) {
            setInfo("[FAIL] This phone has no Bluetooth.");
            return;
        }
        if (!ad.isEnabled()) {
            setInfo("[FAIL] Bluetooth is off. Turn it on in the phone settings, then press BT again.");
            return;
        }
        int waited = 0;
        while (btScanning && waited < 25) {
            Thread.sleep(100);
            waited++;
        }
        btScanning = true;
        final int myTok = scanToken;
        btBaseline = prefs.getBoolean("btbase", false);
        btDone = false;
        btRows = new ArrayList<String[]>();
        radar.setBlips(new ArrayList<RadarView.Blip>());
        setInfo("> scanning Bluetooth (about 12 seconds) ...");
        final TreeMap<String, String[]> found = new TreeMap<String, String[]>();
        btFound = found;
        final CountDownLatch done = new CountDownLatch(1);
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    short rs = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, (short) -100);
                    if (d != null) {
                        addBt(found, d, null, rs, "Classic", "", null);
                        showBt(found, false);
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) {
                    done.countDown();
                    if (btLive && myTok == scanToken && appActive) {
                        try {
                            ad.startDiscovery();
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        registerReceiver(rc, f);
        android.bluetooth.le.BluetoothLeScanner le = null;
        android.bluetooth.le.ScanCallback cb = new android.bluetooth.le.ScanCallback() {
            @Override
            public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                BluetoothDevice d = r.getDevice();
                if (d == null) return;
                android.bluetooth.le.ScanRecord rec = r.getScanRecord();
                String nm = rec != null ? rec.getDeviceName() : null;
                StringBuilder adv = new StringBuilder();
                String hint = null;
                if (rec != null) {
                    SparseArray<byte[]> md = rec.getManufacturerSpecificData();
                    if (md != null) {
                        for (int k = 0; k < md.size(); k++) {
                            int id = md.keyAt(k);
                            byte[] data = md.valueAt(k);
                            if (adv.length() > 0) adv.append(", ");
                            adv.append(company(id));
                            if (id == 0x004C && data != null && data.length > 0) {
                                int t = data[0] & 0xFF;
                                if (t == 0x12) hint = "Find My tracker? (AirTag or similar)";
                                else if (t == 0x07) hint = "AirPods / Beats earbuds";
                                else if (t == 0x10 || t == 0x0C) hint = "Apple device nearby";
                            }
                        }
                    }
                    List<ParcelUuid> uu = rec.getServiceUuids();
                    if (uu != null) {
                        for (ParcelUuid pu : uu) {
                            String un = uuidName(pu.toString());
                            if (un != null) {
                                if (adv.length() > 0) adv.append(", ");
                                adv.append(un);
                                if (un.equals("Google Fast Pair") && hint == null) {
                                    hint = "Bluetooth accessory (Fast Pair)";
                                }
                            }
                        }
                    }
                }
                addBt(found, d, nm, r.getRssi(), "BLE", adv.toString(), hint);
                showBt(found, false);
            }
        };
        try {
            ad.cancelDiscovery();
            ad.startDiscovery();
        } catch (Exception ignored) {
        }
        try {
            le = ad.getBluetoothLeScanner();
            if (le != null) {
                android.bluetooth.le.ScanSettings fast = new android.bluetooth.le.ScanSettings.Builder()
                        .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build();
                le.startScan(null, fast, cb);
            }
        } catch (Exception e) {
            le = null;
        }
        try {
            if (btLive) {
                while (scanToken == myTok && appActive) Thread.sleep(300);
            } else {
                done.await(14, TimeUnit.SECONDS);
            }
        } finally {
            try {
                ad.cancelDiscovery();
            } catch (Exception ignored) {
            }
            try {
                if (le != null) le.stopScan(cb);
            } catch (Exception ignored) {
            }
            try {
                unregisterReceiver(rc);
            } catch (Exception ignored) {
            }
            btScanning = false;
        }

        try {
            java.util.Set<BluetoothDevice> bonded = ad.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    synchronized (found) {
                        if (!found.containsKey(d.getAddress())) {
                            String nm = d.getName();
                            found.put(d.getAddress(), btRow(nm, d.getAddress(), "?", "paired",
                                    btType(d), "paired"));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        for (String[] r : found.values()) {
            if (r[1].length() >= 8 && !isRandom(r[1])) {
                String cv = cachedVendor(r[1]);
                if (cv != null) r[6] = cv;
            }
        }

        SharedPreferences.Editor ed = prefs.edit();
        long nowT = System.currentTimeMillis();
        for (String[] r : found.values()) {
            if (btRssi(r) <= -200) continue;
            ed.putLong("bl_" + r[1], nowT);
            if (!prefs.contains("bf_" + r[1])) ed.putLong("bf_" + r[1], nowT);
            ed.putString("bt_" + r[1], r[4]);
            ed.putString("bm_" + r[1], r[0]);
        }
        ed.putBoolean("btbase", true);
        ed.apply();
        btDone = true;
        showBt(found, true);

        final int token = scanToken;
        final List<String[]> snap = new ArrayList<String[]>(found.values());
        final TreeMap<String, String[]> fm = found;
        new Thread(new Runnable() {
            @Override
            public void run() {
                int n = 0;
                for (String[] r : snap) {
                    if (token != scanToken || n >= 8) break;
                    if (r[6].length() > 0 || r[1].length() < 8 || isRandom(r[1])) continue;
                    r[6] = fetchVendor(r[1]);
                    n++;
                    showBt(fm, true);
                    try {
                        Thread.sleep(1100);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        }).start();
    }

    private void showBtMenu(int pos) {
        final List<String[]> rows = btRows;
        if (pos < 0 || pos >= rows.size()) return;
        final String[] r = rows.get(pos);
        final String title = r[9].length() > 0 ? r[9] : (r[0].length() == 0 ? r[1] : r[0]);
        CharSequence[] opts = {"Find where this device is", "Watch it (alarm if it leaves)",
                "Name this device", "Show details"};
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            huntBssid = r[1];
                            huntKind = 1;
                            huntName = title;
                            hunting = false;
                            selectTab(HUNT);
                            exec(new Task() {
                                @Override
                                public void run() throws Exception {
                                    hunt();
                                }
                            });
                        } else if (which == 1) {
                            exec(new Task() {
                                @Override
                                public void run() throws Exception {
                                    btWatch(r[1], title);
                                }
                            });
                        } else if (which == 2) {
                            prompt("Name for " + r[1], r[9], new Callback() {
                                @Override
                                public void got(String s) {
                                    r[9] = s;
                                    prefs.edit().putString("bn_" + r[1], s).apply();
                                    List<String[]> cur = btRows;
                                    TreeMap<String, String[]> m = new TreeMap<String, String[]>();
                                    for (String[] x : cur) m.put(x[1], x);
                                    showBt(m, true);
                                }
                            });
                        } else {
                            showDialog("Bluetooth device", (r[0].length() == 0 ? "(no name)" : r[0])
                                    + "\n" + r[1] + "\nType: " + r[4] + "\nSeen as: " + r[3]
                                    + "\nSignal: " + (btRssi(r) > -200 ? btRssi(r) + " dBm" : "not in range")
                                    + (r[7].length() > 0 ? "\nAdvertises: " + r[7] : "")
                                    + (r[6].length() > 0 ? "\nMaker: " + r[6] : "")
                                    + (r[5].length() > 0 ? "\nPaired with this phone" : ""));
                        }
                    }
                })
                .show();
    }

    private void btWatch(final String addr, final String name) throws Exception {
        final BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null || !ad.isEnabled()) {
            setInfo("[FAIL] Turn Bluetooth on first.");
            return;
        }
        watching = true;
        final long[] seen = {0L};
        final int[] rs = {-100};
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(a)) {
                    BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    short sv = i.getShortExtra(BluetoothDevice.EXTRA_RSSI, (short) -100);
                    if (d != null && addr.equalsIgnoreCase(d.getAddress())) {
                        synchronized (seen) {
                            seen[0] = System.currentTimeMillis();
                            rs[0] = sv;
                        }
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a) && watching) {
                    try {
                        ad.startDiscovery();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        registerReceiver(rc, f);
        android.bluetooth.le.ScanCallback cb = new android.bluetooth.le.ScanCallback() {
            @Override
            public void onScanResult(int type, android.bluetooth.le.ScanResult r) {
                BluetoothDevice d = r.getDevice();
                if (d != null && addr.equalsIgnoreCase(d.getAddress())) {
                    synchronized (seen) {
                        seen[0] = System.currentTimeMillis();
                        rs[0] = r.getRssi();
                    }
                }
            }
        };
        android.bluetooth.le.BluetoothLeScanner le = null;
        try {
            ad.cancelDiscovery();
            ad.startDiscovery();
        } catch (Exception ignored) {
        }
        try {
            le = ad.getBluetoothLeScanner();
            if (le != null) {
                android.bluetooth.le.ScanSettings st = new android.bluetooth.le.ScanSettings.Builder()
                        .setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build();
                le.startScan(null, st, cb);
            }
        } catch (Exception e) {
            le = null;
        }
        showText(">> WATCHING " + name + "\nYou will hear an alarm if it goes out of range.\n"
                + "Switch to another tab to stop watching.");
        long start = System.currentTimeMillis();
        long lastAlarm = 0L;
        boolean alarmed = false;
        try {
            while (!stale() && appActive) {
                long now = System.currentTimeMillis();
                long ls;
                int r;
                synchronized (seen) {
                    ls = seen[0];
                    r = rs[0];
                }
                if (ls == 0L) {
                    if (now - start > 40000L) {
                        setInfo("[FAIL] Cannot find " + name + ".\nIs it switched on and close to the phone?");
                    } else {
                        setInfo("> looking for " + name + " ...");
                    }
                } else {
                    long since = (now - ls) / 1000L;
                    if (since >= 25L) {
                        setInfo("[FAIL] OUT OF RANGE: " + name + "\nlast seen " + since + " seconds ago");
                        alarmed = true;
                        if (soundOn && now - lastAlarm > 1500L) {
                            lastAlarm = now;
                            beep(880, 250);
                        }
                    } else {
                        setInfo(String.format(Locale.US,
                                "[ OK ] IN RANGE: %s\n%d dBm   about %s   last seen %d s ago",
                                name, r, dstr(btDist(r)), since));
                        if (alarmed) {
                            alarmed = false;
                            beep(1400, 120);
                        }
                    }
                }
                Thread.sleep(500);
            }
        } finally {
            try {
                unregisterReceiver(rc);
            } catch (Exception ignored) {
            }
            try {
                if (le != null) le.stopScan(cb);
                ad.cancelDiscovery();
            } catch (Exception ignored) {
            }
            watching = false;
        }
    }

    // ------------------------------------------------------------------
    // MORE: walk map, speed history, alerts, settings
    // ------------------------------------------------------------------
    private String dstr(double m) {
        if (prefs.getBoolean("feet", false)) return String.format(Locale.US, "%.0f ft", m * 3.281);
        return m < 10 ? String.format(Locale.US, "%.1f m", m) : String.format(Locale.US, "%.0f m", m);
    }

    private List<String> moreItems() {
        List<String> l = new ArrayList<String>();
        l.add(">> SIGNAL WALK MAP\nWalk from room to room and mark each spot to see where your Wi-Fi is strong or weak.");
        l.add(">> SPEED HISTORY\nGraph and list of your past speed tests (" + loadSpeed().size() + " saved).");
        boolean g = prefs.getBoolean("guard_on", false);
        l.add(">> NEW-DEVICE ALERTS: " + (g ? "ON" : "OFF") + "\nChecks your Wi-Fi every "
                + prefs.getInt("guard_min", 2) + " min in the background and notifies you when a stranger joins. Tap to switch.");
        l.add(">> SETTINGS\nSound, units, alert interval and clearing saved data.");
        return l;
    }

    private void showMore() {
        setInfo("[+] MORE: tap an item");
        setItems(moreItems());
    }

    private void runMore(int pos) {
        switch (pos) {
            case 0:
                if (walking) {
                    setInfo("> the walk is already running, use MARK SPOT on the graph");
                    return;
                }
                exec(new Task() {
                    @Override
                    public void run() throws Exception {
                        walk();
                    }
                });
                break;
            case 1:
                showSpeedHistory();
                break;
            case 2:
                toggleGuard();
                break;
            default:
                showSettings();
        }
    }

    // ---- speed history
    private List<String[]> loadSpeed() {
        List<String[]> l = new ArrayList<String[]>();
        String s = prefs.getString("sp_hist", "");
        if (s.length() == 0) return l;
        for (String line : s.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length >= 4) l.add(p);
        }
        return l;
    }

    private void saveSpeed(double down, double up, long ping) {
        List<String[]> l = loadSpeed();
        l.add(new String[]{String.valueOf(System.currentTimeMillis()),
                String.format(Locale.US, "%.1f", down), String.format(Locale.US, "%.1f", up),
                String.valueOf(ping)});
        while (l.size() > 40) l.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String[] p : l) {
            sb.append(p[0]).append("|").append(p[1]).append("|").append(p[2]).append("|").append(p[3]).append("\n");
        }
        prefs.edit().putString("sp_hist", sb.toString()).apply();
    }

    private void showSpeedHistory() {
        List<String[]> l = loadSpeed();
        if (l.isEmpty()) {
            setInfo("[WARN] No speed tests saved yet.\nRun the SPEED tab first, results are saved automatically.");
            setItems(new ArrayList<String>(Arrays.asList(">> NO HISTORY YET\nEvery speed test you run is saved here.")));
            return;
        }
        SimpleDateFormat df = new SimpleDateFormat("d MMM HH:mm", Locale.US);
        List<String> out = new ArrayList<String>();
        List<Float> g = new ArrayList<Float>();
        double best = 0;
        double sum = 0;
        int n = 0;
        for (int i = 0; i < l.size(); i++) {
            try {
                double d = Double.parseDouble(l.get(i)[1]);
                g.add(Float.valueOf((float) d));
                best = Math.max(best, d);
                sum += d;
                n++;
            } catch (Exception ignored) {
            }
        }
        for (int i = l.size() - 1; i >= 0; i--) {
            String[] p = l.get(i);
            try {
                out.add(df.format(new Date(Long.parseLong(p[0]))) + "\nDownload " + p[1] + " Mbps   Upload "
                        + p[2] + " Mbps   Ping " + p[3] + " ms");
            } catch (Exception ignored) {
            }
        }
        toolGraph = true;
        applyVisual();
        gset(toArray(g), 0f, (float) Math.max(10.0, best * 1.2), "DOWNLOAD HISTORY", "Mbps");
        setInfo(String.format(Locale.US, "[+] %d tests saved\nbest %.1f Mbps   average %.1f Mbps",
                l.size(), best, n > 0 ? sum / n : 0));
        setItems(out);
    }

    // ---- signal walk map
    private void walk() throws Exception {
        final WifiManager wm = wifi();
        WifiInfo w0 = wm.getConnectionInfo();
        if (w0 == null || w0.getNetworkId() == -1 || w0.getBSSID() == null) {
            setInfo("[FAIL] Connect to your Wi-Fi first, then start the walk.");
            return;
        }
        final String target = w0.getBSSID();
        final double[] latest = {Double.NaN};
        final boolean[] fresh = {false};
        BroadcastReceiver rc = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                try {
                    List<ScanResult> r = wm.getScanResults();
                    if (r != null) {
                        for (ScanResult sr : r) {
                            if (target.equalsIgnoreCase(sr.BSSID)) {
                                synchronized (latest) {
                                    latest[0] = sr.level;
                                    fresh[0] = true;
                                }
                                break;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
                if (walking) {
                    try {
                        wm.startScan();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        synchronized (walkSpots) {
            walkSpots.clear();
        }
        registerReceiver(rc, new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        walking = true;
        toolGraph = true;
        ui.post(new Runnable() {
            @Override
            public void run() {
                applyVisual();
            }
        });
        try {
            wm.startScan();
            showWalk();
            List<Float> hist = new ArrayList<Float>();
            double smooth = Double.NaN;
            long lastSample = 0L;
            long lastText = 0L;
            while (walking && !stale()) {
                long now = System.currentTimeMillis();
                double sample = Double.NaN;
                synchronized (latest) {
                    if (fresh[0]) {
                        sample = latest[0];
                        fresh[0] = false;
                    }
                }
                if (Double.isNaN(sample) && now - lastSample > 2500L) {
                    WifiInfo wi = wm.getConnectionInfo();
                    if (wi != null) sample = wi.getRssi();
                }
                if (!Double.isNaN(sample)) {
                    lastSample = now;
                    smooth = Double.isNaN(smooth) ? sample : smooth * 0.5 + sample * 0.5;
                    walkRssi = smooth;
                }
                if (!Double.isNaN(smooth) && now - lastText >= 500L) {
                    lastText = now;
                    hist.add(Float.valueOf((float) smooth));
                    if (hist.size() > 100) hist.remove(0);
                    gset(toArray(hist), -100f, -20f, "SIGNAL WALK", "dBm");
                    int sp;
                    synchronized (walkSpots) {
                        sp = walkSpots.size();
                    }
                    setInfo(String.format(Locale.US,
                            "> SIGNAL WALK\nNow: %.0f dBm (%s)\nWalk to a room, wait 3 seconds, tap MARK SPOT.\nSpots marked: %d   (switch tab to stop)",
                            smooth, quality((int) Math.round(smooth)), sp));
                }
                Thread.sleep(120);
            }
        } finally {
            try {
                unregisterReceiver(rc);
            } catch (Exception ignored) {
            }
            walking = false;
            ui.post(new Runnable() {
                @Override
                public void run() {
                    applyVisual();
                }
            });
        }
    }

    private void markSpot() {
        if (!walking) return;
        prompt("Name this spot (example: Kitchen)", "", new Callback() {
            @Override
            public void got(String s) {
                String label = s.length() == 0 ? "Spot" : s;
                synchronized (walkSpots) {
                    walkSpots.add(new String[]{label, String.valueOf(Math.round(walkRssi))});
                }
                showWalk();
            }
        });
    }

    private void showWalk() {
        List<String[]> spots;
        synchronized (walkSpots) {
            spots = new ArrayList<String[]>(walkSpots);
        }
        List<String> out = new ArrayList<String>();
        if (spots.isEmpty()) {
            out.add(">> HOW IT WORKS\nWalk to a room and wait a few seconds so the number settles. Then tap MARK SPOT and type the room name. Do this in every room.");
        } else {
            String[] best = spots.get(0);
            String[] worst = spots.get(0);
            for (String[] sp : spots) {
                if (Integer.parseInt(sp[1]) > Integer.parseInt(best[1])) best = sp;
                if (Integer.parseInt(sp[1]) < Integer.parseInt(worst[1])) worst = sp;
            }
            int w = Integer.parseInt(worst[1]);
            out.add(">> SUMMARY\nBest : " + best[0] + " (" + best[1] + " dBm)\nWorst: " + worst[0] + " (" + worst[1]
                    + " dBm)\n" + (w < -75 ? "Dead zone found: move the router closer or add a repeater."
                    : "Coverage looks good in every spot you checked."));
            for (String[] sp : spots) {
                int r = Integer.parseInt(sp[1]);
                String tag = r >= -65 ? "[ OK ]" : (r >= -75 ? "[WARN]" : "[FAIL]");
                out.add(tag + " " + sp[0] + "\n" + r + " dBm (" + quality(r) + ")\n" + meter((r + 95) / 60.0, 30));
            }
        }
        setItems(out);
    }

    // ---- background alerts
    private void guardStart() {
        Intent i = new Intent(this, GuardService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Exception e) {
            setInfo("[WARN] Could not start the guard: " + e.getMessage());
        }
    }

    private void guardStop() {
        try {
            stopService(new Intent(this, GuardService.class));
        } catch (Exception ignored) {
        }
    }

    private void toggleGuard() {
        boolean on = !prefs.getBoolean("guard_on", false);
        if (on) {
            if (!prefs.getBoolean("baseline", false)) {
                setInfo("[WARN] Run the DEVICES tab once first, so I know which devices are yours.");
                return;
            }
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                setInfo("> allow notifications, then tap this item again");
                return;
            }
            prefs.edit().putBoolean("guard_on", true).apply();
            guardStart();
            setInfo("[ OK ] Alerts are ON. You get a notification when a new device joins your Wi-Fi.");
        } else {
            prefs.edit().putBoolean("guard_on", false).apply();
            guardStop();
            setInfo("[+] Alerts are OFF.");
        }
        setItems(moreItems());
    }

    // ---- settings
    private void clearPrefix(String... ps) {
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : new ArrayList<String>(prefs.getAll().keySet())) {
            for (String p : ps) {
                if (k.startsWith(p)) {
                    ed.remove(k);
                    break;
                }
            }
        }
        ed.apply();
    }

    private void showSettings() {
        final int[] mins = {1, 2, 5, 10, 15};
        CharSequence[] opts = {
                "Sound: " + (soundOn ? "ON" : "OFF") + "   (tap to switch)",
                "Units: " + (prefs.getBoolean("feet", false) ? "feet" : "metres") + "   (tap to switch)",
                "Alert check every: " + prefs.getInt("guard_min", 2) + " min   (tap to change)",
                "Clear Wi-Fi device history and names",
                "Clear Bluetooth history and names",
                "Clear speed history",
                "Reset distance calibration",
                "Clear EVERYTHING saved"};
        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == 0) {
                            soundOn = !soundOn;
                            prefs.edit().putBoolean("sound", soundOn).apply();
                            ovSound.setText(soundOn ? "SOUND ON" : "SOUND OFF");
                            showSettings();
                        } else if (which == 1) {
                            boolean f = !prefs.getBoolean("feet", false);
                            prefs.edit().putBoolean("feet", f).apply();
                            RadarView.feet = f;
                            showSettings();
                        } else if (which == 2) {
                            int cur = prefs.getInt("guard_min", 2);
                            int next = mins[0];
                            for (int i = 0; i < mins.length; i++) {
                                if (mins[i] == cur) next = mins[(i + 1) % mins.length];
                            }
                            prefs.edit().putInt("guard_min", next).apply();
                            if (prefs.getBoolean("guard_on", false)) {
                                guardStop();
                                guardStart();
                            }
                            showSettings();
                        } else if (which == 3) {
                            clearPrefix("f_", "l_", "t_", "n_", "al_");
                            prefs.edit().remove("baseline").apply();
                            setInfo("[ OK ] Wi-Fi device history cleared. The next DEVICES scan starts fresh.");
                        } else if (which == 4) {
                            clearPrefix("bf_", "bl_", "bt_", "bm_", "bn_");
                            prefs.edit().remove("btbase").apply();
                            setInfo("[ OK ] Bluetooth history cleared.");
                        } else if (which == 5) {
                            prefs.edit().remove("sp_hist").apply();
                            setInfo("[ OK ] Speed history cleared.");
                        } else if (which == 6) {
                            prefs.edit().remove("ref24").remove("ref5").remove("btref").apply();
                            setInfo("[ OK ] Distance calibration reset.");
                        } else {
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("Clear everything?")
                                    .setMessage("This deletes all saved names, history, settings and calibration.")
                                    .setPositiveButton("CLEAR", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d2, int w2) {
                                            guardStop();
                                            prefs.edit().clear().apply();
                                            soundOn = true;
                                            RadarView.feet = false;
                                            ovSound.setText("SOUND ON");
                                            setInfo("[ OK ] Everything cleared.");
                                            setItems(moreItems());
                                        }
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                        }
                        if (mode == MORE) setItems(moreItems());
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // ------------------------------------------------------------------
    // SPEED TEST
    // ------------------------------------------------------------------
    private static float[] toArray(List<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i).floatValue();
        return a;
    }

    private static String meter(double frac, int w) {
        int n = (int) Math.max(0, Math.min(w, Math.round(frac * w)));
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < w; i++) s.append(i < n ? '#' : '-');
        return s.append("]").toString();
    }

    private void speedTest() throws Exception {
        gset(new float[0], 0f, 100f, "SPEED TEST", "Mbps");
        setInfo("> measuring latency ...");
        long[] t = new long[6];
        int ok = 0;
        for (int i = 0; i < 6; i++) {
            long a = System.nanoTime();
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress("1.1.1.1", 443), 2000);
                s.close();
                t[ok++] = (System.nanoTime() - a) / 1000000L;
            } catch (Exception ignored) {
            }
            Thread.sleep(80);
        }
        if (ok == 0) {
            setInfo("[FAIL] No internet connection. Check your Wi-Fi.");
            return;
        }
        long min = Long.MAX_VALUE, sum = 0, jit = 0;
        for (int i = 0; i < ok; i++) {
            min = Math.min(min, t[i]);
            sum += t[i];
            if (i > 0) jit += Math.abs(t[i] - t[i - 1]);
        }
        long avg = sum / ok;
        jit = ok > 1 ? jit / (ok - 1) : 0;

        // download
        List<Float> samples = new ArrayList<Float>();
        double down = 0;
        double peak = 10;
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://speed.cloudflare.com/__down?bytes=60000000").openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(8000);
            InputStream in = c.getInputStream();
            byte[] buf = new byte[65536];
            long start = System.nanoTime();
            long last = start;
            long bytes = 0;
            long lastBytes = 0;
            while (true) {
                int n = in.read(buf);
                if (n < 0) break;
                bytes += n;
                long now = System.nanoTime();
                if (now - last > 300000000L) {
                    double mbps = (bytes - lastBytes) * 8.0 / ((now - last) / 1e9) / 1e6;
                    lastBytes = bytes;
                    last = now;
                    samples.add(Float.valueOf((float) mbps));
                    peak = Math.max(peak, mbps);
                    gset(toArray(samples), 0f, (float) (peak * 1.25), "DOWNLOAD", "Mbps");
                    setInfo(String.format(Locale.US, "> DOWNLOAD  %.1f Mbps\n%s\nping %d ms",
                            mbps, meter(mbps / Math.max(peak, 1), 30), min));
                }
                if (now - start > 6000000000L) break;
            }
            long end = System.nanoTime();
            in.close();
            c.disconnect();
            down = bytes * 8.0 / ((end - start) / 1e9) / 1e6;
        } catch (Exception e) {
            setInfo("[WARN] Download test failed: " + e.getMessage());
        }

        // upload
        double up = 0;
        List<Float> usamples = new ArrayList<Float>();
        double upeak = 5;
        try {
            int total = 4000000;
            HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://speed.cloudflare.com/__up").openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(10000);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setFixedLengthStreamingMode(total);
            OutputStream os = c.getOutputStream();
            byte[] chunk = new byte[32768];
            long start = System.nanoTime();
            long last = start;
            long sent = 0;
            long lastSent = 0;
            try {
                while (sent < total) {
                    int n = (int) Math.min(chunk.length, total - sent);
                    os.write(chunk, 0, n);
                    sent += n;
                    long now = System.nanoTime();
                    if (now - last > 300000000L) {
                        double mbps = (sent - lastSent) * 8.0 / ((now - last) / 1e9) / 1e6;
                        lastSent = sent;
                        last = now;
                        usamples.add(Float.valueOf((float) mbps));
                        upeak = Math.max(upeak, mbps);
                        gset(toArray(usamples), 0f, (float) (upeak * 1.25), "UPLOAD", "Mbps");
                        setInfo(String.format(Locale.US, "> UPLOAD  %.1f Mbps\n%s",
                                mbps, meter(mbps / Math.max(upeak, 1), 30)));
                    }
                    if (now - start > 5000000000L) break;
                }
                os.flush();
            } catch (Exception ignored) {
            }
            long end = System.nanoTime();
            up = sent * 8.0 / ((end - start) / 1e9) / 1e6;
            try {
                os.close();
            } catch (Exception ignored) {
            }
            c.disconnect();
        } catch (Exception e) {
            // upload not available
        }

        if (down > 0) saveSpeed(down, up, avg);
        String verdict;
        if (down < 3) verdict = "Very slow: basic browsing only";
        else if (down < 10) verdict = "OK for browsing and music, video may buffer";
        else if (down < 30) verdict = "Good: HD video and video calls";
        else if (down < 100) verdict = "Fast: 4K video, gaming, big downloads";
        else verdict = "Excellent: anything you want";

        List<String> out = new ArrayList<String>();
        out.add(String.format(Locale.US, "[ OK ] DOWNLOAD\n%.1f Mbps\n%s", down,
                meter(down / 100.0, 30)));
        out.add(String.format(Locale.US, "[ OK ] UPLOAD\n%.1f Mbps\n%s", up, meter(up / 50.0, 30)));
        out.add(String.format(Locale.US, "[ OK ] LATENCY\nping %d ms (best %d)   jitter %d ms", avg, min, jit));
        out.add(">> VERDICT\n" + verdict);
        setItems(out);
        setInfo(String.format(Locale.US, "[+] speed test done\ndown %.1f Mbps   up %.1f Mbps   ping %d ms",
                down, up, avg));
        if (!samples.isEmpty()) {
            gset(toArray(samples), 0f, (float) (peak * 1.25), "DOWNLOAD", "Mbps");
        }
    }

    // ------------------------------------------------------------------
    // SECURITY AUDIT
    // ------------------------------------------------------------------
    private void audit() throws Exception {
        WifiManager wm = wifi();
        WifiInfo wi = wm.getConnectionInfo();
        DhcpInfo dh = wm.getDhcpInfo();
        if (wi == null || wi.getIpAddress() == 0 || dh == null) {
            setInfo("[FAIL] Connect to your Wi-Fi first, then press AUDIT.");
            return;
        }
        setInfo("> auditing your network ...");
        List<String> out = new ArrayList<String>();
        int score = 100;

        List<ScanResult> res = scanWifi(5);
        ScanResult mine = null;
        if (res != null && wi.getBSSID() != null) {
            for (ScanResult s : res) {
                if (s.BSSID != null && s.BSSID.equalsIgnoreCase(wi.getBSSID())) {
                    mine = s;
                    break;
                }
            }
        }
        if (mine == null) {
            out.add("[WARN] Could not read your router's security type.\nTurn Location ON and allow the permission, then run AUDIT again.");
            score -= 5;
        } else {
            String sec = security(mine.capabilities);
            if (sec.startsWith("OPEN")) {
                out.add("[FAIL] Your Wi-Fi has NO password.\nAnyone can join and watch your traffic.\nFix: set WPA2 or WPA3 in the router settings.");
                score -= 45;
            } else if (sec.contains("WEP")) {
                out.add("[FAIL] Encryption is WEP, which can be cracked in minutes.\nFix: switch the router to WPA2 or WPA3.");
                score -= 40;
            } else if (sec.contains("WPA (old)") && !sec.contains("WPA2") && !sec.contains("WPA3")) {
                out.add("[WARN] Encryption is old WPA.\nFix: switch the router to WPA2 or WPA3.");
                score -= 20;
            } else {
                out.add("[ OK ] Encryption: " + sec);
            }
            if (mine.capabilities != null && mine.capabilities.contains("WPS")) {
                out.add("[WARN] WPS is switched on.\nFix: turn WPS off in the router settings, it is a known weak point.");
                score -= 5;
            }
            int ch = channel(mine.frequency);
            boolean g24 = mine.frequency < 4900;
            int crowd = 0;
            if (res != null) {
                for (ScanResult s : res) {
                    if (s == mine) continue;
                    boolean sg24 = s.frequency < 4900;
                    if (sg24 != g24) continue;
                    if (Math.abs(channel(s.frequency) - ch) <= (g24 ? 4 : 0)) crowd++;
                }
            }
            if (crowd >= 6) {
                out.add("[WARN] Your channel " + ch + " is crowded: " + crowd
                        + " other networks overlap it.\nFix: use the RADAR tab to see the best channel.");
                score -= 5;
            } else {
                out.add("[ OK ] Channel " + ch + " is not crowded (" + crowd + " overlapping networks)");
            }
        }

        // router ports
        String gw = intToIp(dh.gateway);
        int[] rp = {21, 22, 23, 80, 443, 5555, 7547, 8080};
        Set<Integer> open = openPorts(gw, rp, 300);
        boolean risky = false;
        if (open.contains(23)) {
            out.add("[FAIL] Router has Telnet (port 23) open.\nFix: disable Telnet in the router settings.");
            score -= 25;
            risky = true;
        }
        if (open.contains(5555)) {
            out.add("[FAIL] Router has Android debug port 5555 open.");
            score -= 15;
            risky = true;
        }
        if (open.contains(21)) {
            out.add("[WARN] Router has FTP (port 21) open.\nFix: turn off FTP / USB sharing if you do not use it.");
            score -= 8;
            risky = true;
        }
        if (open.contains(7547)) {
            out.add("[WARN] Router remote management (TR-069, port 7547) is reachable.");
            score -= 8;
            risky = true;
        }
        if (open.contains(80) && !open.contains(443)) {
            out.add("[WARN] Router login page uses plain HTTP (not encrypted).\nNormal for many home routers, just never log in on public Wi-Fi.");
            score -= 2;
        }
        if (!risky) out.add("[ OK ] No risky services open on the router (" + gw + ")");

        // signal
        int rssi = wi.getRssi();
        if (rssi < -78) {
            out.add("[WARN] Signal is weak (" + rssi + " dBm).\nMove closer to the router or use a repeater.");
            score -= 3;
        } else {
            out.add("[ OK ] Signal is " + quality(rssi) + " (" + rssi + " dBm)");
        }

        // strangers
        List<String[]> snap = devices;
        if (snap.size() <= 1) {
            out.add("[WARN] I have not checked who is connected yet.\nRun the DEVICES tab first, then AUDIT again.");
        } else {
            int nw = 0;
            for (String[] d : snap) if (d[FLAG].equals("NEW")) nw++;
            if (nw > 0) {
                out.add("[FAIL] " + nw + " NEW device(s) joined since your last scan.\nCheck the DEVICES tab. If you do not know them, change your Wi-Fi password.");
                score -= Math.min(20, nw * 7);
            } else {
                out.add("[ OK ] " + snap.size() + " devices connected, none new since last scan");
            }
        }

        // open networks around
        if (res != null) {
            int op = 0;
            for (ScanResult s : res) if (security(s.capabilities).startsWith("OPEN")) op++;
            out.add(">> INFO\n" + op + " open (no password) network(s) are around you.\nNever do banking on those.");
        }

        if (score < 0) score = 0;
        String grade = score >= 85 ? "[ OK ] STRONG" : (score >= 60 ? "[WARN] FAIR" : "[FAIL] WEAK");
        out.add(0, grade + "\nSECURITY SCORE: " + score + "/100\n" + meter(score / 100.0, 30));
        setItems(out);
        setInfo("[+] audit finished: score " + score + "/100");
    }

    private Set<Integer> openPorts(final String host, int[] ports, final int timeout) throws Exception {
        final Set<Integer> open = Collections.synchronizedSet(new HashSet<Integer>());
        ExecutorService pool = Executors.newFixedThreadPool(24);
        for (final int p : ports) {
            pool.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                        Socket s = new Socket();
                        s.connect(new InetSocketAddress(host, p), timeout);
                        s.close();
                        open.add(Integer.valueOf(p));
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(15, TimeUnit.SECONDS);
        return open;
    }

    private String portScanText(String host) throws Exception {
        int[] ports = new int[SERVICES.length];
        for (int i = 0; i < ports.length; i++) ports[i] = Integer.parseInt(SERVICES[i][0]);
        Set<Integer> open = openPorts(host, ports, 400);
        StringBuilder m = new StringBuilder();
        for (String[] sv : SERVICES) {
            if (open.contains(Integer.valueOf(Integer.parseInt(sv[0])))) {
                m.append(sv[0]).append("/tcp  OPEN  ").append(sv[1]).append("\n");
            }
        }
        if (m.length() == 0) m.append("No common ports open.\n");
        m.append("\nChecked ").append(SERVICES.length).append(" common ports on ").append(host).append(".");
        return m.toString();
    }

    // ------------------------------------------------------------------
    // TOOLS
    // ------------------------------------------------------------------
    private String gatewayIp() {
        DhcpInfo dh = wifi().getDhcpInfo();
        return (dh == null || dh.gateway == 0) ? "" : intToIp(dh.gateway);
    }

    private void runTool(final int idx) {
        String title;
        String def;
        switch (idx) {
            case 0:
                title = "Ping which host?";
                def = "google.com";
                break;
            case 1:
                title = "Live ping which host?";
                def = "google.com";
                break;
            case 2:
                title = "Trace route to?";
                def = "google.com";
                break;
            case 3:
                title = "Look up which website?";
                def = "google.com";
                break;
            case 4:
                title = "IP or website (empty = my own)";
                def = "";
                break;
            case 5:
                title = "Scan common ports of which host?";
                def = gatewayIp();
                break;
            case 6:
                title = "host start-end   (example: 192.168.1.1 1-1024)";
                def = gatewayIp() + " 1-1024";
                break;
            case 7:
                title = "Website to check";
                def = "google.com";
                break;
            case 10:
                title = "MAC address to wake (AA:BB:CC:DD:EE:FF)";
                def = "";
                break;
            case 11:
                title = "MAC address to look up";
                def = "";
                break;
            case 12:
                title = "Password length (8-64)";
                def = "16";
                break;
            case 13:
                String gw = gatewayIp();
                if (gw.length() == 0) {
                    setInfo("[FAIL] Connect to Wi-Fi first.");
                } else {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://" + gw)));
                }
                return;
            default:
                runToolArg(idx, "");
                return;
        }
        prompt(title, def, new Callback() {
            @Override
            public void got(String s) {
                if (s.length() > 0 || idx == 4) runToolArg(idx, s);
            }
        });
    }

    private void runToolArg(final int idx, final String arg) {
        exec(new Task() {
            @Override
            public void run() throws Exception {
                switch (idx) {
                    case 0:
                        setInfo("> ping " + arg);
                        showText("running ...");
                        showText(pingText(arg));
                        setInfo("[+] ping finished");
                        break;
                    case 1:
                        livePing(arg);
                        break;
                    case 2:
                        traceroute(arg);
                        break;
                    case 3: {
                        setInfo("> dns lookup " + arg);
                        long t = System.nanoTime();
                        InetAddress[] all = InetAddress.getAllByName(arg);
                        long ms = (System.nanoTime() - t) / 1000000L;
                        StringBuilder sb = new StringBuilder("[ OK ] " + arg + "  (" + ms + " ms)\n");
                        for (InetAddress a : all) {
                            sb.append(a.getHostAddress()).append(a.getAddress().length == 4 ? "   IPv4\n" : "   IPv6\n");
                        }
                        showText(sb.toString());
                        setInfo("[+] lookup finished");
                        break;
                    }
                    case 4:
                        ipLookup(arg);
                        break;
                    case 5:
                        setInfo("> scanning ports of " + arg + " ...");
                        showText(portScanText(arg));
                        setInfo("[+] port scan finished");
                        break;
                    case 6:
                        portRange(arg);
                        break;
                    case 7:
                        siteCheck(arg);
                        break;
                    case 8:
                        dnsSpeed();
                        break;
                    case 9:
                        subnetCalc();
                        break;
                    case 10:
                        wake(arg);
                        break;
                    case 11: {
                        String v = isRandom(arg) ? "Private/random MAC (no maker)" : vendorOf(arg);
                        showText("[ OK ] " + arg.toUpperCase(Locale.US) + "\nMaker: " + v);
                        setInfo("[+] lookup finished");
                        break;
                    }
                    default:
                        passwordGen(arg);
                }
            }
        });
    }

    private static long tcpMs(String host, int port, int timeout) {
        try {
            long t = System.nanoTime();
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), timeout);
            s.close();
            return (System.nanoTime() - t) / 1000000L;
        } catch (Exception e) {
            return -1L;
        }
    }

    private void livePing(String host) throws Exception {
        toolGraph = true;
        ui.post(new Runnable() {
            @Override
            public void run() {
                applyVisual();
            }
        });
        showText(">> LIVE PING " + host + "\nMeasuring 60 samples, one every half second.\nSwitch tab to stop.");
        List<Float> vals = new ArrayList<Float>();
        int sent = 0;
        int lost = 0;
        double sum = 0;
        double min = 1e9;
        double max = 0;
        for (int i = 0; i < 60 && !stale(); i++) {
            long ms = tcpMs(host, 443, 1500);
            sent++;
            if (ms < 0) {
                lost++;
            } else {
                vals.add(Float.valueOf((float) ms));
                sum += ms;
                min = Math.min(min, ms);
                max = Math.max(max, ms);
            }
            if (!vals.isEmpty()) {
                gset(toArray(vals), 0f, (float) Math.max(50.0, max * 1.2), "LIVE PING " + host, "ms");
                setInfo(String.format(Locale.US,
                        "> live ping %s\nsent %d   lost %d (%.0f%%)\nmin %.0f   avg %.0f   max %.0f ms",
                        host, sent, lost, 100.0 * lost / sent, min, sum / vals.size(), max));
            } else {
                setInfo("> live ping " + host + "\nno reply yet (" + sent + " tries)");
            }
            Thread.sleep(500);
        }
        if (!stale()) setInfo("[+] live ping finished: " + sent + " sent, " + lost + " lost");
    }

    private void ipLookup(String arg) throws Exception {
        setInfo("> looking up " + (arg.length() == 0 ? "your IP" : arg));
        String target = "";
        if (arg.length() > 0) target = InetAddress.getByName(arg).getHostAddress() + "/";
        JSONObject o = new JSONObject(httpGet("https://ipinfo.io/" + target + "json"));
        StringBuilder sb = new StringBuilder("[ OK ] IP LOOKUP\n");
        sb.append("IP       : ").append(o.optString("ip", "?")).append("\n");
        sb.append("Hostname : ").append(o.optString("hostname", "-")).append("\n");
        sb.append("Provider : ").append(o.optString("org", "?")).append("\n");
        sb.append("Location : ").append(o.optString("city", "?")).append(", ")
                .append(o.optString("region", "?")).append(", ").append(o.optString("country", "?")).append("\n");
        sb.append("Timezone : ").append(o.optString("timezone", "?")).append("\n");
        sb.append("(location is approximate)");
        showText(sb.toString());
        setInfo("[+] lookup finished");
    }

    private void portRange(String arg) throws Exception {
        String[] parts = arg.trim().split("\\s+");
        if (parts.length < 2 || !parts[1].contains("-")) {
            setInfo("[FAIL] Use the format:  host start-end   for example  192.168.1.1 1-1024");
            return;
        }
        final String host = parts[0];
        String[] r = parts[1].split("-");
        int lo = Integer.parseInt(r[0].trim());
        int hi = Integer.parseInt(r[1].trim());
        if (lo < 1) lo = 1;
        if (hi > 65535) hi = 65535;
        if (hi - lo > 6000) hi = lo + 6000;
        setInfo("> scanning " + host + " ports " + lo + "-" + hi + " ...");
        final Map<Integer, String> open = Collections.synchronizedMap(new TreeMap<Integer, String>());
        ExecutorService pool = Executors.newFixedThreadPool(100);
        for (int p = lo; p <= hi; p++) {
            final int port = p;
            pool.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                        Socket s = new Socket();
                        s.connect(new InetSocketAddress(host, port), 200);
                        s.close();
                        String nm = "";
                        for (String[] sv : SERVICES) if (sv[0].equals(String.valueOf(port))) nm = sv[1];
                        open.put(Integer.valueOf(port), nm);
                    } catch (Exception ignored) {
                    }
                }
            });
        }
        pool.shutdown();
        pool.awaitTermination(90, TimeUnit.SECONDS);
        StringBuilder sb = new StringBuilder();
        synchronized (open) {
            for (Map.Entry<Integer, String> e : open.entrySet()) {
                sb.append(e.getKey()).append("/tcp  OPEN  ").append(e.getValue()).append("\n");
            }
        }
        if (sb.length() == 0) sb.append("No open ports found.\n");
        sb.append("\nScanned ").append(host).append(" ports ").append(lo).append("-").append(hi).append(".");
        showText(sb.toString());
        setInfo("[+] range scan finished: " + open.size() + " open");
    }

    private void siteCheck(String arg) throws Exception {
        String u = arg.startsWith("http") ? arg : "https://" + arg;
        setInfo("> checking " + u);
        long t0 = System.nanoTime();
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(8000);
        c.setRequestProperty("User-Agent", "nethawk");
        int code = c.getResponseCode();
        long ms = (System.nanoTime() - t0) / 1000000L;
        StringBuilder sb = new StringBuilder();
        sb.append(code >= 200 && code < 400 ? "[ OK ] " : "[WARN] ").append("WEBSITE ").append(u).append("\n");
        sb.append("Status      : ").append(code).append("\n");
        sb.append("Response    : ").append(ms).append(" ms\n");
        sb.append("Final URL   : ").append(c.getURL()).append("\n");
        String sv = c.getHeaderField("Server");
        if (sv != null) sb.append("Server      : ").append(sv).append("\n");
        String ct = c.getContentType();
        if (ct != null) sb.append("Content     : ").append(ct).append("\n");
        if (c instanceof javax.net.ssl.HttpsURLConnection) {
            try {
                java.security.cert.Certificate[] certs =
                        ((javax.net.ssl.HttpsURLConnection) c).getServerCertificates();
                if (certs.length > 0 && certs[0] instanceof java.security.cert.X509Certificate) {
                    java.security.cert.X509Certificate x = (java.security.cert.X509Certificate) certs[0];
                    long days = (x.getNotAfter().getTime() - System.currentTimeMillis()) / 86400000L;
                    sb.append("SSL expires : ").append(new SimpleDateFormat("d MMM yyyy", Locale.US)
                            .format(x.getNotAfter())).append("  (").append(days).append(" days)\n");
                    sb.append("SSL issuer  : ").append(x.getIssuerDN().getName()).append("\n");
                }
            } catch (Exception ignored) {
            }
        }
        c.disconnect();
        showText(sb.toString());
        setInfo("[+] website check finished");
    }

    private static byte[] dnsQuery() throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int[] head = {0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0};
        for (int h : head) b.write(h);
        for (String part : "www.google.com".split("\\.")) {
            b.write(part.length());
            b.write(part.getBytes("US-ASCII"));
        }
        b.write(0);
        b.write(0);
        b.write(1);
        b.write(0);
        b.write(1);
        return b.toByteArray();
    }

    private static long dnsMs(String server) {
        try {
            byte[] q = dnsQuery();
            DatagramSocket ds = new DatagramSocket();
            ds.setSoTimeout(1500);
            long t = System.nanoTime();
            ds.send(new DatagramPacket(q, q.length, InetAddress.getByName(server), 53));
            byte[] buf = new byte[512];
            ds.receive(new DatagramPacket(buf, buf.length));
            long ms = (System.nanoTime() - t) / 1000000L;
            ds.close();
            return ms;
        } catch (Exception e) {
            return -1L;
        }
    }

    private void dnsSpeed() throws Exception {
        setInfo("> testing DNS servers ...");
        List<String[]> servers = new ArrayList<String[]>();
        String gw = gatewayIp();
        if (gw.length() > 0) servers.add(new String[]{"Your router", gw});
        servers.add(new String[]{"Google", "8.8.8.8"});
        servers.add(new String[]{"Cloudflare", "1.1.1.1"});
        servers.add(new String[]{"Quad9", "9.9.9.9"});
        servers.add(new String[]{"OpenDNS", "208.67.222.222"});
        List<String> out = new ArrayList<String>();
        String bestName = "";
        double bestAvg = 1e9;
        for (String[] sv : servers) {
            double sum = 0;
            int ok = 0;
            for (int i = 0; i < 4; i++) {
                long ms = dnsMs(sv[1]);
                if (ms >= 0) {
                    sum += ms;
                    ok++;
                }
            }
            if (ok == 0) {
                out.add("[WARN] " + sv[0] + " (" + sv[1] + ")\nno reply");
            } else {
                double avg = sum / ok;
                if (avg < bestAvg) {
                    bestAvg = avg;
                    bestName = sv[0] + " (" + sv[1] + ")";
                }
                out.add(String.format(Locale.US, "[ OK ] %s (%s)\n%.0f ms   %s", sv[0], sv[1], avg,
                        meter(1.0 - Math.min(1.0, avg / 150.0), 20)));
            }
            setItems(new ArrayList<String>(out));
        }
        out.add(0, ">> FASTEST DNS\n" + (bestName.length() == 0 ? "none replied" : bestName));
        setItems(out);
        setInfo("[+] DNS test finished");
    }

    private static String bigIp(int v) {
        return ((v >>> 24) & 255) + "." + ((v >>> 16) & 255) + "." + ((v >>> 8) & 255) + "." + (v & 255);
    }

    private void subnetCalc() throws Exception {
        DhcpInfo dh = wifi().getDhcpInfo();
        if (dh == null || dh.ipAddress == 0) {
            setInfo("[FAIL] Connect to Wi-Fi first.");
            return;
        }
        int ip = Integer.reverseBytes(dh.ipAddress);
        int mask = dh.netmask == 0 ? 0xFFFFFF00 : Integer.reverseBytes(dh.netmask);
        int net = ip & mask;
        int bc = net | ~mask;
        int cidr = Integer.bitCount(mask);
        long hosts = cidr >= 31 ? 0 : (1L << (32 - cidr)) - 2;
        StringBuilder sb = new StringBuilder("[ OK ] YOUR NETWORK\n");
        sb.append("My IP      : ").append(bigIp(ip)).append("/").append(cidr).append("\n");
        sb.append("Mask       : ").append(bigIp(mask)).append("\n");
        sb.append("Network    : ").append(bigIp(net)).append("\n");
        sb.append("First host : ").append(bigIp(net + 1)).append("\n");
        sb.append("Last host  : ").append(bigIp(bc - 1)).append("\n");
        sb.append("Broadcast  : ").append(bigIp(bc)).append("\n");
        sb.append("Max hosts  : ").append(hosts);
        showText(sb.toString());
        setInfo("[+] subnet calculated");
    }

    private void passwordGen(String arg) throws Exception {
        int len = 16;
        try {
            len = Integer.parseInt(arg.trim());
        } catch (Exception ignored) {
        }
        len = Math.max(8, Math.min(64, len));
        SecureRandom rnd = new SecureRandom();
        String alnum = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        String full = alnum + "!@#$%^&*-_+=?";
        StringBuilder a = new StringBuilder();
        StringBuilder b = new StringBuilder();
        StringBuilder c = new StringBuilder();
        for (int i = 0; i < len; i++) {
            a.append(full.charAt(rnd.nextInt(full.length())));
            b.append(alnum.charAt(rnd.nextInt(alnum.length())));
            c.append(rnd.nextInt(10));
        }
        List<String> out = new ArrayList<String>();
        out.add("[ OK ] STRONGEST (letters, numbers, symbols)\n" + a);
        out.add("[ OK ] EASY TO TYPE (letters and numbers)\n" + b);
        out.add("[ OK ] NUMBERS ONLY\n" + c);
        out.add(">> TIP\nUse a different password for Wi-Fi than for your accounts. Set it in your router settings with WPA2 or WPA3.");
        setItems(out);
        setInfo("[+] passwords generated (not saved anywhere)");
    }

    private static void watchdog(final Process p, final int ms) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(ms);
                } catch (InterruptedException ignored) {
                }
                try {
                    p.destroy();
                } catch (Exception ignored) {
                }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private static String runCmd(String[] cmd, int ms) {
        StringBuilder sb = new StringBuilder();
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            watchdog(p, ms);
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String l;
            while ((l = r.readLine()) != null) sb.append(l).append("\n");
            r.close();
        } catch (Exception ignored) {
        }
        return sb.toString();
    }

    private String pingText(String host) {
        String out = runCmd(new String[]{"ping", "-c", "4", host}, 15000);
        if (out.trim().length() == 0) {
            StringBuilder sb = new StringBuilder("(system ping not available, using TCP ping)\n");
            for (int i = 0; i < 4; i++) sb.append("tcp 443 -> ").append(tcpPing(host, 443)).append("\n");
            return sb.toString();
        }
        return out;
    }

    private void traceroute(String host) throws Exception {
        Pattern pf = Pattern.compile("[Ff]rom ([0-9.]+)");
        Pattern pr = Pattern.compile("bytes from ([0-9.]+)");
        Pattern pt = Pattern.compile("time[=<]([0-9.]+)");
        StringBuilder sb = new StringBuilder();
        setInfo("> traceroute " + host + " (can take up to a minute)");
        for (int ttl = 1; ttl <= 20; ttl++) {
            String out = runCmd(new String[]{"ping", "-c", "1", "-t", String.valueOf(ttl), host}, 4000);
            String hop = null;
            boolean reached = false;
            Matcher m = pr.matcher(out);
            if (m.find()) {
                hop = m.group(1);
                reached = true;
            } else {
                m = pf.matcher(out);
                if (m.find()) hop = m.group(1);
            }
            String tm = "";
            m = pt.matcher(out);
            if (m.find()) tm = m.group(1) + " ms";
            sb.append(String.format(Locale.US, "%2d  %-16s %s\n", ttl, hop == null ? "* * *" : hop, tm));
            showText(sb.toString());
            if (reached) break;
        }
        setInfo("[+] traceroute finished");
    }

    private void wake(String macText) throws Exception {
        String hex = macText.replace(":", "").replace("-", "").trim();
        if (hex.length() != 12) {
            setInfo("[FAIL] MAC must look like AA:BB:CC:DD:EE:FF");
            return;
        }
        byte[] mac = new byte[6];
        for (int i = 0; i < 6; i++) {
            mac[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        byte[] pkt = new byte[6 + 16 * 6];
        for (int i = 0; i < 6; i++) pkt[i] = (byte) 0xFF;
        for (int i = 0; i < 16; i++) System.arraycopy(mac, 0, pkt, 6 + i * 6, 6);
        DatagramSocket ds = new DatagramSocket();
        ds.setBroadcast(true);
        String gw = gatewayIp();
        List<String> targets = new ArrayList<String>();
        targets.add("255.255.255.255");
        if (gw.length() > 0) targets.add(gw.substring(0, gw.lastIndexOf('.') + 1) + "255");
        for (String t : targets) {
            ds.send(new DatagramPacket(pkt, pkt.length, InetAddress.getByName(t), 9));
            ds.send(new DatagramPacket(pkt, pkt.length, InetAddress.getByName(t), 7));
        }
        ds.close();
        showText("[ OK ] Magic packet sent to " + macText.toUpperCase(Locale.US)
                + "\nThe PC must have Wake-on-LAN enabled in its BIOS / network settings.");
        setInfo("[+] wake-on-lan sent");
    }

    // ------------------------------------------------------------------
    // INFO
    // ------------------------------------------------------------------
    private void netInfo() throws Exception {
        setInfo("> contacting the internet ...");
        List<String> out = new ArrayList<String>();
        WifiManager wm = wifi();
        WifiInfo wi = wm.getConnectionInfo();
        DhcpInfo dh = wm.getDhcpInfo();
        if (wi != null && wi.getNetworkId() != -1) {
            String ssid = wi.getSSID() == null ? "?" : wi.getSSID().replace("\"", "");
            StringBuilder w = new StringBuilder("[ WI-FI LINK ]\n");
            w.append("Network : ").append(ssid).append("\nRouter  : ").append(wi.getBSSID()).append("\n");
            w.append(String.format(Locale.US, "Speed   : %d Mbps\nSignal  : %d dBm (%s)  ~%s\nBand    : %d MHz  channel %d\n",
                    wi.getLinkSpeed(), wi.getRssi(), quality(wi.getRssi()),
                    dstr(dist(wi.getRssi(), wi.getFrequency() > 0 ? wi.getFrequency() : 2437)),
                    wi.getFrequency(), channel(wi.getFrequency())));
            w.append("My IP   : ").append(intToIp(wi.getIpAddress()));
            if (dh != null) {
                w.append("\nRouter  : ").append(intToIp(dh.gateway))
                        .append("\nMask    : ").append(intToIp(dh.netmask))
                        .append("\nDNS     : ").append(intToIp(dh.dns1))
                        .append("\nLease   : ").append(dh.leaseDuration / 60).append(" min");
            }
            out.add(w.toString());
        } else {
            out.add("[WARN] Not connected to Wi-Fi (mobile data may still work).");
        }
        out.add("[ PHONE ]\nWi-Fi 5 GHz supported: " + (wm.is5GHzBandSupported() ? "yes" : "no")
                + "\nModel: " + Build.MANUFACTURER + " " + Build.MODEL
                + "\nAndroid: " + Build.VERSION.RELEASE);
        setItems(new ArrayList<String>(out));

        StringBuilder id = new StringBuilder("[ PUBLIC IDENTITY ]\n");
        try {
            JSONObject o = new JSONObject(httpGet("https://ipinfo.io/json"));
            id.append("Public IP : ").append(o.optString("ip", "?")).append("\n");
            id.append("Provider  : ").append(o.optString("org", "?")).append("\n");
            id.append("Location  : ").append(o.optString("city", "?")).append(", ")
                    .append(o.optString("region", "?")).append(", ")
                    .append(o.optString("country", "?")).append("\n");
            id.append("Timezone  : ").append(o.optString("timezone", "?")).append("\n");
            id.append("(location is approximate, from your internet provider)");
        } catch (Exception e) {
            id.append("Could not reach the internet.");
        }
        out.add(id.toString());
        setItems(new ArrayList<String>(out));

        StringBuilder lat = new StringBuilder("[ LATENCY ]\n");
        lat.append("Google DNS 8.8.8.8 : ").append(tcpPing("8.8.8.8", 53)).append("\n");
        lat.append("Cloudflare 1.1.1.1 : ").append(tcpPing("1.1.1.1", 53)).append("\n");
        long t = System.nanoTime();
        String dns;
        try {
            InetAddress.getByName("www.google.com");
            dns = ((System.nanoTime() - t) / 1000000L) + " ms";
        } catch (Exception e) {
            dns = "failed";
        }
        lat.append("DNS google.com    : ").append(dns);
        out.add(lat.toString());
        setItems(out);
        setInfo("[+] info done");
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------
    private static boolean isRandom(String mac) {
        try {
            return (Integer.parseInt(mac.substring(1, 2), 16) & 2) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String cachedVendor(String mac) {
        if (mac == null || mac.length() < 8) return null;
        if (isRandom(mac)) return "Private MAC (modern phone)";
        return prefs.getString("v_" + mac.substring(0, 8), null);
    }

    private String fetchVendor(String mac) {
        String c = cachedVendor(mac);
        if (c != null) return c;
        String key = mac.substring(0, 8);
        String result = "unknown";
        try {
            HttpURLConnection h = (HttpURLConnection) new URL("https://api.macvendors.com/" + key).openConnection();
            h.setConnectTimeout(4000);
            h.setReadTimeout(4000);
            int code = h.getResponseCode();
            if (code == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(h.getInputStream()));
                String v = br.readLine();
                br.close();
                if (v != null && v.length() > 0) {
                    result = v;
                    prefs.edit().putString("v_" + key, v).apply();
                }
            } else if (code == 404) {
                result = "Unknown maker";
                prefs.edit().putString("v_" + key, result).apply();
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private String vendorOf(String mac) {
        String m = mac.toUpperCase(Locale.US).replace("-", ":");
        if (m.length() < 8) return "invalid MAC";
        return fetchVendor(m);
    }

    private static String tcpPing(String host, int port) {
        try {
            long t = System.nanoTime();
            Socket s = new Socket();
            s.connect(new InetSocketAddress(host, port), 2000);
            s.close();
            return ((System.nanoTime() - t) / 1000000L) + " ms";
        } catch (Exception e) {
            return "no reply";
        }
    }

    private static String httpGet(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setRequestProperty("User-Agent", "nethawk");
        BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()));
        StringBuilder sb = new StringBuilder();
        String l;
        while ((l = br.readLine()) != null) sb.append(l);
        br.close();
        return sb.toString();
    }

    private static int channel(int f) {
        if (f == 2484) return 14;
        if (f >= 2412 && f < 2484) return (f - 2412) / 5 + 1;
        if (f >= 5000 && f < 5900) return (f - 5000) / 5;
        return 0;
    }

    private static String width(int w) {
        switch (w) {
            case 0:
                return "20";
            case 1:
                return "40";
            case 2:
                return "80";
            case 3:
                return "160";
            case 4:
                return "80+80";
            default:
                return "?";
        }
    }

    private double dist(int rssi, int freq) {
        float ref = freq < 4900 ? prefs.getFloat("ref24", -42f) : prefs.getFloat("ref5", -48f);
        double n = 3.0;
        double d = Math.pow(10, (ref - rssi) / (10.0 * n));
        return Math.max(0.5, d);
    }

    private static String quality(int rssi) {
        if (rssi >= -55) return "excellent";
        if (rssi >= -67) return "good";
        if (rssi >= -77) return "fair";
        return "weak";
    }

    private static String security(String c) {
        if (c == null) c = "";
        StringBuilder s = new StringBuilder();
        if (c.contains("SAE") || c.contains("WPA3")) s.append("WPA3 ");
        if (c.contains("WPA2") || c.contains("RSN")) s.append("WPA2 ");
        else if (c.contains("WPA")) s.append("WPA (old) ");
        if (c.contains("WEP")) s.append("WEP (very weak!) ");
        if (c.contains("EAP")) s.append("Enterprise ");
        if (c.contains("WPS")) s.append("+WPS ");
        if (s.length() == 0) return "OPEN (no password!)";
        return s.toString().trim();
    }

    private static String intToIp(int ip) {
        return (ip & 0xFF) + "." + ((ip >> 8) & 0xFF) + "." + ((ip >> 16) & 0xFF) + "."
                + ((ip >> 24) & 0xFF);
    }
}
