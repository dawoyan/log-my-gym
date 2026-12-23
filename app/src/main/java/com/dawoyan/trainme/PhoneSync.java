package com.dawoyan.trainme;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.widget.TextView;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.AdvertisingOptions;
import com.google.android.gms.nearby.connection.ConnectionInfo;
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback;
import com.google.android.gms.nearby.connection.ConnectionResolution;
import com.google.android.gms.nearby.connection.ConnectionsClient;
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes;
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo;
import com.google.android.gms.nearby.connection.DiscoveryOptions;
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback;
import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadCallback;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.json.JSONObject;

/**
 * Sync two phones nearby (Bluetooth / Wi-Fi, no internet needed). Both open Sync, find each
 * other, each trainer taps Allow (the same code shows on both), they swap all data and both
 * end with the same, merged data.
 */
final class PhoneSync {
    static final String SERVICE = "com.dawoyan.trainme.sync";
    static final int REQ_PERMISSIONS = 52;
    final MainActivity a;
    PhoneSync(MainActivity a) { this.a = a; }

    ConnectionsClient client;
    TextView status;
    String endpoint, peerId = "", peerName = "";
    JSONObject mine, theirs;
    boolean sent, received, finished, running;
    long outgoingId;
    final HashMap<Long, Payload> incoming = new HashMap<>();
    AlertDialog asking;

    static String deviceId(Context c) {
        SharedPreferences p = c.getSharedPreferences("train", 0);
        String id = p.getString("sync_device_id", "");
        if (id.isEmpty()) { id = UUID.randomUUID().toString().substring(0, 8); p.edit().putString("sync_device_id", id).apply(); }
        return id;
    }
    static String name(Context c) { return (Build.MODEL == null ? "Phone" : Build.MODEL) + "|" + deviceId(c); }

    String[] needed() {
        ArrayList<String> out = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) { out.add(Manifest.permission.BLUETOOTH_SCAN); out.add(Manifest.permission.BLUETOOTH_ADVERTISE); out.add(Manifest.permission.BLUETOOTH_CONNECT); }
        if (Build.VERSION.SDK_INT >= 33) out.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        // Nearby discovery still checks location on many phones, whatever the Android version.
        out.add(Manifest.permission.ACCESS_FINE_LOCATION); out.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        ArrayList<String> missing = new ArrayList<>();
        for (String p : out) if (a.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        return missing.toArray(new String[0]);
    }

    void screen() {
        a.page(a.t("🔄 Sync phones", "🔄 Синхронизация телефонов"));
        a.backTo = () -> { stop(); a.settingsHub(); };
        a.text(a.t("Open this screen on both phones and keep them close. When they find each other, “Allow sync?” appears on each — check that the code is the same and tap Allow on both. Then both phones have all the data: clients, trainings, calendar, records, exercises, photos and settings.",
            "Откройте этот экран на обоих телефонах и держите их рядом. Когда они найдут друг друга, на каждом появится «Разрешить синхронизацию?» — проверьте, что код одинаковый, и нажмите «Разрешить» на обоих. После этого на обоих телефонах будут все данные: клиенты, тренировки, календарь, записи, упражнения, фото и настройки."));
        status = a.text("");
        status.setTextSize(18);
        status.setTypeface(null, 1);
        a.secondary(a.t("↻ Search again", "↻ Искать снова"), () -> { stop(); begin(); });
        a.text(a.t("Bluetooth and location should be on. No internet is needed. A copy of this phone's data is kept before every sync (Backup & sync → automatic copies).",
            "Bluetooth и геолокация должны быть включены. Интернет не нужен. Перед каждой синхронизацией сохраняется копия данных (Резервная копия → автоматические копии)."));
        a.back();
        begin();
    }

    void say(String en, String ru) { a.runOnUiThread(() -> { if (status != null) status.setText(a.t(en, ru)); }); }

