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

    /**
     * Periodic trainings: start times on the ticked [days] (index = Calendar.DAY_OF_WEEK - 1),
     * every [everyWeeks] weeks counted from the week of [start], at [start]'s time of day,
     * from [start]'s day on, at most [count] of them. Empty when no day is ticked.
     */
    static java.util.ArrayList<Long> occurrences(long start, boolean[] days, int everyWeeks, int count) {
        java.util.ArrayList<Long> out = new java.util.ArrayList<>();
        boolean any = false;
        for (boolean d : days) any |= d;
        if (!any || count < 1) return out;
        int step = Math.max(1, everyWeeks);
        Calendar first = Calendar.getInstance();
        first.setTimeInMillis(start);
        Calendar weekStart = (Calendar) first.clone();
        weekStart.setTimeInMillis(dayStart(start));
        while (weekStart.get(Calendar.DAY_OF_WEEK) != weekStart.getFirstDayOfWeek()) weekStart.add(Calendar.DAY_OF_MONTH, -1);
        Calendar day = (Calendar) first.clone();
        for (int i = 0; i < 7 * step * (count + 1) && out.size() < count; i++) {
            Calendar ws = (Calendar) day.clone();
            ws.setTimeInMillis(dayStart(day.getTimeInMillis()));
            while (ws.get(Calendar.DAY_OF_WEEK) != ws.getFirstDayOfWeek()) ws.add(Calendar.DAY_OF_MONTH, -1);
            long weeks = Math.round((ws.getTimeInMillis() - weekStart.getTimeInMillis()) / (7 * 86400000.0));
            if (days[day.get(Calendar.DAY_OF_WEEK) - 1] && weeks % step == 0) out.add(day.getTimeInMillis());
            day.add(Calendar.DAY_OF_MONTH, 1);
        }
        return out;
    }
}
