package com.dawoyan.trainme;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Twelve weeks of made-up training. Each record carries "sample": true so it can be removed again. */
final class SampleData {
    private SampleData() {}
    private static final int DAYS = 84;

    /** name, first working weight, weight step, working weight gained in 12 weeks, sets, reps (kg) */
    private static final Object[][] PUSH = {
        {"Bench press", 60, 2.5, 15, 4, 8}, {"Incline dumbbell press", 20, 2, 6, 3, 10},
        {"Overhead press", 35, 2.5, 7.5, 3, 8}, {"Triceps pushdown", 25, 2.5, 7.5, 3, 12}};
    private static final Object[][] PULL = {
        {"Deadlift", 90, 5, 25, 3, 5}, {"Lat pulldown", 50, 5, 10, 4, 10},
        {"Barbell row", 50, 2.5, 12.5, 3, 8}, {"Barbell curl", 25, 2.5, 5, 3, 10}};
    private static final Object[][] LEGS = {
        {"Squats", 70, 2.5, 20, 4, 8}, {"Leg press", 120, 10, 40, 3, 10},
        {"Leg curl", 35, 5, 10, 3, 12}, {"Calf raise", 50, 5, 15, 3, 15}, {"Cable crunch", 30, 5, 10, 3, 15}};

    static boolean present(JSONArray entries) {
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (o != null && o.optBoolean("sample")) return true;
        }
        return false;
    }

    static JSONArray without(JSONArray entries) {
        JSONArray out = new JSONArray();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject o = entries.optJSONObject(i);
            if (o != null && !o.optBoolean("sample")) out.put(o);
        }
        return out;
    }

    /** The user's own records plus fresh sample records, in date order. */
    static JSONArray with(JSONArray entries, long now) throws JSONException {
        List<JSONObject> all = new ArrayList<>();
        Set<String> ownDaily = new HashSet<>();
        JSONArray own = without(entries);
        for (int i = 0; i < own.length(); i++) {
            JSONObject o = own.optJSONObject(i);
            all.add(o);
            if (o.optString("type").equals("daily")) ownDaily.add(TrainingStats.day(o));
        }
        Random random = new Random(7);
        SimpleDateFormat minute = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        // Yesterday is the newest sample day, so nothing made up lands on today's training.
        for (int ago = DAYS; ago >= 1; ago--) {
            Calendar c = TrainingStats.midnight(now);
            c.add(Calendar.DAY_OF_MONTH, -ago);
            int weekday = c.get(Calendar.DAY_OF_WEEK);
            boolean missed = random.nextInt(10) == 0 && ago > 7;
            Object[][] plan = weekday == Calendar.MONDAY ? PUSH : weekday == Calendar.WEDNESDAY ? PULL : weekday == Calendar.FRIDAY ? LEGS : null;
            if (plan != null && !missed) {
                c.set(Calendar.HOUR_OF_DAY, 18); c.set(Calendar.MINUTE, 30 + random.nextInt(25));
                int length = 52 + random.nextInt(25);
                all.add(record("session", "Workout", minute.format(c.getTime()))
                    .put("duration_seconds", length * 60)
                    .put("intensity", new String[]{"Moderate", "Moderate", "Hard", "Light"}[random.nextInt(4)])
                    .put("goal", ""));
                for (Object[] p : plan) {
                    c.add(Calendar.MINUTE, 10);
                    all.add(strength(p, 1 - ago / (double) DAYS, random, minute.format(c.getTime())));
                }
            } else if (weekday == Calendar.SATURDAY && !missed) {
                c.set(Calendar.HOUR_OF_DAY, 10); c.set(Calendar.MINUTE, random.nextInt(50));
                int run = 25 + random.nextInt(16);
                all.add(record("cardio", "Treadmill run", minute.format(c.getTime()))
                    .put("duration", String.valueOf(run)).put("calories", String.valueOf(run * 10)));
            }
            String day = date.format(c.getTime());
            if (ago <= 14 && !ownDaily.contains(day))
                all.add(record("daily", "Daily calories burned", day)
                    .put("calories", String.valueOf(2150 + (plan != null && !missed ? 380 : 0) + random.nextInt(20) * 10)));
        }
        all.sort((a, b) -> a.optString("date").compareTo(b.optString("date")));
        JSONArray out = new JSONArray();
        for (JSONObject o : all) out.put(o);
        return out;
    }

    private static JSONObject record(String type, String name, String date) throws JSONException {
        return new JSONObject().put("type", type).put("name", name).put("date", date).put("sample", true);
    }

    private static JSONObject strength(Object[] p, double progress, Random random, String date) throws JSONException {
        String name = (String) p[0];
        double start = num(p[1]), step = num(p[2]), gain = num(p[3]);
        double working = start + Math.floor(progress * gain / step) * step;
        if (random.nextInt(7) == 0) working = Math.max(start, working - step);
        double top = working + step * (1 + random.nextInt(3));
        return record("strength", name, date)
            .put("muscles", ExerciseCatalog.find(name).muscles).put("unit", "kg")
            .put("weight", TrainingStats.format(working)).put("max_weight", TrainingStats.format(top))
            .put("sets", String.valueOf(p[4]))
            .put("reps", String.valueOf((Integer) p[5] - (random.nextInt(4) == 0 ? 1 : 0)));
    }
    private static double num(Object o) { return ((Number) o).doubleValue(); }
}
