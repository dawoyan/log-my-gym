package com.dawoyan.trainme;

import java.util.Calendar;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Rules for planned trainings in the calendar. Only today's trainings can be started; a planned training
 * from an earlier day that was never finished is missed and can only be moved or deleted.
 */
final class CalendarRules {
    private CalendarRules() {}

    enum State { DONE, CANCELLED, MISSED, TODAY, PLANNED }

    static long dayStart(long time) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(time);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    static State state(JSONObject e, long now) {
        if ("workout".equals(e.optString("kind")) || e.optBoolean("completed")) return State.DONE;
        if (e.optBoolean("cancelled")) return State.CANCELLED;
        long day = dayStart(e.optLong("start")), today = dayStart(now);
        return day < today ? State.MISSED : day == today ? State.TODAY : State.PLANNED;
    }

    static boolean startable(JSONObject e, long now) { return state(e, now) == State.TODAY; }

    /** A training can be moved to any time that has not passed yet (one minute of slack). */
    static boolean canMoveTo(long start, long now) { return start >= now - 60000; }

    static long end(JSONObject o) { return o.optLong("start") + Math.max(1, o.optInt("duration", 60)) * 60000L; }

    /** First other active training that overlaps start..start+minutes, or null. */
    static JSONObject overlap(JSONArray all, String id, long start, int minutes) {
        long finish = start + Math.max(1, minutes) * 60000L;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null || id.equals(o.optString("id")) || o.optBoolean("cancelled") || o.optBoolean("completed")) continue;
            if (start < end(o) && o.optLong("start") < finish) return o;
        }
        return null;
    }
}