    void begin() {
        android.location.LocationManager lm = (android.location.LocationManager) a.getSystemService(Context.LOCATION_SERVICE);
        if (lm != null && Build.VERSION.SDK_INT >= 28 && !lm.isLocationEnabled()) {
            say("⚠ Turn on Location (quick settings) — phones can't find each other without it, then tap Search again.", "⚠ Включите геолокацию (быстрые настройки) — без неё телефоны не найдут друг друга, затем нажмите «Искать снова».");
            try { a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)); } catch (Exception ignored) {}
            return;
        }
        String[] missing = needed();
        if (missing.length > 0) { say("Allow Nearby devices to sync…", "Разрешите доступ к устройствам поблизости…"); a.requestPermissions(missing, REQ_PERMISSIONS); return; }
        start();
    }

    void onPermission() {
        if (needed().length > 0) { say("⚠ Without the Nearby devices permission the phones can't find each other.", "⚠ Без разрешения «Устройства поблизости» телефоны не найдут друг друга."); return; }
        start();
    }

    void start() {
        sent = received = finished = false; theirs = null; mine = null; endpoint = null; incoming.clear();
        running = true;
        client = Nearby.getConnectionsClient(a);
        say("🔎 Searching for the other phone…\nOpen 🔄 Sync phones on it too.", "🔎 Ищем другой телефон…\nОткройте на нём 🔄 Синхронизация тоже.");
        client.startAdvertising(name(a), SERVICE, lifecycle, new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build())
            .addOnFailureListener(e -> say("⚠ Could not start: " + e.getMessage() + "\nTurn on Bluetooth and location.", "⚠ Не удалось начать: " + e.getMessage() + "\nВключите Bluetooth и геолокацию."));
        client.startDiscovery(SERVICE, discovery, new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build())
            .addOnFailureListener(e -> { String m = String.valueOf(e.getMessage());
                if (m.contains("LOCATION")) say("⚠ Location is off or not allowed. Turn on Location in the quick settings, allow it for Log My Gym, then tap Search again.", "⚠ Геолокация выключена или не разрешена. Включите её в быстрых настройках, разрешите для Log My Gym и нажмите «Искать снова».");
                else say("⚠ Could not search: " + m, "⚠ Не удалось искать: " + m); });
    }

    void stop() {
        running = false;
        if (asking != null) { asking.dismiss(); asking = null; }
        if (client == null) return;
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints();
        client = null;
    }

    static String model(String endpointName) { int i = endpointName.lastIndexOf('|'); return i > 0 ? endpointName.substring(0, i) : endpointName; }
    static String idOf(String endpointName) { int i = endpointName.lastIndexOf('|'); return i >= 0 ? endpointName.substring(i + 1) : endpointName; }

    final EndpointDiscoveryCallback discovery = new EndpointDiscoveryCallback() {
        @Override public void onEndpointFound(String id, DiscoveredEndpointInfo info) {
            if (client == null || endpoint != null) return;
            String other = idOf(info.getEndpointName());
            if (other.equals(deviceId(a))) return;
            say("📱 Found " + model(info.getEndpointName()) + " — connecting…", "📱 Найден " + model(info.getEndpointName()) + " — подключаемся…");
            // Only one side asks, so the two requests don't collide.
            if (deviceId(a).compareTo(other) < 0) client.requestConnection(name(a), id, lifecycle)
                .addOnFailureListener(e -> say("⚠ Could not connect — tap Search again", "⚠ Не удалось подключиться — нажмите «Искать снова»"));
        }
        @Override public void onEndpointLost(String id) {}
    };

    final ConnectionLifecycleCallback lifecycle = new ConnectionLifecycleCallback() {
        @Override public void onConnectionInitiated(String id, ConnectionInfo info) {
            if (client == null) return;
            peerName = model(info.getEndpointName()); peerId = idOf(info.getEndpointName());
            say("🤝 " + peerName + " wants to sync", "🤝 " + peerName + " хочет синхронизироваться");
            asking = new AlertDialog.Builder(a).setTitle(a.t("Allow sync?", "Разрешить синхронизацию?"))
                .setMessage(a.t("Sync all data with ", "Синхронизировать все данные с ") + peerName + "?\n\n" + a.t("Code: ", "Код: ") + info.getAuthenticationDigits()
                    + "\n" + a.t("It must be the same on the other phone. Tap Allow on both phones.", "Он должен совпадать на другом телефоне. Нажмите «Разрешить» на обоих."))
                .setCancelable(false)
                .setPositiveButton(a.t("Allow", "Разрешить"), (d, w) -> { asking = null; if (client != null) { client.acceptConnection(id, payloads); say("⏳ Waiting for the other phone to allow…", "⏳ Ждём разрешения на другом телефоне…"); } })
                .setNegativeButton(a.t("Deny", "Отклонить"), (d, w) -> { asking = null; if (client != null) client.rejectConnection(id); say("Sync declined", "Синхронизация отклонена"); })
                .show();
        }
        @Override public void onConnectionResult(String id, ConnectionResolution result) {
            if (client == null) return;
            if (result.getStatus().getStatusCode() == ConnectionsStatusCodes.STATUS_OK) {
                endpoint = id;
                client.stopAdvertising(); client.stopDiscovery();
                say("🔗 Connected to " + peerName + " — sending data…", "🔗 Подключено к " + peerName + " — отправляем данные…");
                sendMine(id);
            } else if (result.getStatus().getStatusCode() == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) {
                say("✕ Not allowed on " + peerName, "✕ Не разрешено на " + peerName);
            } else say("⚠ Connection failed — tap Search again", "⚠ Ошибка подключения — нажмите «Искать снова»");
        }
        @Override public void onDisconnected(String id) {
            if (!finished && running) say("⚠ Disconnected before the sync finished — tap Search again", "⚠ Связь прервалась до конца синхронизации — нажмите «Искать снова»");
        }
    };

    void sendMine(String id) {
        new Thread(() -> {
            try {
                JSONObject data = Backup.build(a, true);
                data.put("device", deviceId(a));
                mine = data;
                File dir = new File(a.getCacheDir(), "sync"); dir.mkdirs();
                File f = new File(dir, "outgoing.lmg");
                try (FileOutputStream out = new FileOutputStream(f)) { Backup.write(data, out); }
                Payload p = Payload.fromFile(f);
                outgoingId = p.getId();
                a.runOnUiThread(() -> { if (client != null) client.sendPayload(id, p); });
            } catch (Exception e) { say("⚠ Could not prepare data", "⚠ Не удалось подготовить данные"); }
        }).start();
    }

    final PayloadCallback payloads = new PayloadCallback() {
        @Override public void onPayloadReceived(String id, Payload payload) { if (payload.getType() == Payload.Type.FILE) incoming.put(payload.getId(), payload); }
        @Override public void onPayloadTransferUpdate(String id, PayloadTransferUpdate u) {
            if (u.getStatus() == PayloadTransferUpdate.Status.FAILURE || u.getStatus() == PayloadTransferUpdate.Status.CANCELED) { say("⚠ Transfer failed — tap Search again", "⚠ Передача не удалась — нажмите «Искать снова»"); return; }
            if (u.getStatus() == PayloadTransferUpdate.Status.IN_PROGRESS && u.getTotalBytes() > 0) {
                long pct = u.getBytesTransferred() * 100 / u.getTotalBytes();
                if (incoming.containsKey(u.getPayloadId())) say("⬇ Receiving " + pct + "%", "⬇ Получаем " + pct + "%");
                return;
            }
            if (u.getStatus() != PayloadTransferUpdate.Status.SUCCESS) return;
            Payload p = incoming.remove(u.getPayloadId());
            if (p != null) {
                try {
                    ParcelFileDescriptor pfd = p.asFile().asParcelFileDescriptor();
                    theirs = Backup.readFile(new ParcelFileDescriptor.AutoCloseInputStream(pfd));
                    received = true;
                } catch (Exception e) { say("⚠ The other phone's data could not be read", "⚠ Не удалось прочитать данные другого телефона"); return; }
            } else if (u.getPayloadId() == outgoingId) sent = true;
            if (sent && received) finish();
            else if (received) say("⏳ Received — finishing sending…", "⏳ Получено — заканчиваем отправку…");
            else if (sent) say("⏳ Sent — receiving from " + peerName + "…", "⏳ Отправлено — получаем с " + peerName + "…");
        }
    };

    void finish() {
        if (finished) return;
        finished = true;
        say("🔄 Merging…", "🔄 Объединяем…");
        new Thread(() -> {
            try {
                int got = apply(a, mine, theirs);
                a.runOnUiThread(() -> {
                    String other = peerName;
                    stop();
                    new AlertDialog.Builder(a).setTitle(a.t("✓ Synced", "✓ Синхронизировано"))
                        .setMessage(a.t("This phone and ", "Этот телефон и ") + other + a.t(" now have the same data.\n", " теперь содержат одинаковые данные.\n") + a.t("Updated here: ", "Обновлено здесь: ") + got)
                        .setPositiveButton("OK", (d, w) -> a.reloadAll()).setOnCancelListener(d -> a.reloadAll()).show();
                });
            } catch (Exception e) { finished = false; say("⚠ Merge failed: " + e.getMessage(), "⚠ Ошибка объединения: " + e.getMessage()); }
        }).start();
    }

    static File baseFile(Context c, String peer) { File d = new File(c.getFilesDir(), "sync"); d.mkdirs(); return new File(d, "base-" + peer.replaceAll("[^A-Za-z0-9-]", "") + ".lmg"); }

    /** Merges both phones' data (same result on both), writes it here, keeps it as the next base. */
    static int apply(Context c, JSONObject mine, JSONObject theirs) throws Exception {
        String me = mine.optString("device"), peer = theirs.optString("device");
        boolean meFirst = me.compareTo(peer) < 0;
        JSONObject base = null;
        File bf = baseFile(c, peer);
        if (bf.isFile()) try (FileInputStream in = new FileInputStream(bf)) { base = new JSONObject(new String(Backup.read(new GZIPInputStream(in)), "UTF-8")); } catch (Exception ignored) {}
        JSONObject pm = mine.getJSONObject("prefs"), pt = theirs.getJSONObject("prefs");
        JSONObject merged = meFirst ? SyncMerge.merge(pm, pt, base) : SyncMerge.merge(pt, pm, base);
        int got = SyncMerge.changes(pm, merged);
        Backup.safetyCopy(c);
        // Write the merged settings, keeping this phone's own keys.
        java.util.HashSet<String> names = new java.util.HashSet<>(java.util.Arrays.asList(Backup.prefNames(c)));
        for (Iterator<String> it = merged.keys(); it.hasNext(); ) names.add(it.next());
        for (String name : names) {
            SharedPreferences sp = c.getSharedPreferences(name, 0);
            SharedPreferences.Editor ed = sp.edit();
            for (Map.Entry<String, ?> e : sp.getAll().entrySet()) if (!SyncMerge.local(e.getKey())) ed.remove(e.getKey());
            JSONObject file = merged.optJSONObject(name);
            if (file != null) for (Iterator<String> k = file.keys(); k.hasNext(); ) { String key = k.next(); Backup.put(ed, key, file.getJSONObject(key)); }
            ed.commit();
        }
        Backup.writeFiles(c, theirs, false);
        try (FileOutputStream out = new FileOutputStream(bf); GZIPOutputStream z = new GZIPOutputStream(out)) { z.write(merged.toString().getBytes("UTF-8")); }
        Backup.reschedule(c);
        return got;
    }
}
