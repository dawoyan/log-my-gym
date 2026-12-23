package com.dawoyan.trainme;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.widget.EditText;
import android.widget.Switch;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The trainer's gym (working place): a point and a radius. Training reminders use it — at the
 * gym only 15 min before; away from it also 2 h and 1 h before, loud, so there is time to come
 * or call the client.
 */
final class GymPlace {
    static final int REQ_LOCATION = 50, REQ_BACKGROUND = 51;
    final MainActivity a;
    GymPlace(MainActivity a) { this.a = a; }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("train", 0); }
    static boolean isSet(Context c) { return prefs(c).getBoolean("gym_set", false); }
    static double lat(Context c) { return Double.longBitsToDouble(prefs(c).getLong("gym_lat", 0)); }
    static double lon(Context c) { return Double.longBitsToDouble(prefs(c).getLong("gym_lon", 0)); }
    static int radius(Context c) { return prefs(c).getInt("gym_radius", 100); }

    static boolean hasLocation(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }
    static boolean hasBackground(Context c) {
        return Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Freshest location the phone can give within ~15 s (null if none). Calls back on the main thread. */
    static void current(Context c, Consumer<Location> done) { current(c, 15000, done); }
    static void current(Context c, long timeoutMs, Consumer<Location> done) {
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null || !hasLocation(c)) { done.accept(null); return; }
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {}
        final Location last = best;
        if (last != null && System.currentTimeMillis() - last.getTime() < 120000) { done.accept(last); return; }
        if (Build.VERSION.SDK_INT >= 30) {
            String provider = Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled("fused") ? "fused"
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            android.os.CancellationSignal cancel = new android.os.CancellationSignal();
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            final boolean[] answered = {false};
            Runnable timeout = () -> { if (!answered[0]) { answered[0] = true; cancel.cancel(); done.accept(last); } };
            h.postDelayed(timeout, timeoutMs);
            try {
                lm.getCurrentLocation(provider, cancel, c.getMainExecutor(), l -> { if (answered[0]) return; answered[0] = true; h.removeCallbacks(timeout); done.accept(l != null ? l : last); });
            } catch (Exception e) { h.removeCallbacks(timeout); if (!answered[0]) { answered[0] = true; done.accept(last); } }
        } else done.accept(last);
    }

    /** Metres from the gym, or -1 if unknown. */
    static float distance(Context c, Location l) {
        if (l == null || !isSet(c)) return -1;
        float[] out = new float[1];
        Location.distanceBetween(l.getLatitude(), l.getLongitude(), lat(c), lon(c), out);
        return out[0];
    }

    static void save(Context c, double lat, double lon, String label) {
        prefs(c).edit().putBoolean("gym_set", true).putLong("gym_lat", Double.doubleToLongBits(lat)).putLong("gym_lon", Double.doubleToLongBits(lon)).putString("gym_label", label).apply();
        TrainerCalendar.restore(c);
    }

    // ---- loud reminder channel ----

    static String urgentChannel(Context c) {
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("appointments_away", "Trainings — not at the gym", NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 600, 300, 600, 300, 900});
        ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        m.createNotificationChannel(ch);
        return "appointments_away";
    }

    // ---- morning plan of the day ----

    static PendingIntent morningIntent(Context c) {
        Intent i = new Intent(c, AppointmentReceiver.class).setAction("com.dawoyan.trainme.MORNING").setData(Uri.parse("gym-appointment://morning"));
        return PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static boolean morningOn(Context c) { return prefs(c).getBoolean("morning_on", true); }
    static int morningMinute(Context c) { return prefs(c).getInt("morning_minute", 7 * 60 + 30); }

    /** Next morning summary alarm (today if the time is still ahead). */
    static void scheduleMorning(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = morningIntent(c);
        am.cancel(p);
        if (!morningOn(c)) return;
        java.util.Calendar t = java.util.Calendar.getInstance();
        t.set(java.util.Calendar.HOUR_OF_DAY, morningMinute(c) / 60); t.set(java.util.Calendar.MINUTE, morningMinute(c) % 60); t.set(java.util.Calendar.SECOND, 0); t.set(java.util.Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis() + 1000) t.add(java.util.Calendar.DAY_OF_MONTH, 1);
        TrainerCalendar.setAlarm(c, t.getTimeInMillis(), p);
    }

    /** Is [day] a working day? (Every day when working hours are off.) */
    static boolean workingDay(Context c, java.util.Calendar day) {
        SharedPreferences m = prefs(c);
        if (!m.getBoolean("working_enabled", false)) return true;
        int d = day.get(java.util.Calendar.DAY_OF_WEEK);
        return m.getBoolean("working_day_" + d, d >= 2 && d <= 6);
    }

    // ---- settings screen ----

    void screen() {
        a.page(a.t("Gym location & reminders", "Место работы и напоминания"));
        a.backTo = a::settingsHub;
        a.text(a.t("Set your gym. At the gym a training reminds you 15 minutes before. Away from it you are also reminded 2 hours and 1 hour before — loud, with a Call button — so you can get there or call the client.",
            "Укажите свой зал. В зале напоминание приходит за 15 минут. Вне зала — ещё за 2 часа и за 1 час, громко и с кнопкой «Позвонить», чтобы успеть приехать или позвонить клиенту."));
        if (isSet(a)) {
            String label = prefs(a).getString("gym_label", "");
            a.text("📍 " + (label.isEmpty() ? String.format(Locale.US, "%.5f, %.5f", lat(a), lon(a)) : label) + a.t("\nRadius: ", "\nРадиус: ") + radius(a) + a.t(" m", " м"));
        } else a.text(a.t("📍 Not set yet.", "📍 Пока не указано."));
        a.button(a.t("📍 I'm at the gym now — use this place", "📍 Я сейчас в зале — использовать это место"), this::useHere);
        a.secondary(a.t("🔎 Enter the gym address…", "🔎 Ввести адрес зала…"), this::enterAddress);
        a.secondary(a.t("↔ Radius: ", "↔ Радиус: ") + radius(a) + a.t(" m", " м"), this::editRadius);
        if (isSet(a)) {
            a.secondary(a.t("🧭 Am I at the gym now?", "🧭 Я сейчас в зале?"), () -> { a.toast(a.t("Checking location…", "Определяем местоположение…")); current(a, l -> {
                float d = distance(a, l);
                a.toast(d < 0 ? a.t("Location unknown", "Местоположение неизвестно") : d <= radius(a) ? a.t("At the gym (", "В зале (") + Math.round(d) + a.t(" m)", " м)") : a.t("Away: ", "Вне зала: ") + (d >= 1000 ? String.format(Locale.US, "%.1f km", d / 1000) : Math.round(d) + " m"));
            }); });
            if (!hasBackground(a)) {
                a.text(a.t("⚠ For reminders while the app is closed, allow location \"All the time\".", "⚠ Чтобы напоминания работали при закрытом приложении, разрешите доступ к местоположению «Всегда»."));
                a.secondary(a.t("Allow location all the time…", "Разрешить местоположение всегда…"), this::askBackground);
            }
            a.secondary(a.t("✕ Forget the gym location", "✕ Удалить место зала"), () -> { prefs(a).edit().putBoolean("gym_set", false).apply(); TrainerCalendar.restore(a); screen(); });
        }
        a.text(a.t("MORNING PLAN", "ПЛАН НА УТРО"));
        Switch morning = new Switch(a);
        morning.setText(a.t("Each working day, show the day's trainings in the morning", "В каждый рабочий день утром показывать тренировки дня"));
        morning.setChecked(morningOn(a));
        morning.setTextSize(16);
        a.root.addView(morning);
        morning.setOnCheckedChangeListener((v, on) -> { prefs(a).edit().putBoolean("morning_on", on).apply(); scheduleMorning(a); });
        a.secondary(a.t("⏰ Morning time: ", "⏰ Время утром: ") + WorkingHours.format(morningMinute(a)), () -> new android.app.TimePickerDialog(a, (p, h, m) -> {
            prefs(a).edit().putInt("morning_minute", h * 60 + m).apply(); scheduleMorning(a); screen();
        }, morningMinute(a) / 60, morningMinute(a) % 60, true).show());
        a.secondary(a.t("Show today's plan now", "Показать план на сегодня"), () -> AppointmentReceiver.morning(a, true));
        a.back();
    }

    Runnable afterPermission;

    void useHere() {
        if (!hasLocation(a)) {
            afterPermission = this::useHere;
            a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }
        a.toast(a.t("Finding your location…", "Определяем местоположение…"));
        current(a, l -> {
            if (l == null) { a.toast(a.t("Location not available — turn on location and try again", "Местоположение недоступно — включите геолокацию и попробуйте снова")); return; }
            save(a, l.getLatitude(), l.getLongitude(), "");
            a.toast(a.t("Gym location saved", "Место зала сохранено"));
            new Thread(() -> { String label = addressOf(l.getLatitude(), l.getLongitude()); if (!label.isEmpty()) { prefs(a).edit().putString("gym_label", label).apply(); } }).start();
            if (!hasBackground(a)) askBackground(); else screen();
        });
    }

    String addressOf(double lat, double lon) {
        try {
            List<Address> list = new Geocoder(a, Locale.getDefault()).getFromLocation(lat, lon, 1);
            if (list != null && !list.isEmpty() && list.get(0).getAddressLine(0) != null) return list.get(0).getAddressLine(0);
        } catch (Exception ignored) {}
        return "";
    }

    void enterAddress() {
        EditText input = new EditText(a);
        input.setHint(a.t("Street, number, city — or 40.18, 44.51 — or a Google Maps link", "Улица, дом, город — или 40.18, 44.51 — или ссылка Google Maps"));
        input.setText(prefs(a).getString("gym_label", ""));
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(input, new android.widget.LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a).setTitle(a.t("Gym address", "Адрес зала")).setView(box)
            .setPositiveButton(a.t("Find", "Найти"), (d, w) -> {
                String text = input.getText().toString().trim();
                if (text.isEmpty()) return;
                new Thread(() -> {
                    Address found = null;
                    double[] point = coordinates(text);
                    if (point != null) { found = new Address(Locale.getDefault()); found.setLatitude(point[0]); found.setLongitude(point[1]); found.setAddressLine(0, addressOf(point[0], point[1])); }
                    else try { List<Address> list = new Geocoder(a, Locale.getDefault()).getFromLocationName(text, 1); if (list != null && !list.isEmpty()) found = list.get(0); } catch (Exception ignored) {}
                    final Address f = found;
                    a.runOnUiThread(() -> {
                        if (f == null) { a.toast(a.t("Address not found — try coordinates like 40.18, 44.51 or paste a Google Maps link", "Адрес не найден — введите координаты, например 40.18, 44.51, или вставьте ссылку Google Maps")); return; }
                        save(a, f.getLatitude(), f.getLongitude(), f.getAddressLine(0) != null ? f.getAddressLine(0) : text);
                        a.toast(a.t("Gym location saved", "Место зала сохранено"));
                        if (!hasLocation(a)) { afterPermission = this::screen; a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION); }
                        else if (!hasBackground(a)) askBackground(); else screen();
                    });
                }).start();
            })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }

    /** "40.18, 44.51", or a maps link with @lat,lon / q=lat,lon / ll=lat,lon. */
    static double[] coordinates(String text) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(-?\\d{1,2}\\.\\d+)\\s*,\\s*(-?\\d{1,3}\\.\\d+)").matcher(text);
        if (!m.find()) return null;
        double lat = Double.parseDouble(m.group(1)), lon = Double.parseDouble(m.group(2));
        return Math.abs(lat) <= 90 && Math.abs(lon) <= 180 ? new double[]{lat, lon} : null;
    }

    void editRadius() {
        EditText input = new EditText(a);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(Integer.toString(radius(a)));
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(input, new android.widget.LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a).setTitle(a.t("Radius in metres", "Радиус в метрах")).setView(box)
            .setPositiveButton(a.t("Save", "Сохранить"), (d, w) -> {
                try { int r = Integer.parseInt(input.getText().toString().trim()); if (r < 20 || r > 5000) throw new Exception(); prefs(a).edit().putInt("gym_radius", r).apply(); screen(); }
                catch (Exception e) { a.toast(a.t("Enter 20–5000 m", "Введите 20–5000 м")); }
            }).setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }

    void askBackground() {
        if (Build.VERSION.SDK_INT < 29 || hasBackground(a)) { screen(); return; }
        new AlertDialog.Builder(a).setTitle(a.t("Location all the time", "Местоположение всегда"))
            .setMessage(a.t("To know if you are at the gym when a reminder is due (app closed), choose \"Allow all the time\" on the next screen.",
                "Чтобы знать, в зале ли вы, когда приходит напоминание (приложение закрыто), выберите «Разрешить всегда» на следующем экране."))
            .setPositiveButton(a.t("Continue", "Продолжить"), (d, w) -> { afterPermission = this::screen; a.requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, REQ_BACKGROUND); })
            .setNegativeButton(a.t("Not now", "Не сейчас"), (d, w) -> screen()).show();
    }

    void onPermission(int req) {
        Runnable next = afterPermission;
        afterPermission = null;
        if (req == REQ_LOCATION && !hasLocation(a)) { a.toast(a.t("Location permission is needed for the gym check", "Для проверки зала нужно разрешение на местоположение")); screen(); return; }
        if (next != null) next.run();
    }
}
