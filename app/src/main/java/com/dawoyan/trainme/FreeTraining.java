package com.dawoyan.trainme;

import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The trainer's own training without a plan: pick any exercise, log set after set, pick the next one, finish.
 * Each exercise is one record of the session, saved after every set, so nothing is lost if the app closes.
 * "set_list" holds every set; "sets", "reps" ("10-8-7") and "weight" (the heaviest) are written from it.
 */
final class FreeTraining {
    /** The trainer's own trainings: this colour in the calendar, this page background. Clients never use them. */
    static final int COLOR = 0xff12355b, PAGE = 0xffdfeaf5, STAR = 0xffffd21c;

    /** Done without weights unless the trainer adds one: the weight field stays hidden. */
    private static final List<String> BODY_WEIGHT = Arrays.asList("Pull-ups", "Push-ups", "Triceps dips", "Crunches", "Hanging leg raise", "Captain's chair knee raise", "Ab wheel rollout");

    private final MainActivity a;
    FreeTraining(MainActivity a) { this.a = a; }

    boolean on() { return a.traineeId.isEmpty() && started() > 0 && a.prefs.getBoolean("free_training", false); }
    private long started() { return a.prefs.getLong("session_start", 0); }

    void start() {
        if (started() > 0) { a.session(); return; }
        a.prefs.edit().putLong("session_start", System.currentTimeMillis()).putString("session_intensity", "Moderate").putBoolean("free_training", true).apply();
        a.event("Free training started");
        choose();
    }

    /** Back in the app during the training: straight to the exercise being done, ready for the next set. */
    void resume() {
        String name = a.prefs.getString("free_exercise", "");
        if (name.isEmpty()) show(); else exercise(name);
    }

    // ---- The running training ------------------------------------------------------------------

    void show() {
        a.prefs.edit().remove("free_exercise").apply();
        a.page(a.t("Free training", "Свободная тренировка"));
        a.own();
        a.backTo = a::mainMenu;
        clock();
        List<JSONObject> done = records();
        if (done.isEmpty()) a.text(a.t("Nothing logged yet. Choose an exercise and log your sets.", "Пока ничего не записано. Выберите упражнение и записывайте подходы."));
        for (JSONObject o : done) {
            String name = o.optString("name");
            a.screens.card(ExerciseCatalog.display(name, a.ru), a.screens.sets(o) + "\n" + a.t("Tap to add a set", "Нажмите, чтобы добавить подход"), () -> exercise(name));
            LinearLayout box = (LinearLayout) a.root.getChildAt(a.root.getChildCount() - 1);
            a.exerciseIcon((TextView) box.getChildAt(0), name);
        }
        a.button(a.t("Choose exercise", "Выбрать упражнение"), this::choose);
        a.secondary(a.t("Finish training", "Завершить тренировку"), this::finish);
        a.back();
    }

    private void finish() {
        boolean empty = records().isEmpty();
        new AlertDialog.Builder(a).setTitle(a.t("Finish training?", "Завершить тренировку?"))
            .setMessage(empty ? a.t("Nothing was logged, so nothing will be saved.", "Ничего не записано, поэтому сохранять нечего.") : a.t("Your training will be saved.", "Тренировка будет сохранена."))
            .setPositiveButton(a.t("Finish", "Завершить"), (d, w) -> {
                if (!empty) { a.finishSession(); return; }
                a.prefs.edit().remove("session_start").remove("session_intensity").remove("free_training").remove("free_exercise").apply();
                a.event("Empty free training closed");
                a.home();
            })
            .setNegativeButton(a.t("Keep training", "Продолжить"), null).show();
    }

    private void clock() {
        long start = started();
        TextView time = new TextView(a);
        time.setText("⏱ " + a.elapsed(start)); time.setTextSize(22); time.setTypeface(null, 1); time.setTextColor(COLOR);
        a.root.addView(time);
        a.timerTick = new Runnable() { public void run() { time.setText("⏱ " + a.elapsed(start)); a.timerHandler.postDelayed(this, 1000); } };
        a.timerHandler.postDelayed(a.timerTick, 1000);
    }

    // ---- Choosing an exercise ------------------------------------------------------------------

