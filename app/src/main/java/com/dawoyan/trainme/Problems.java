package com.dawoyan.trainme;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** A client's known problems (back pain, knee pain…) and the exercises that load them. */
final class Problems {
    static final String[] IDS = {"back", "neck", "shoulder", "elbow", "wrist", "hip", "knee", "ankle", "pressure", "hernia"};
    static final String[] EN = {"Back pain", "Neck pain", "Shoulder pain", "Elbow pain", "Wrist pain", "Hip pain", "Knee pain", "Ankle pain", "High blood pressure", "Hernia"};
    static final String[] RU = {"Боль в спине", "Боль в шее", "Боль в плече", "Боль в локте", "Боль в запястье", "Боль в тазобедренном суставе", "Боль в колене", "Боль в голеностопе", "Высокое давление", "Грыжа"};

    /** Exercises (catalogue English names) that load each problem, in the order of IDS. */
    static final String[][] RISKY = {
        {"Squats", "Romanian deadlift", "Deadlift", "Barbell row", "Overhead press", "Smith machine squat", "Hack squat machine", "Back extension bench", "Hanging leg raise", "Russian twist", "Crunches", "Lunges"},
        {"Overhead press", "Dumbbell shoulder press", "Machine shoulder press", "Crunches", "Pull-ups", "Skull crusher"},
        {"Overhead press", "Dumbbell shoulder press", "Machine shoulder press", "Bench press", "Triceps dips", "Assisted dip machine", "Pull-ups", "Front raise", "Lateral raise", "Push-ups", "Chest fly", "Smith machine incline press", "Incline dumbbell press"},
        {"Skull crusher", "Triceps dips", "Preacher curl", "Barbell curl", "Overhead cable triceps extension", "Assisted dip machine"},
        {"Push-ups", "Bench press", "Barbell curl", "Skull crusher", "Front raise", "Ab wheel rollout"},
        {"Squats", "Lunges", "Deadlift", "Romanian deadlift", "Hip thrust", "Hip abduction machine", "Hip adduction machine", "Hanging leg raise", "Captain's chair knee raise"},
        {"Squats", "Lunges", "Leg extension", "Leg press", "Hack squat machine", "Smith machine squat"},
        {"Lunges", "Calf raise", "Seated calf raise machine", "Squats"},
        {"Deadlift", "Leg press", "Squats", "Overhead press", "Hack squat machine"},
        {"Deadlift", "Squats", "Leg press", "Crunches", "Hanging leg raise", "Ab wheel rollout", "Cable crunch", "Abdominal crunch machine"},
    };

    static String label(String id, boolean ru) {
        int i = Arrays.asList(IDS).indexOf(id);
        return i < 0 ? id : ru ? RU[i] : EN[i];
    }

    static List<String> of(JSONObject person) {
        ArrayList<String> out = new ArrayList<>();
        JSONArray arr = person == null ? null : person.optJSONArray("problems");
        if (arr != null) for (int i = 0; i < arr.length(); i++) if (!arr.optString(i).isEmpty()) out.add(arr.optString(i));
        return out;
    }

    /** "Back pain, Knee pain, <other>" or "". */
    static String text(JSONObject person, boolean ru) {
        ArrayList<String> parts = new ArrayList<>();
        for (String id : of(person)) parts.add(label(id, ru));
        String note = person == null ? "" : person.optString("problems_note").trim();
        if (!note.isEmpty()) parts.add(note);
        return android.text.TextUtils.join(", ", parts);
    }

    /** Problems of [person] that [exercise] loads ("" if none). */
    static String risk(JSONObject person, String exercise, boolean ru) {
        String name = ExerciseCatalog.canonical(exercise);
        ArrayList<String> hit = new ArrayList<>();
        for (String id : of(person)) {
            int i = Arrays.asList(IDS).indexOf(id);
            if (i >= 0 && Arrays.asList(RISKY[i]).contains(name)) hit.add(label(id, ru));
        }
        return android.text.TextUtils.join(", ", hit);
    }
}
