package com.dawoyan.trainme;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/** Calculations over the saved records. Weights are always returned in the requested unit. */
final class TrainingStats {
    private TrainingStats() {}
    static final double LB_PER_KG = 2.20462262;

    /** Everything recorded for one exercise on one day. */
    static final class Day {
        final String date;
        final List<JSONObject> records = new ArrayList<>();
        double working, top, volume;
        Day(String date) { this.date = date; }
    }

    static double number(String s) {
        try { return Math.max(0, Double.parseDouble(s.trim().replace(',', '.'))); }
        catch (NumberFormatException e) { return 0; }
    }

    static boolean isStrength(JSONObject o) { return o != null && o.optString("type").equals("strength"); }
    static String day(JSONObject o) { String d = o.optString("date"); return d.length() > 10 ? d.substring(0, 10) : d; }

    static double convert(double value, String from, boolean lb) {
        boolean fromLb = "lb".equals(from);
        return fromLb == lb ? value : lb ? value * LB_PER_KG : value / LB_PER_KG;
    }
    static double working(JSONObject o, boolean lb) {
        return convert(number(o.optString("weight")), o.optString("unit"), lb);
    }
    /** Heaviest weight lifted. Records without a separate maximum count their working weight. */
    static double top(JSONObject o, boolean lb) {
        return Math.max(working(o, lb), convert(number(o.optString("max_weight")), o.optString("unit"), lb));
    }
    static double volume(JSONObject o, boolean lb) {
        JSONArray list = o.optJSONArray("set_list");
        if (list != null) {
            double sum = 0;
            for (int i = 0; i < list.length(); i++) { JSONObject s = list.optJSONObject(i); if (s != null) sum += convert(s.optDouble("weight", 0), o.optString("unit"), lb) * s.optDouble("reps", 0); }
            return sum;
        }
        return working(o, lb) * number(o.optString("sets")) * number(o.optString("reps"));
    }

    /** All training days of an exercise, oldest first. */
    static List<Day> days(JSONArray entries, String exercise, boolean lb) {
        String key = ExerciseCatalog.canonical(exercise);
        TreeMap<String, Day> map = new TreeMap<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (!isStrength(o) || !ExerciseCatalog.canonical(o.optString("name")).equalsIgnoreCase(key)) continue;
            Day d = map.get(day(o));
            if (d == null) map.put(day(o), d = new Day(day(o)));
            d.records.add(o);
            d.working = Math.max(d.working, working(o, lb));
            d.top = Math.max(d.top, top(o, lb));
            d.volume += volume(o, lb);
        }
        return new ArrayList<>(map.values());
    }

    /** The day with the heaviest lift, earliest one on a tie; null without weights. */
    static Day best(List<Day> days) {
        Day best = null;
        for (Day d : days) if (d.top > 0 && (best == null || d.top > best.top + 1e-6)) best = d;
        return best;
    }

    /** Names of logged strength exercises, most recently trained first; group may be null for all. */
    static List<String> logged(JSONArray entries, String group) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, String> last = new LinkedHashMap<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (!isStrength(o) || o.optString("name").trim().isEmpty()) continue;
            if (group != null && !group.equals(ExerciseCatalog.groupOf(o.optString("name"), o.optString("muscles")))) continue;
            String name = ExerciseCatalog.canonical(o.optString("name")), key = name.toLowerCase(Locale.ROOT);
            if (!names.containsKey(key)) names.put(key, name);
            String before = last.get(key);
            if (before == null || before.compareTo(o.optString("date")) < 0) last.put(key, o.optString("date"));
        }
        List<String> keys = new ArrayList<>(names.keySet());
        keys.sort((a, b) -> last.get(b).compareTo(last.get(a)));
        List<String> result = new ArrayList<>();
        for (String k : keys) result.add(names.get(k));
        return result;
    }

    static Date parse(String day) {
        try { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(day); }
        catch (ParseException e) { return null; }
    }
    static Calendar midnight(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c;
    }
    static long monday(long time) {
        Calendar c = midnight(time);
        c.add(Calendar.DAY_OF_MONTH, -((c.get(Calendar.DAY_OF_WEEK) + 5) % 7));
        return c.getTimeInMillis();
    }
    /** Calendar days between a record day and now, or -1 if the date cannot be read. */
    static int daysAgo(String day, long now) {
        Date d = parse(day);
        return d == null ? -1 : (int) Math.max(0, Math.round((midnight(now).getTimeInMillis() - d.getTime()) / 86400000.0));
    }

    /** Lifted volume per week, oldest first; the last value is the current week. */
    static double[] weeklyVolume(JSONArray entries, int weeks, long now, boolean lb) {
        double[] out = new double[weeks];
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (!isStrength(o)) continue;
            int slot = weeks - 1 - weeksAgo(day(o), now);
            if (slot >= 0 && slot < weeks) out[slot] += volume(o, lb);
        }
        return out;
    }
    private static int weeksAgo(String day, long now) {
        Date d = parse(day);
        return d == null ? Integer.MAX_VALUE / 2 : (int) Math.round((monday(now) - monday(d.getTime())) / (7 * 86400000.0));
    }

    /** Sets per muscle group over the last days, in the order of ExerciseCatalog.GROUPS. */
    static int[] setsByGroup(JSONArray entries, int lastDays, long now) {
        int[] out = new int[ExerciseCatalog.GROUPS.length];
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (!isStrength(o)) continue;
            int ago = daysAgo(day(o), now);
            if (ago < 0 || ago >= lastDays) continue;
            String g = ExerciseCatalog.groupOf(o.optString("name"), o.optString("muscles"));
            for (int j = 0; j < out.length; j++)
                if (ExerciseCatalog.GROUPS[j].id.equals(g)) out[j] += (int) number(o.optString("sets"));
        }
        return out;
    }

    /** Number of days with any training over the last days. */
    static int trainingDays(JSONArray entries, int lastDays, long now) {
        Set<String> days = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (o == null || o.optString("type").equals("daily")) continue;
            int ago = daysAgo(day(o), now);
            if (ago >= 0 && ago < lastDays) days.add(day(o));
        }
        return days.size();
    }

    static String format(double v) {
        double r = Math.round(v * 10) / 10.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.US, "%.1f", r);
    }
}
