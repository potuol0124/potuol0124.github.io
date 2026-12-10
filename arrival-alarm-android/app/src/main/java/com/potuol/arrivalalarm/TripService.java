package com.potuol.arrivalalarm;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 이동 중 GPS를 추적하고, 도착 반경에 들어오면 알람을 울리는 포그라운드 서비스. 화면이 꺼져 있어도 동작한다. */
public class TripService extends Service implements LocationListener {
    static final String ACTION_START = "start", ACTION_CANCEL = "cancel", ACTION_STOP_ALARM = "stopAlarm";
    static final String CH_TRIP = "trip", CH_ALARM = "arrival_alarm", CH_PRE = "pre_alert";
    static final int NOTI_ID = 7, PRE_ID = 8;

    interface Listener {
        void onTripUpdate(double lat, double lng, double remKm, double mins);
        void onArrived(String name, double estMin);
        void onTripEnded();
    }

    static volatile TripService instance;
    static volatile Listener listener;

    String name; double dLat, dLng, speedKmh, factor, estMin;
    int radius; String sound; float vol; boolean vib, pre, preDone, arrived;
    double lastLat = Double.NaN, lastLng, lastRem = -1, lastMins = -1;
    private LocationManager lm;
    private PowerManager.WakeLock wake;

    static String stateJson() {
        TripService s = instance;
        if (s == null) return "";
        try {
            JSONObject o = new JSONObject();
            o.put("name", s.name).put("lat", s.dLat).put("lng", s.dLng).put("radius", s.radius)
             .put("arrived", s.arrived).put("estMin", s.estMin);
            if (!Double.isNaN(s.lastLat)) o.put("meLat", s.lastLat).put("meLng", s.lastLng).put("rem", s.lastRem).put("mins", s.lastMins);
            return o.toString();
        } catch (Exception e) { return ""; }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (ACTION_CANCEL.equals(a)) { finish(); return START_NOT_STICKY; }
        if (ACTION_STOP_ALARM.equals(a)) { finish(); return START_NOT_STICKY; }
        if (!ACTION_START.equals(a)) { if (instance == null) stopSelf(); return START_NOT_STICKY; }

        createChannels(this);
        try {
            JSONObject o = new JSONObject(intent.getStringExtra("trip"));
            name = o.optString("name", "목적지");
            dLat = o.getDouble("lat"); dLng = o.getDouble("lng");
            radius = o.optInt("radius", 300);
            speedKmh = o.optDouble("speed", 19); factor = o.optDouble("factor", 1.3);
            sound = o.optString("sound", "bell"); vol = (float) o.optDouble("vol", 0.8);
            vib = o.optBoolean("vib", true); pre = o.optBoolean("pre", true);
            estMin = o.optDouble("estMin", 0);
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }
        preDone = false; arrived = false; lastLat = Double.NaN;
        instance = this;

        Notification n = tripNotification("위치를 확인하는 중…", null);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTI_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        else startForeground(NOTI_ID, n);

        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        try {
            lm.removeUpdates(this);
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER))
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0, this, Looper.getMainLooper());
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 4000, 0, this, Looper.getMainLooper());
            Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last == null) last = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (last != null && System.currentTimeMillis() - last.getTime() < 120000) onLocationChanged(last);
        } catch (SecurityException e) { finish(); }
        return START_REDELIVER_INTENT;
    }

    @Override public void onLocationChanged(Location loc) {
        if (arrived) return;
        // 정확도가 아주 나쁜 네트워크 위치는 GPS 위치가 있으면 무시
        if (!Double.isNaN(lastLat) && loc.hasAccuracy() && loc.getAccuracy() > 150 && !LocationManager.GPS_PROVIDER.equals(loc.getProvider())) return;
        float[] r = new float[1];
        Location.distanceBetween(loc.getLatitude(), loc.getLongitude(), dLat, dLng, r);
        double remKm = r[0] / 1000.0;
        double toEdge = Math.max(0, remKm - radius / 1000.0);
        double mins = toEdge * factor / speedKmh * 60.0;
        lastLat = loc.getLatitude(); lastLng = loc.getLongitude(); lastRem = remKm; lastMins = mins;

        if (r[0] <= radius) { arrive(); return; }

        if (pre && !preDone && mins <= 3) {
            preDone = true;
            AlarmPlayer.play(this, "chime", vol, false, true);
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.notify(PRE_ID, new Notification.Builder(this, CH_PRE).setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("곧 " + name + " 도착").setContentText("약 3분 남았어요. 내릴 준비하세요")
                    .setContentIntent(openApp(this)).setAutoCancel(true).build());
        }
        String eta = new SimpleDateFormat("a h:mm", Locale.KOREA).format(new Date(System.currentTimeMillis() + (long) (mins * 60000)));
        String left = remKm * factor < 1 ? Math.round(remKm * factor * 1000) + "m" : String.format(Locale.KOREA, "%.1fkm", remKm * factor);
        getSystemService(NotificationManager.class).notify(NOTI_ID,
                tripNotification(fmtMin(mins) + " 남음 · " + eta + " 도착", "남은 거리 " + left + " · 반경 " + radius + "m 안에 들어오면 알려요"));
        Listener l = listener;
        if (l != null) l.onTripUpdate(lastLat, lastLng, remKm, mins);
    }

    private void arrive() {
        arrived = true;
        try { lm.removeUpdates(this); } catch (Exception ignored) { }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "arrival:alarm");
        wake.acquire(10 * 60 * 1000L);
        AlarmPlayer.play(this, sound, vol, true, true);
        if (vib) AlarmPlayer.vibrate(this, true);

        Intent full = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("arrived", true);
        PendingIntent fullPi = PendingIntent.getActivity(this, 1, full, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stopPi = PendingIntent.getService(this, 2, new Intent(this, TripService.class).setAction(ACTION_STOP_ALARM), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH_ALARM).setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(name + "에 도착했어요").setContentText("알람을 끄려면 누르세요")
                .setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
                .setFullScreenIntent(fullPi, true).setContentIntent(fullPi)
                .addAction(new Notification.Action.Builder(null, "알람 끄기", stopPi).build()).build();
        getSystemService(NotificationManager.class).notify(NOTI_ID, n);
        Listener l = listener;
        if (l != null) l.onArrived(name, estMin);
    }

    /** 알람 끄기 또는 취소: 소리·진동·알림·위치 추적을 모두 멈춘다. */
    void finish() {
        AlarmPlayer.stopAll();
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
        if (wake != null && wake.isHeld()) wake.release();
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        getSystemService(NotificationManager.class).cancel(PRE_ID);
        stopSelf();
        Listener l = listener;
        if (l != null) l.onTripEnded();
    }

    @Override public void onDestroy() {
        if (instance == this) { AlarmPlayer.stopAll(); instance = null; }
        try { if (lm != null) lm.removeUpdates(this); } catch (Exception ignored) { }
        if (wake != null && wake.isHeld()) wake.release();
        super.onDestroy();
    }

    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onStatusChanged(String p, int s, android.os.Bundle b) { }

    private Notification tripNotification(String title, String text) {
        PendingIntent cancel = PendingIntent.getService(this, 3, new Intent(this, TripService.class).setAction(ACTION_CANCEL), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CH_TRIP).setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(name + " · " + title).setOngoing(true).setOnlyAlertOnce(true)
                .setContentIntent(openApp(this))
                .addAction(new Notification.Action.Builder(null, "알림 취소", cancel).build());
        if (text != null) b.setContentText(text);
        return b.build();
    }

    static PendingIntent openApp(Context c) {
        return PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
    }

    static String fmtMin(double m) {
        if (m < 1) return "1분 미만";
        if (m < 60) return Math.round(m) + "분";
        return (int) (m / 60) + "시간 " + Math.round(m % 60) + "분";
    }

    static void createChannels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel trip = new NotificationChannel(CH_TRIP, "이동 중 남은 시간", NotificationManager.IMPORTANCE_LOW);
        trip.setShowBadge(false);
        NotificationChannel alarm = new NotificationChannel(CH_ALARM, "도착 알람", NotificationManager.IMPORTANCE_HIGH);
        alarm.setSound(null, null); // 소리는 앱이 직접 알람 음량으로 재생
        alarm.enableVibration(false);
        alarm.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        NotificationChannel pre = new NotificationChannel(CH_PRE, "도착 3분 전 미리 알림", NotificationManager.IMPORTANCE_HIGH);
        pre.setSound(null, null);
        nm.createNotificationChannel(trip); nm.createNotificationChannel(alarm); nm.createNotificationChannel(pre);
    }

    static boolean hasLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
}
