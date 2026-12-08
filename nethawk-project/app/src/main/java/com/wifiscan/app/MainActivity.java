package com.wifiscan.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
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
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.DhcpInfo;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {

    interface Task {
        void run() throws Exception;
    }

    interface Callback {
        void got(String s);
    }

    private static final int RADAR = 1, DEVICES = 2, HUNT = 3, SPEED = 4, AUDIT = 5, TOOLS = 6, INFO = 7;
    private static final String[] TAB_NAMES = {"", "RADAR", "DEVICES", "HUNT", "SPEED", "AUDIT", "TOOLS", "INFO"};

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
            ">> TRACEROUTE\nSee every hop between you and a server",
            ">> DNS LOOKUP\nFind the IP addresses of a website",
            ">> PORT SCAN\nCheck common ports of any host you own",
            ">> WAKE-ON-LAN\nTurn on a PC by its MAC address",
            ">> MAC LOOKUP\nFind the maker of any MAC address",
            ">> OPEN ROUTER PAGE\nOpen your router settings in the browser"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private Button[] tabs = new Button[8];
    private TextView info;
    private ProgressBar bar;
    private FrameLayout visual;
    private RadarView radar;
    private ChannelView channels;
    private GraphView graph;
    private ListView listView;
    private ArrayAdapter<String> adapter;

    private volatile int mode = 0;
    private volatile boolean busy = false;
    private volatile boolean hunting = false;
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
        for (int m = 5; m <= 7; m++) {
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
        visual.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (mode == RADAR) {
                    showChannels = !showChannels;
                    applyVisual();
                }
            }
        });
        root.addView(visual, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) Hx.dp(this, 190)));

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
                if (mode == DEVICES && !busy) showDeviceMenu(pos);
                else if (mode == TOOLS && !busy) runTool(pos);
            }
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        for (int m = 1; m <= 7; m++) styleTab(tabs[m], false);
        typeBanner("root@nethawk:~# ./start\n"
                + "[+] RADAR  DEVICES  HUNT  SPEED  AUDIT  TOOLS  INFO\n"
                + "[+] tap a tab to begin\n"
                + "[!] use only on networks you own or may test\n");
    }

    private LinearLayout.LayoutParams tabParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        int m = (int) Hx.dp(this, 2);
        lp.setMargins(m, m, m, m);
        return lp;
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
        for (int i = 1; i <= 7; i++) styleTab(tabs[i], i == m);
        applyVisual();
        setItems(new ArrayList<String>());
    }

    private void applyVisual() {
        boolean vis = mode == RADAR || mode == HUNT || mode == SPEED;
        visual.setVisibility(vis ? View.VISIBLE : View.GONE);
        radar.setVisibility(mode == RADAR && !showChannels ? View.VISIBLE : View.GONE);
        channels.setVisibility(mode == RADAR && showChannels ? View.VISIBLE : View.GONE);
        graph.setVisibility(mode == HUNT || mode == SPEED ? View.VISIBLE : View.GONE);
    }

    private boolean needPerm() {
        return Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED;
    }

    private void onTab(int m) {
        if (hunting) {
            hunting = false;
            setInfo("> hunt stopped");
            return;
        }
        if (busy) {
            setInfo("> still working, one moment...");
            return;
        }
        if (needPerm()) {
            pending = m;
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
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
        if (busy) {
            setInfo("> still working, one moment...");
            return;
        }
        busy = true;
        busyUi(true);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    t.run();
                } catch (Exception e) {
                    setInfo("[FAIL] " + e);
                } finally {
                    busy = false;
                    busyUi(false);
                }
            }
        }).start();
    }

    private void busyUi(final boolean on) {
        ui.post(new Runnable() {
            @Override
            public void run() {
                bar.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            }
        });
    }

    private void setInfo(final String s) {
        typing = false;
        ui.post(new Runnable() {
            @Override
            public void run() {
                info.setText(s);
            }
        });
    }

    private void setItems(final List<String> items) {
        ui.post(new Runnable() {
            @Override
            public void run() {
                adapter.clear();
                adapter.addAll(items);
                adapter.notifyDataSetChanged();
            }
        });
    }

    private void showText(String s) {
        setItems(new ArrayList<String>(Arrays.asList(s)));
    }

    private void showDialog(final String title, final String msg) {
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
        List<ScanResult> res = scanWifi(6);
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
            String details = String.format(Locale.US, "%d dBm (%s)  ~%.0f m  ch %d  %s  %s MHz",
                    s.level, quality(s.level), bl.dist, ch, g24 ? "2.4GHz" : "5GHz", width(s.channelWidth));
            String bssid = s.BSSID == null ? "" : s.BSSID.toUpperCase(Locale.US);
            String ven = "";
            if (bssid.length() >= 8 && !isRandom(bssid)) {
                String cv = cachedVendor(bssid);
                if (cv != null) ven = cv;
            }
            nets.add(new String[]{name + (me ? "   <== YOU ARE HERE" : ""), bssid, details, sec, ven});
        }
        int best = bestChannel(cn);
        final String header = "[+] Networks: " + nets.size() + "   open: " + open
                + "   2.4GHz: " + n24 + "   5GHz: " + n5
                + "\n[+] best 2.4GHz channel for your router: " + best
                + "\n[+] tap the radar to switch to the channel graph";
        radar.setBlips(blips);
        channels.setData(cn, best);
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
        h.append(String.format(Locale.US, "[+] signal %d dBm (%s)  ch %d  %d Mbps  ~%.1f m\n",
                rssi, quality(rssi), channel(freq), wi.getLinkSpeed(), dist(rssi, freq)));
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
        }
        ed.putBoolean("baseline", true);
        ed.apply();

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
        setItems(out);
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
    private void hunt() throws Exception {
        WifiManager wm = wifi();
        hunting = true;
        ToneGenerator tg = null;
        try {
            tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
        } catch (Exception ignored) {
        }
        setItems(new ArrayList<String>(Arrays.asList(
                "[+] HOW TO HUNT\nWalk slowly around. The bar and graph go UP when you get closer to the router, and the beeps get faster. Turn the media volume up. Press any tab to stop.")));
        final List<Float> hist = new ArrayList<Float>();
        double smooth = Double.NaN;
        double prev = Double.NaN;
        long lastBeep = 0L;
        long lastText = 0L;
        while (hunting) {
            WifiInfo wi = wm.getConnectionInfo();
            if (wi == null || wi.getNetworkId() == -1) {
                setInfo("[FAIL] Not connected to Wi-Fi. Connect first.");
                break;
            }
            int rssi = wi.getRssi();
            int freq = wi.getFrequency() > 0 ? wi.getFrequency() : 2437;
            smooth = Double.isNaN(smooth) ? rssi : smooth * 0.6 + rssi * 0.4;
            long now = System.currentTimeMillis();
            int clamp = (int) Math.max(-95, Math.min(-30, smooth));
            long interval = 150L + (long) ((-clamp - 30) / 65.0 * 1350.0);
            if (tg != null && now - lastBeep >= interval) {
                lastBeep = now;
                try {
                    tg.startTone(ToneGenerator.TONE_PROP_BEEP, 60);
                } catch (Exception ignored) {
                }
            }
            if (now - lastText >= 500L) {
                lastText = now;
                int n = (int) Math.max(0, Math.min(30, (smooth + 100) / 2));
                StringBuilder bars = new StringBuilder("[");
                for (int i = 0; i < 30; i++) bars.append(i < n ? '#' : '-');
                bars.append("]");
                String trend = "...";
                if (!Double.isNaN(prev)) {
                    if (smooth - prev > 1.0) trend = "WARMER  (getting closer)";
                    else if (prev - smooth > 1.0) trend = "COLDER  (moving away)";
                    else trend = "steady";
                }
                prev = smooth;
                String ssid = wi.getSSID() == null ? "?" : wi.getSSID().replace("\"", "");
                setInfo(String.format(Locale.US,
                        "> ROUTER HUNTER\nTarget: %s\nSignal: %d dBm   about %.1f m\n%s\nTrend : %s",
                        ssid, rssi, dist(rssi, freq), bars, trend));
                hist.add(Float.valueOf((float) smooth));
                if (hist.size() > 70) hist.remove(0);
                float[] arr = new float[hist.size()];
                for (int i = 0; i < arr.length; i++) arr[i] = hist.get(i).floatValue();
                graph.setData(arr, -100f, -20f, "SIGNAL STRENGTH", "dBm");
            }
            Thread.sleep(120);
        }
        hunting = false;
        if (tg != null) tg.release();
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
        graph.setData(new float[0], 0f, 100f, "SPEED TEST", "Mbps");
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
                    graph.setData(toArray(samples), 0f, (float) (peak * 1.25), "DOWNLOAD", "Mbps");
                    setInfo(String.format(Locale.US, "> DOWNLOAD  %.1f Mbps\n%s\nping %d ms",
                            mbps, meter(mbps / Math.max(peak, 1), 30), min));
                }
                if (now - start > 8000000000L) break;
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
                        graph.setData(toArray(usamples), 0f, (float) (upeak * 1.25), "UPLOAD", "Mbps");
                        setInfo(String.format(Locale.US, "> UPLOAD  %.1f Mbps\n%s",
                                mbps, meter(mbps / Math.max(upeak, 1), 30)));
                    }
                    if (now - start > 7000000000L) break;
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
            graph.setData(toArray(samples), 0f, (float) (peak * 1.25), "DOWNLOAD", "Mbps");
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
                title = "Trace route to?";
                def = "google.com";
                break;
            case 2:
                title = "Look up which website?";
                def = "google.com";
                break;
            case 3:
                title = "Scan ports of which host?";
                def = gatewayIp();
                break;
            case 4:
                title = "MAC address to wake (AA:BB:CC:DD:EE:FF)";
                def = "";
                break;
            case 5:
                title = "MAC address to look up";
                def = "";
                break;
            default:
                String gw = gatewayIp();
                if (gw.length() == 0) {
                    setInfo("[FAIL] Connect to Wi-Fi first.");
                } else {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("http://" + gw)));
                }
                return;
        }
        prompt(title, def, new Callback() {
            @Override
            public void got(String s) {
                if (s.length() > 0) runToolArg(idx, s);
            }
        });
    }

    private void runToolArg(final int idx, final String arg) {
        exec(new Task() {
            @Override
            public void run() throws Exception {
                if (idx == 0) {
                    setInfo("> ping " + arg);
                    showText("running ...");
                    showText(pingText(arg));
                    setInfo("[+] ping finished");
                } else if (idx == 1) {
                    traceroute(arg);
                } else if (idx == 2) {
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
                } else if (idx == 3) {
                    setInfo("> scanning ports of " + arg + " ...");
                    showText(portScanText(arg));
                    setInfo("[+] port scan finished");
                } else if (idx == 4) {
                    wake(arg);
                } else {
                    String v = isRandom(arg) ? "Private/random MAC (no maker)" : vendorOf(arg);
                    showText("[ OK ] " + arg.toUpperCase(Locale.US) + "\nMaker: " + v);
                    setInfo("[+] lookup finished");
                }
            }
        });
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
            w.append(String.format(Locale.US, "Speed   : %d Mbps\nSignal  : %d dBm (%s)  ~%.1f m\nBand    : %d MHz  channel %d\n",
                    wi.getLinkSpeed(), wi.getRssi(), quality(wi.getRssi()),
                    dist(wi.getRssi(), wi.getFrequency() > 0 ? wi.getFrequency() : 2437),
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

    private static double dist(int rssi, int freq) {
        return Math.pow(10, (27.55 - 20 * Math.log10(freq) + Math.abs(rssi)) / 20.0);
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
