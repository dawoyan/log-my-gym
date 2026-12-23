package com.dawoyan.trainme;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * All the app's data in one file: every settings file (clients, trainings, calendar, records,
 * templates, settings) and the equipment photos. Saved as gzip-compressed JSON (.lmg); plain
 * JSON is read too. Restore replaces everything; Merge adds what another phone has.
 */
final class Backup {
    static final int REQ_EXPORT = 40, REQ_IMPORT = 41;
    final MainActivity a;
    Backup(MainActivity a) { this.a = a; }

    // ---- build / write ----

    static JSONObject build(Context c, boolean photos) throws Exception {
        JSONObject root = new JSONObject().put("app", "log-my-gym").put("format", 1).put("created", System.currentTimeMillis());
        try { root.put("version", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName); } catch (Exception ignored) {}
        JSONObject prefs = new JSONObject();
        for (String name : prefNames(c)) {
            JSONObject file = new JSONObject();
            for (Map.Entry<String, ?> e : c.getSharedPreferences(name, 0).getAll().entrySet()) {
                Object v = e.getValue();
                String t = v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : v instanceof Float ? "f" : v instanceof Set ? "set" : "s";
                Object value = v instanceof Set ? new JSONArray((Set<?>) v) : v instanceof Float ? (double) (Float) v : v;
                file.put(e.getKey(), new JSONObject().put("t", t).put("v", value));
            }
            prefs.put(name, file);
        }
        root.put("prefs", prefs);
        JSONObject files = new JSONObject();
        File dir = new File(c.getFilesDir(), "equipment");
        File[] list = photos ? dir.listFiles() : null;
        if (list != null) for (File f : list) if (f.isFile() && f.length() < 8_000_000) files.put("equipment/" + f.getName(), Base64.encodeToString(read(new java.io.FileInputStream(f)), Base64.NO_WRAP));
        root.put("files", files);
        return root;
    }

    /** Names of the app's settings files (shared_prefs/*.xml). */
    static String[] prefNames(Context c) {
        File dir = new File(c.getApplicationInfo().dataDir, "shared_prefs");
        String[] names = dir.list();
        if (names == null) return new String[]{"train"};
        HashSet<String> out = new HashSet<>();
        for (String n : names) if (n.endsWith(".xml")) out.add(n.substring(0, n.length() - 4));
        out.add("train");
        String[] arr = out.toArray(new String[0]);
        Arrays.sort(arr);
        return arr;
    }

    static void write(JSONObject data, OutputStream out) throws Exception {
        try (GZIPOutputStream z = new GZIPOutputStream(out)) { z.write(data.toString().getBytes("UTF-8")); }
    }

    static JSONObject readFile(InputStream in) throws Exception {
        byte[] raw = read(in);
        if (raw.length > 2 && (raw[0] & 0xff) == 0x1f && (raw[1] & 0xff) == 0x8b) raw = read(new GZIPInputStream(new java.io.ByteArrayInputStream(raw)));
        JSONObject o = new JSONObject(new String(raw, "UTF-8"));
        if (!"log-my-gym".equals(o.optString("app")) || o.optJSONObject("prefs") == null) throw new IllegalArgumentException("not a Log My Gym backup");
        return o;
    }