    void choose() {
        a.page(a.t("Choose exercise", "Выберите упражнение"));
        a.own();
        a.backTo = this::show;
        EditText search = new EditText(a);
        search.setSingleLine(true); search.setTextSize(18);
        search.setHint(a.t("Search all exercises", "Поиск по всем упражнениям"));
        search.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
        search.setBackground(a.shape(0xffffffff, 12));
        a.root.addView(search, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout results = new LinearLayout(a);
        results.setOrientation(LinearLayout.VERTICAL);
        a.root.addView(results, new LinearLayout.LayoutParams(-1, -2));
        LinkedHashSet<String> names = new LinkedHashSet<>(TrainingStats.logged(a.entries, null));
        int recent = Math.min(8, names.size());
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) names.addAll(a.screens.namesForGroup(g.id));
        List<String> all = new ArrayList<>(names);
        fill(results, all, "", recent);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { fill(results, all, s.toString(), recent); }
            public void afterTextChanged(Editable e) {}
        });
        a.button(a.t("Add new exercise", "Добавить новое упражнение"), this::addNew);
        a.text(a.t("Or by muscle group", "Или по группе мышц"));
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) a.secondary(g.title(a.ru), () -> { a.screens.group(g.id); a.backTo = this::choose; });
        a.back();
    }

    /** Without a query: the last trained ones. With one: every exercise whose name contains it, in either language. */
    private void fill(LinearLayout list, List<String> all, String query, int recent) {
        list.removeAllViews();
        List<String> found = matching(all, query, recent);
        for (String name : found) {
            TextView row = new TextView(a);
            row.setText(ExerciseCatalog.display(name, a.ru));
            row.setTextSize(17); row.setTextColor(0xff171717); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
            row.setBackground(a.shape(0xffffffff, 12));
            a.exerciseIcon(row, name);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, a.dp(4), 0, a.dp(4));
            list.addView(row, lp);
            row.setOnClickListener(v -> exercise(name));
        }
        if (found.isEmpty() && !query.trim().isEmpty()) {
            TextView none = new TextView(a);
            none.setText(a.t("Not found. Add it as a new exercise below.", "Не найдено. Добавьте как новое упражнение ниже."));
            none.setTextSize(16); none.setTextColor(0xff474747); none.setPadding(0, a.dp(10), 0, a.dp(10));
            list.addView(none);
        }
    }
    static List<String> matching(List<String> all, String query, int recent) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return new ArrayList<>(all.subList(0, recent));
        List<String> out = new ArrayList<>();
        for (String name : all) {
            String text = name + "\n" + ExerciseCatalog.display(name, false) + "\n" + ExerciseCatalog.display(name, true);
            if (text.toLowerCase(Locale.ROOT).contains(q)) out.add(name);
            if (out.size() == 25) break;
        }
        return out;
    }

    private void addNew() {
        String[] titles = new String[ExerciseCatalog.GROUPS.length];
        for (int i = 0; i < titles.length; i++) titles[i] = ExerciseCatalog.GROUPS[i].title(a.ru);
        new AlertDialog.Builder(a).setTitle(a.t("Muscle group", "Группа мышц"))
            .setItems(titles, (d, i) -> a.customEditor.quickAdd(ExerciseCatalog.GROUPS[i].id, x -> exercise(x.optString("name")))).show();
    }

    // ---- Logging sets --------------------------------------------------------------------------

    /** Sets of [name] in the running training. */
    void exercise(String name) {
        a.prefs.edit().putString("free_exercise", name).apply();
        sets(name, record(name), this::show, true);
    }
    /** Changing a saved record from the training log. */
    void edit(JSONObject record, Runnable back) { sets(record.optString("name"), record, back, false); }

    private void sets(String name, JSONObject existing, Runnable back, boolean live) {
        a.page(ExerciseCatalog.display(name, a.ru));
        a.own();
        a.backTo = back;
        if (live) clock();
        JSONObject[] record = {existing};
        JSONObject last = previous(name, existing);
        if (last != null) a.text(a.t("Last: ", "Прошлый раз: ") + a.screens.sets(last) + "  ·  " + a.screens.when(TrainingStats.day(last)));

        JSONArray now = list(existing), before = list(last);
        JSONObject like = now.length() > 0 ? now.optJSONObject(now.length() - 1) : before.optJSONObject(0);
        JSONObject from = now.length() > 0 ? existing : last;
        double kg = like == null ? 0 : shown(like, from);
        String reps0 = like != null ? like.optString("reps") : last != null ? firstNumber(last.optString("reps")) : "10";
        if (like == null && last != null) kg = TrainingStats.working(last, lb());
        EditText reps = a.screens.stepper(a.t("Repeats", "Повторения"), reps0.isEmpty() ? "10" : reps0, "", 1, null);
        EditText weight = a.screens.stepper(a.t("Weight (optional), ", "Вес (необязательно), ") + a.screens.unit(), kg > 0 ? TrainingStats.format(kg) : "", a.t("none", "нет"), lb() ? 5 : 2.5, null);
        if (kg <= 0 && (like != null || last != null || BODY_WEIGHT.contains(ExerciseCatalog.canonical(name)))) {
            View weightRow = a.root.getChildAt(a.root.getChildCount() - 1);
            weightRow.setVisibility(View.GONE);
            TextView add = new TextView(a);
            add.setText(a.t("+ Add weight", "+ Добавить вес")); add.setTextSize(16); add.setTextColor(COLOR); add.setPadding(a.dp(4), a.dp(10), a.dp(4), a.dp(10));
            a.root.addView(add);
            add.setOnClickListener(v -> { add.setVisibility(View.GONE); weightRow.setVisibility(View.VISIBLE); });
        }

        Button log = new Button(a);
        log.setAllCaps(false); log.setTextSize(20); log.setTypeface(null, 1); log.setTextColor(0xffffffff);
        log.setBackground(a.shape(Charts.GREEN, 14)); a.pressable(log);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, a.dp(60)); lp.setMargins(0, a.dp(8), 0, a.dp(8));
        a.root.addView(log, lp);
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        a.root.addView(rows, new LinearLayout.LayoutParams(-1, -2));

        Runnable[] refresh = {null};
        refresh[0] = () -> {
            JSONArray sets = list(record[0]);
            log.setText(a.t("✓ Log set ", "✓ Записать подход ") + (sets.length() + 1));
            rows.removeAllViews();
            for (int i = sets.length() - 1; i >= 0; i--) {
                int index = i;
                JSONObject s = sets.optJSONObject(i);
                double w = shown(s, record[0]);
                TextView row = new TextView(a);
                row.setText(a.t("Set ", "Подход ") + (i + 1) + "   ·   " + s.optString("reps") + a.t(" reps", " повт.") + (w > 0 ? "   ·   " + a.screens.weight(w) : ""));
                row.setTextSize(18); row.setTextColor(0xff171717); row.setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12));
                row.setBackground(a.shape(0xffffffff, 12));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2); rp.setMargins(0, a.dp(3), 0, a.dp(3));
                rows.addView(row, rp);
                row.setOnClickListener(v -> change(record, index, live, refresh[0]));
            }
        };
        log.setOnClickListener(v -> {
            double r = TrainingStats.number(reps.getText().toString()), w = TrainingStats.number(weight.getText().toString());
            if (r < 1 || r != Math.rint(r)) { a.toast(a.t("Enter a whole number of repeats", "Введите целое число повторений")); return; }
            try {
                if (record[0] == null) record[0] = create(name);
                JSONArray sets = list(record[0]);
                sets.put(set((long) r, w, record[0]));
                write(record[0], sets, live);
            } catch (JSONException e) { a.toast(a.t("Could not save", "Не удалось сохранить")); return; }
            refresh[0].run();
        });
        refresh[0].run();
        if (live) a.button(a.t("Next exercise", "Следующее упражнение"), this::choose);
        a.secondary(live ? a.t("Back to training", "К тренировке") : a.t("Done", "Готово"), back);
        a.back();
    }

    /** Tap on a logged set: correct it or delete it. */
    private void change(JSONObject[] record, int index, boolean live, Runnable refresh) {
        JSONArray sets = list(record[0]);
        JSONObject s = sets.optJSONObject(index);
        if (s == null) return;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL); box.setPadding(a.dp(24), a.dp(8), a.dp(24), 0);
        double w = shown(s, record[0]);
        EditText reps = number(box, a.t("Repeats", "Повторения"), s.optString("reps"), false);
        EditText weight = number(box, a.t("Weight, ", "Вес, ") + a.screens.unit(), w > 0 ? TrainingStats.format(w) : "", true);
        new AlertDialog.Builder(a).setTitle(a.t("Set ", "Подход ") + (index + 1)).setView(box)
            .setPositiveButton(a.t("Save", "Сохранить"), (d, x) -> {
                double r = TrainingStats.number(reps.getText().toString());
                if (r < 1 || r != Math.rint(r)) { a.toast(a.t("Enter a whole number of repeats", "Введите целое число повторений")); return; }
                try { sets.put(index, set((long) r, TrainingStats.number(weight.getText().toString()), record[0])); write(record[0], sets, live); }
                catch (JSONException e) { a.toast(a.t("Could not save", "Не удалось сохранить")); }
                refresh.run();
            })
            .setNeutralButton(a.t("Delete", "Удалить"), (d, x) -> {
                sets.remove(index);
                try { write(record[0], sets, live); } catch (JSONException e) { a.toast(a.t("Could not save", "Не удалось сохранить")); }
                if (sets.length() == 0) record[0] = null;
                if (record[0] == null && !live) a.goBack(); else refresh.run();
            })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }
    private EditText number(LinearLayout box, String label, String value, boolean decimal) {
        TextView t = new TextView(a); t.setText(label); t.setTextSize(15); t.setTextColor(0xff474747); box.addView(t);
        EditText e = new EditText(a);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | (decimal ? android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        e.setText(value); e.setSelectAllOnFocus(true); box.addView(e);
        return e;
    }

    // ---- Records -------------------------------------------------------------------------------

    private boolean lb() { return a.prefs.getBoolean("lb", false); }
    static JSONArray list(JSONObject record) {
        JSONArray sets = record == null ? null : record.optJSONArray("set_list");
        return sets == null ? new JSONArray() : sets;
    }
    /** Exercises of the running training, in the order they were started. */
    private List<JSONObject> records() {
        List<JSONObject> out = new ArrayList<>();
        for (int i = 0; i < a.entries.length(); i++) {
            JSONObject o = a.entries.optJSONObject(i);
            if (o != null && o.optLong("free_session", 0) == started()) out.add(o);
        }
        return out;
    }
    private JSONObject record(String name) {
        for (JSONObject o : records()) if (o.optString("name").equals(name)) return o;
        return null;
    }
    /** The record of [name] before [current]. */
    private JSONObject previous(String name, JSONObject current) {
        JSONObject found = null;
        String limit = current == null ? "9" : current.optString("date");
        for (TrainingStats.Day d : TrainingStats.days(a.entries, name, lb()))
            for (JSONObject o : d.records) if (o != current && o.optString("date").compareTo(limit) <= 0) found = o;
        return found;
    }
    private JSONObject create(String name) throws JSONException {
        long now = System.currentTimeMillis();
        return new JSONObject().put("id", "free-" + UUID.randomUUID()).put("type", "strength").put("name", name)
            .put("muscles", a.screens.musclesOf(name))
            .put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(now)))
            .put("unit", lb() ? "lb" : "kg").put("max_weight", "")
            .put("free_session", started()).put("start_millis", now);
    }
    private JSONObject set(long reps, double weight, JSONObject record) throws JSONException {
        boolean recordLb = "lb".equals(record.optString("unit"));
        double w = recordLb == lb() ? weight : Math.round(TrainingStats.convert(weight, lb() ? "lb" : "kg", recordLb) * 100) / 100.0;
        return new JSONObject().put("reps", reps).put("weight", w);
    }
    private double shown(JSONObject set, JSONObject record) {
        return TrainingStats.convert(set.optDouble("weight", 0), record.optString("unit"), lb());
    }
    /** Writes the sets into the record and saves; a record without sets is removed. */
    private void write(JSONObject o, JSONArray sets, boolean live) throws JSONException {
        int at = -1;
        for (int i = 0; i < a.entries.length(); i++) if (a.entries.optJSONObject(i) == o) at = i;
        if (sets.length() == 0) { if (at >= 0) a.entries.remove(at); a.persist(); return; }
        describe(o, sets);
        if (live) {
            long now = System.currentTimeMillis();
            o.put("end_millis", now).put("duration_seconds", (now - o.optLong("start_millis", now)) / 1000);
        }
        if (at < 0) a.entries.put(o);
        a.persist();
    }
    /** "sets", "reps" and "weight" from the list: 3 sets, "10-8-7" (or "10" if all are equal), the heaviest weight. */
    static void describe(JSONObject o, JSONArray sets) throws JSONException {
        StringBuilder reps = new StringBuilder();
        boolean equal = true;
        double top = 0;
        for (int i = 0; i < sets.length(); i++) {
            JSONObject s = sets.optJSONObject(i);
            if (i > 0) { reps.append('-'); equal &= s.optLong("reps") == sets.optJSONObject(0).optLong("reps"); }
            reps.append(s.optLong("reps"));
            top = Math.max(top, s.optDouble("weight", 0));
        }
        o.put("set_list", sets).put("sets", String.valueOf(sets.length()))
            .put("reps", equal ? sets.optJSONObject(0).optString("reps") : reps.toString())
            .put("weight", top <= 0 ? "" : top == Math.rint(top) ? String.valueOf((long) top) : String.valueOf(top));
    }
    /** "3 × 10-8-7", with the weights if there were any: one, or one per set if they differ. */
    static String text(JSONObject o, boolean lb, String unit) {
        JSONArray sets = list(o);
        StringBuilder weights = new StringBuilder();
        boolean equal = true, any = false;
        for (int i = 0; i < sets.length(); i++) {
            double w = TrainingStats.convert(sets.optJSONObject(i).optDouble("weight", 0), o.optString("unit"), lb);
            if (w > 0) any = true;
            if (i > 0) { weights.append('-'); equal &= sets.optJSONObject(i).optDouble("weight", 0) == sets.optJSONObject(0).optDouble("weight", 0); }
            weights.append(TrainingStats.format(w));
        }
        String s = o.optString("sets") + " × " + o.optString("reps");
        return !any ? s : s + "  ·  " + (equal ? weights.substring(0, sets.length() > 1 ? weights.indexOf("-") : weights.length()) : weights.toString()) + " " + unit;
    }
    /** "10-8-7" → "10": number fields of the other screens take one number. */
    static String firstNumber(String reps) { int i = reps.indexOf('-'); return i > 0 ? reps.substring(0, i) : reps; }
}
