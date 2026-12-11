package com.wifiscan.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;

import java.io.BufferedReader;
import java.io.FileReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Locale;

public class GuardService extends Service {
    private static final String CH_QUIET = "guard_quiet";
    private static final String CH_ALERT = "guard_alert";
    private volatile boolean running = false;
    private Thread worker;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!running) {
            running = true;
            startForeground(1, ongoing());
            worker = new Thread(new Runnable() {
                @Override
                public void run() {
                    loop();
                }
            });
            worker.setDaemon(true);
            worker.start();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.interrupt();
        stopForeground(true);
        super.onDestroy();
    }

    private Notification.Builder builder(boolean quiet) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            String id = quiet ? CH_QUIET : CH_ALERT;
            NotificationChannel ch = new NotificationChannel(id,
                    quiet ? "Guard running" : "New device alerts",
                    quiet ? NotificationManager.IMPORTANCE_LOW : NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
            return new Notification.Builder(this, id);
        }
        return new Notification.Builder(this);
    }

    private PendingIntent openApp() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int fl = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) fl |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(this, 0, i, fl);
    }

    private Notification ongoing() {
        return builder(true)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("NetHawk guard is on")
                .setContentText("Watching your Wi-Fi for new devices")
                .setContentIntent(openApp())
                .setOngoing(true)
                .build();
    }

    private void alert(String mac, String ip) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification n = builder(false)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("New device on your Wi-Fi")
                .setContentText(ip + "   " + mac)
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .build();
        nm.notify(100 + (mac.hashCode() & 0x7fffff), n);
    }

    private void loop() {
        SharedPreferences p = getSharedPreferences("hawk", MODE_PRIVATE);
        try {
            Thread.sleep(15000L);
        } catch (InterruptedException e) {
            return;
        }
        while (running) {
            try {
                check(p);
            } catch (Exception ignored) {
            }
            int min = Math.max(1, p.getInt("guard_min", 2));
            try {
                Thread.sleep(min * 60000L);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void check(SharedPreferences p) throws Exception {
        if (!p.getBoolean("baseline", false)) return;
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        WifiInfo wi = wm.getConnectionInfo();
        if (wi == null || wi.getIpAddress() == 0) return;
        int ipi = wi.getIpAddress();
        String me = (ipi & 0xFF) + "." + ((ipi >> 8) & 0xFF) + "." + ((ipi >> 16) & 0xFF) + "."
                + ((ipi >> 24) & 0xFF);
        String base = me.substring(0, me.lastIndexOf('.') + 1);
        DatagramSocket ds = new DatagramSocket();
        byte[] d = new byte[]{0};
        for (int i = 1; i <= 254; i++) {
            try {
                ds.send(new DatagramPacket(d, 1, InetAddress.getByName(base + i), 9));
            } catch (Exception ignored) {
            }
        }
        ds.close();
        Thread.sleep(2000L);
        BufferedReader r = new BufferedReader(new FileReader("/proc/net/arp"));
        r.readLine();
        String line;
        while ((line = r.readLine()) != null) {
            String[] x = line.trim().split("\\s+");
            if (x.length < 4) continue;
            String ip = x[0];
            String flags = x[2];
            String mac = x[3].toUpperCase(Locale.US);
            if (!ip.startsWith(base) || "0x0".equals(flags) || mac.equals("00:00:00:00:00:00")
                    || ip.equals(me)) continue;
            if (!p.contains("f_" + mac) && !p.contains("al_" + mac)) {
                p.edit().putLong("al_" + mac, System.currentTimeMillis()).apply();
                alert(mac, ip);
            }
        }
        r.close();
    }
}