    static byte[] read(InputStream in) throws Exception {
        try (InputStream s = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            for (int n; (n = s.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    static String fileName() { return "log-my-gym-backup-" + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(new Date()) + ".lmg"; }

    // ---- automatic copies on the phone (kept 7 days; Android's Google backup takes them too) ----

    static void autoSnapshot(Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences("train", 0);
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            if (today.equals(p.getString("auto_backup_day", ""))) return;
            File dir = new File(c.getFilesDir(), "backups");
            if (!dir.exists() && !dir.mkdirs()) return;
            try (FileOutputStream out = new FileOutputStream(new File(dir, "auto-" + today + ".lmg"))) { write(build(c, false), out); }
            p.edit().putString("auto_backup_day", today).apply();
            File[] all = dir.listFiles((d, n) -> n.startsWith("auto-"));
            if (all != null && all.length > 7) {
                Arrays.sort(all, (x, y) -> x.getName().compareTo(y.getName()));
                for (int i = 0; i < all.length - 7; i++) all[i].delete();
            }
        } catch (Exception ignored) {}
    }

    // ---- restore / merge ----

    /** Replaces all data with [data]; a copy of the current data is kept first. */
    static void restore(Context c, JSONObject data) throws Exception {
        safetyCopy(c);
        JSONObject prefs = data.getJSONObject("prefs");
        for (String name : prefNames(c)) if (!prefs.has(name)) c.getSharedPreferences(name, 0).edit().clear().commit();
        for (Iterator<String> it = prefs.keys(); it.hasNext(); ) {
            String name = it.next();
            SharedPreferences.Editor ed = c.getSharedPreferences(name, 0).edit().clear();
            JSONObject file = prefs.getJSONObject(name);
            for (Iterator<String> k = file.keys(); k.hasNext(); ) { String key = k.next(); put(ed, key, file.getJSONObject(key)); }
            ed.commit();
        }
        writeFiles(c, data, true);
        reschedule(c);
    }

    /**
     * Adds another phone's data: settings missing here are taken; lists (clients, trainings,
     * records, templates…) are joined — items with the same id once, others if not already here.
     */
    static int merge(Context c, JSONObject data) throws Exception {
        safetyCopy(c);
        int added = 0;
        JSONObject prefs = data.getJSONObject("prefs");
        for (Iterator<String> it = prefs.keys(); it.hasNext(); ) {
            String name = it.next();
            SharedPreferences sp = c.getSharedPreferences(name, 0);
            Map<String, ?> mine = sp.getAll();
            SharedPreferences.Editor ed = sp.edit();
            JSONObject file = prefs.getJSONObject(name);
            for (Iterator<String> k = file.keys(); k.hasNext(); ) {
                String key = k.next();
                JSONObject v = file.getJSONObject(key);
                if (key.equals("auto_backup_day")) continue;
                if (!mine.containsKey(key)) { put(ed, key, v); added++; continue; }
                Object here = mine.get(key);
                if (here instanceof String && "s".equals(v.optString("t"))) {
                    String joined = joinLists((String) here, v.optString("v"));
                    if (joined != null && !joined.equals(here)) { ed.putString(key, joined); added++; }
                }
            }
            ed.commit();
        }
        writeFiles(c, data, false);
        reschedule(c);
        return added;
    }

    /** Joins two JSON arrays; null if either isn't one. */
    static String joinLists(String mine, String theirs) {
        try {
            if (!mine.trim().startsWith("[") || !theirs.trim().startsWith("[")) return null;
            JSONArray a = new JSONArray(mine), b = new JSONArray(theirs);
            HashSet<String> ids = new HashSet<>(), whole = new HashSet<>();
            for (int i = 0; i < a.length(); i++) {
                Object x = a.opt(i);
                whole.add(String.valueOf(x));
                if (x instanceof JSONObject && !((JSONObject) x).optString("id").isEmpty()) ids.add(((JSONObject) x).optString("id"));
            }
            for (int i = 0; i < b.length(); i++) {
                Object x = b.opt(i);
                String id = x instanceof JSONObject ? ((JSONObject) x).optString("id") : "";
                if (!id.isEmpty() ? ids.add(id) : whole.add(String.valueOf(x))) a.put(x);
            }
            return a.toString();
        } catch (Exception e) { return null; }
    }

    static void put(SharedPreferences.Editor ed, String key, JSONObject v) {
        switch (v.optString("t")) {
            case "b": ed.putBoolean(key, v.optBoolean("v")); break;
            case "i": ed.putInt(key, v.optInt("v")); break;
            case "l": ed.putLong(key, v.optLong("v")); break;
            case "f": ed.putFloat(key, (float) v.optDouble("v")); break;
            case "set": {
                HashSet<String> s = new HashSet<>();
                JSONArray arr = v.optJSONArray("v");
                if (arr != null) for (int i = 0; i < arr.length(); i++) s.add(arr.optString(i));
                ed.putStringSet(key, s); break;
            }
            default: ed.putString(key, v.optString("v"));
        }
    }

    static void writeFiles(Context c, JSONObject data, boolean overwrite) throws Exception {
        JSONObject files = data.optJSONObject("files");
        if (files == null) return;
        for (Iterator<String> it = files.keys(); it.hasNext(); ) {
            String path = it.next();
            if (!path.startsWith("equipment/") || path.contains("..")) continue;
            File f = new File(c.getFilesDir(), path);
            if (f.exists() && !overwrite) continue;
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f)) { out.write(Base64.decode(files.getString(path), Base64.DEFAULT)); }
        }
    }

    static void safetyCopy(Context c) {
        try {
            File dir = new File(c.getFilesDir(), "backups");
            if (!dir.exists()) dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(new File(dir, "before-restore.lmg"))) { write(build(c, true), out); }
        } catch (Exception ignored) {}
    }

    /** Reminders for upcoming trainings. */
    static void reschedule(Context c) {
        JSONArray all = TrainerCalendar.appointments(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject item = all.optJSONObject(i);
            if (item != null && item.optLong("start") > System.currentTimeMillis()) try { TrainerCalendar.schedule(c, item); } catch (Exception ignored) {}
        }
    }

    // ---- screen ----

    void screen() {
        a.page(a.t("Backup & sync", "Резервная копия и синхронизация"));
        a.backTo = a::settingsHub;
        a.text(a.t("All your data — clients, trainings, calendar, records, templates, exercises, equipment photos and settings — in one file.",
            "Все данные — клиенты, тренировки, календарь, записи, шаблоны, упражнения, фото тренажёров и настройки — в одном файле."));
        a.button(a.t("🔄 Sync with another phone nearby", "🔄 Синхронизировать с телефоном рядом"), a.sync::screen);
        a.button(a.t("💾 Save backup file…", "💾 Сохранить файл копии…"), () -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, fileName());
            a.startActivityForResult(i, REQ_EXPORT);
        });
        a.text(a.t("Pick Google Drive, Downloads or a USB-connected computer as the place.", "Выберите Google Диск, Загрузки или компьютер по USB."));
        a.secondary(a.t("📤 Send to another phone / computer…", "📤 Отправить на другой телефон / компьютер…"), this::share);
        a.button(a.t("📥 Load backup file…", "📥 Загрузить файл копии…"), () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            a.startActivityForResult(i, REQ_IMPORT);
        });
        a.text(a.t("Two phones: send the file from one and load it on the other with “Merge” — clients, trainings and records of both are joined. Do it both ways to have the same data on both.",
            "Два телефона: отправьте файл с одного и загрузите на другом через «Объединить» — клиенты, тренировки и записи обоих объединятся. Сделайте так в обе стороны, чтобы данные совпали."));
        File dir = new File(a.getFilesDir(), "backups");
        File[] autos = dir.listFiles((d, n) -> n.endsWith(".lmg"));
        if (autos != null && autos.length > 0) {
            Arrays.sort(autos, (x, y) -> y.getName().compareTo(x.getName()));
            a.text(a.t("Automatic copies on this phone (one a day, last 7):", "Автоматические копии на телефоне (раз в день, последние 7):"));
            for (File f : autos) a.secondary("🕘 " + f.getName().replace(".lmg", "").replace("auto-", "").replace("before-restore", a.t("before last restore", "до последнего восстановления")), () -> {
                try { ask(readFile(new java.io.FileInputStream(f))); } catch (Exception e) { a.toast(a.t("Could not read the copy", "Не удалось прочитать копию")); }
            });
        }
        a.text(a.t("Android also backs the app up to your Google account if Backup is on in the phone's settings.", "Android также сохраняет приложение в ваш Google-аккаунт, если резервное копирование включено в настройках телефона."));
        a.back();
    }

    void share() {
        try {
            File dir = new File(a.getCacheDir(), "backups");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, fileName());
            try (FileOutputStream out = new FileOutputStream(f)) { write(build(a, true), out); }
            Uri uri = androidx.core.content.FileProvider.getUriForFile(a, a.getPackageName() + ".equipment.files", f);
            Intent send = new Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(send, a.t("Send backup", "Отправить копию")));
        } catch (Exception e) { a.toast(a.t("Could not make the backup", "Не удалось создать копию")); }
    }

    void exportTo(Uri uri) {
        try (OutputStream out = a.getContentResolver().openOutputStream(uri)) { write(build(a, true), out); a.toast(a.t("Backup saved", "Копия сохранена")); }
        catch (Exception e) { a.toast(a.t("Could not save the backup", "Не удалось сохранить копию")); }
    }

    void importFrom(Uri uri) {
        try { ask(readFile(a.getContentResolver().openInputStream(uri))); }
        catch (Exception e) { a.toast(a.t("This is not a Log My Gym backup", "Это не файл копии Log My Gym")); }
    }

    void ask(JSONObject data) {
        String when = new SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(new Date(data.optLong("created")));
        int clients = 0, trainings = 0;
        try {
            JSONObject train = data.getJSONObject("prefs").optJSONObject("train");
            if (train != null) {
                for (Iterator<String> k = train.keys(); k.hasNext(); ) {
                    String key = k.next(); String v = train.getJSONObject(key).optString("v");
                    if (key.equals("trainees") || key.equals("roster")) clients = Math.max(clients, new JSONArray(v).length());
                    if (key.equals("appointments")) trainings = new JSONArray(v).length();
                }
            }
        } catch (Exception ignored) {}
        new AlertDialog.Builder(a).setTitle(a.t("Backup of ", "Копия от ") + when)
            .setMessage((clients > 0 ? a.t("Clients: ", "Клиентов: ") + clients + "\n" : "") + (trainings > 0 ? a.t("Trainings: ", "Тренировок: ") + trainings + "\n" : "")
                + a.t("\nMerge — keep this phone's data and add what the file has.\nReplace — this phone gets exactly the file's data (a copy of the current data is kept).",
                      "\nОбъединить — оставить данные телефона и добавить данные из файла.\nЗаменить — на телефоне будут ровно данные из файла (текущие сохранятся в копии)."))
            .setPositiveButton(a.t("Merge", "Объединить"), (d, w) -> {
                try { int n = merge(a, data); a.toast(a.t("Merged: ", "Объединено: ") + n); a.reloadAll(); }
                catch (Exception e) { a.toast(a.t("Could not merge", "Не удалось объединить")); }
            })
            .setNeutralButton(a.t("Replace", "Заменить"), (d, w) -> new AlertDialog.Builder(a)
                .setMessage(a.t("Replace all data on this phone with the backup?", "Заменить все данные на телефоне данными из копии?"))
                .setPositiveButton(a.t("Replace", "Заменить"), (dd, ww) -> {
                    try { restore(a, data); a.toast(a.t("Data restored", "Данные восстановлены")); a.reloadAll(); }
                    catch (Exception e) { a.toast(a.t("Could not restore", "Не удалось восстановить")); }
                }).setNegativeButton(a.t("Cancel", "Отмена"), null).show())
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }
}
