package com.dawoyan.trainme;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Step-by-step "Add training": client → template or new → Full body / Muscle group → exercises
 * → the training form (date, time, repeat, save as template).
 */
final class TrainingBuilder {
    static final String FULL_BODY = "full", MUSCLE_GROUP = "group";

    final MainActivity a;
    final TrainerCalendar calendar;
    boolean fromClient;
    String client = "";

    TrainingBuilder(MainActivity activity, TrainerCalendar calendar) { a = activity; this.calendar = calendar; }

    // ---- templates (prefs "train" / "templates") ----

    static JSONArray templates(android.content.Context c) {
        try { return new JSONArray(c.getSharedPreferences("train", 0).getString("templates", "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }

    static void saveTemplates(android.content.Context c, JSONArray all) {
        c.getSharedPreferences("train", 0).edit().putString("templates", all.toString()).apply();
    }

    /** Saves a template, replacing one with the same name. */
    static void saveTemplate(android.content.Context c, String name, String type, JSONArray plan, int duration) throws Exception {
        JSONArray all = templates(c), out = new JSONArray();
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.optJSONObject(i);
            if (t != null && !t.optString("name").equalsIgnoreCase(name)) out.put(t);
        }
        JSONArray clean = new JSONArray();
        for (int i = 0; i < plan.length(); i++) {
            JSONObject x = plan.optJSONObject(i);
            if (x == null) continue;
            clean.put(new JSONObject().put("name", x.optString("name")).put("group", x.optString("group")).put("done", false));
        }
        out.put(new JSONObject().put("id", UUID.randomUUID().toString()).put("name", name).put("type", type)
            .put("plan", clean).put("duration", duration));
        saveTemplates(c, out);
    }

    static String typeLabel(MainActivity a, String type) {
        return FULL_BODY.equals(type) ? a.t("Full body", "Всё тело") : MUSCLE_GROUP.equals(type) ? a.t("Muscle group", "Группа мышц") : "";
    }

    /** Full body when the plan has exercises of every muscle group, else muscle group. */
    static String typeFor(JSONArray plan) {
        java.util.HashSet<String> have = new java.util.HashSet<>();
        for (int i = 0; i < plan.length(); i++) { JSONObject x = plan.optJSONObject(i); if (x != null) have.add(x.optString("group")); }
        return have.containsAll(allGroupIds()) ? FULL_BODY : MUSCLE_GROUP;
    }

    /** "Legs, Shoulders": the plan's muscle groups in catalogue order. */
    static String groupsLabel(MainActivity a, JSONArray plan) {
        java.util.HashSet<String> have = new java.util.HashSet<>();
        for (int i = 0; i < plan.length(); i++) { JSONObject x = plan.optJSONObject(i); if (x != null) have.add(x.optString("group")); }
        ArrayList<String> names = new ArrayList<>();
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) if (have.contains(g.id)) names.add(g.title(a.ru));
        return android.text.TextUtils.join(", ", names);
    }

    /** What the plan is: "Full body" or its groups ("Legs, Shoulders"). */
    static String planLabel(MainActivity a, JSONArray plan) {
        if (plan.length() == 0) return "";
        return FULL_BODY.equals(typeFor(plan)) ? a.t("Full body", "Всё тело") : groupsLabel(a, plan);
    }

    /** The group's main exercise: best rated, else first in the catalogue; one that loads the client's problems only if nothing else. */
    ExerciseCatalog.Exercise mainExercise(String group, String clientId) {
        List<ExerciseCatalog.Exercise> list = choices(group);
        if (list.isEmpty()) return null;
        JSONObject person = a.person(clientId);
        ExerciseCatalog.Exercise best = null;
        int bestScore = Integer.MIN_VALUE;
        for (ExerciseCatalog.Exercise e : list) {
            int score = a.screens.rating(e.en) - (Problems.risk(person, e.en, a.ru).isEmpty() ? 0 : 100);
            if (score > bestScore) { best = e; bestScore = score; }
        }
        return best;
    }

    /** Adds the main exercise of every group the plan has none of. */
    void addMissingMain(JSONArray plan, String clientId) {
        java.util.HashSet<String> have = new java.util.HashSet<>();
        for (int i = 0; i < plan.length(); i++) { JSONObject x = plan.optJSONObject(i); if (x != null) have.add(x.optString("group")); }
        for (String g : allGroupIds()) {
            if (have.contains(g)) continue;
            ExerciseCatalog.Exercise e = mainExercise(g, clientId);
            if (e != null) try { plan.put(new JSONObject().put("name", e.en).put("group", g).put("done", false)); } catch (Exception ignored) {}
        }
    }

    /** A line warning about the client's known problems, or null. */
    static TextView problemsNote(MainActivity a, android.view.ViewGroup into, String clientId) {
        String text = Problems.text(a.person(clientId), a.ru);
        if (text.isEmpty()) return null;
        TextView v = new TextView(a);
        v.setText(a.t("⚠ Known problems: ", "⚠ Известные проблемы: ") + text + a.t("\nExercises marked ⚠ load them.", "\nУпражнения с ⚠ их нагружают."));
        v.setTextSize(14);
        v.setTextColor(0xff8a1c1c);
        v.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
        v.setBackground(a.shape(0xffffe4e0, 10));
        into.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    /** Checkbox text with ⚠ and the problem when the exercise loads one of the client's problems. */
    static String boxText(MainActivity a, String exercise, String clientId) {
        String risk = Problems.risk(a.person(clientId), exercise, a.ru);
        return ExerciseCatalog.display(exercise, a.ru) + (risk.isEmpty() ? "" : "  ⚠ " + risk);
    }

    Runnable exit() { return fromClient ? a::session : calendar::day; }

    // ---- step 1: client ----

    void start(String presetClient, boolean fromClient) {
        this.fromClient = fromClient;
        JSONArray roster = a.roster();
        if (roster.length() == 0) {
            new AlertDialog.Builder(a).setMessage(a.t("Add a client before creating a training.", "Добавьте клиента перед созданием тренировки."))
                .setPositiveButton(a.t("Edit clients", "Клиенты"), (d, w) -> a.openTraineeEditor(calendar::day))
                .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
            return;
        }
        // No trainings in the past: a past day can't be chosen; today starts from the next hour.
        if (calendar.dayStart(calendar.selected) < calendar.dayStart(java.util.Calendar.getInstance())) {
            a.toast(a.t("A training can't be added in the past", "Нельзя добавить тренировку в прошлом"));
            return;
        }
        // A client who already trains that day isn't offered again.
        java.util.HashSet<String> busy = calendar.busyClients(calendar.selected.getTimeInMillis(), null);
        if (presetClient != null && !presetClient.isEmpty() && a.person(presetClient) != null) {
            if (busy.contains(presetClient) && fromClient) {
                // From the client's page the day is picked in the form; it is checked on save.
            } else if (busy.contains(presetClient)) {
                a.toast(calendar.clientName(presetClient) + a.t(" already has a training on this day", " уже есть тренировка в этот день"));
                return;
            }
            client = presetClient; source(); return;
        }
        ArrayList<String> ids = new ArrayList<>(), names = new ArrayList<>();
        for (int i = 0; i < roster.length(); i++) {
            JSONObject p = roster.optJSONObject(i);
            if (p != null && !busy.contains(p.optString("id"))) { ids.add(p.optString("id")); names.add(p.optString("name")); }
        }
        if (ids.isEmpty()) {
            new AlertDialog.Builder(a).setMessage(a.t("Every client already has a training on this day.", "У всех клиентов уже есть тренировка в этот день.")).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        new AlertDialog.Builder(a).setTitle(a.t("1 · Choose the client", "1 · Выберите клиента"))
            .setItems(names.toArray(new String[0]), (d, i) -> { client = ids.get(i); source(); })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }

    // ---- step 2: template or new ----

    void source() {
        a.page(a.t("New training · ", "Новая тренировка · ") + calendar.clientName(client));
        a.backTo = exit();
        a.text(a.t("2 · Use a template or build a new training", "2 · Шаблон или новая тренировка"));
        a.button(a.t("＋ Build new training", "＋ Новая тренировка"), this::type);
        JSONArray all = templates(a);
        a.text(all.length() == 0
            ? a.t("No templates yet. Build a training, then tap \"Save as template\" — next time it is here.", "Шаблонов пока нет. Создайте тренировку и нажмите «Сохранить как шаблон» — в следующий раз он будет здесь.")
            : a.t("Templates", "Шаблоны"));
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.optJSONObject(i);
            if (t == null) continue;
            JSONArray plan = t.optJSONArray("plan");
            int n = plan == null ? 0 : plan.length();
            String label = "📋 " + t.optString("name") + "\n" + typeLabel(a, t.optString("type")) + " · " + n + a.t(" exercises", " упр.") + " · " + t.optInt("duration", 60) + a.t(" min", " мин");
            a.secondary(label, () -> { calendar.templateName = t.optString("name"); calendar.edit(null, fromClient, client, plan == null ? new JSONArray() : plan, t.optString("type"), t.optInt("duration", 60)); });
        }
        if (all.length() > 0) a.secondary(a.t("Manage templates", "Управление шаблонами"), () -> manage(this::source));
        a.back();
    }

    /** Rename or delete templates. */
    void manage(Runnable back) {
        a.page(a.t("Training templates", "Шаблоны тренировок"));
        a.backTo = back;
        JSONArray all = templates(a);
        if (all.length() == 0) a.text(a.t("No templates yet. Build a training and tap \"Save as template\".", "Шаблонов пока нет. Создайте тренировку и нажмите «Сохранить как шаблон»."));
        for (int i = 0; i < all.length(); i++) {
            JSONObject t = all.optJSONObject(i);
            if (t == null) continue;
            final int at = i;
            a.secondary("📋 " + t.optString("name") + " · " + typeLabel(a, t.optString("type")), () ->
                new AlertDialog.Builder(a).setTitle(t.optString("name"))
                    .setItems(new String[]{a.t("Rename", "Переименовать"), a.t("Delete", "Удалить")}, (d, which) -> {
                        JSONArray now = templates(a);
                        if (which == 1) { now.remove(at); saveTemplates(a, now); manage(back); return; }
                        EditText input = new EditText(a);
                        input.setText(t.optString("name"));
                        new AlertDialog.Builder(a).setTitle(a.t("Template name", "Название шаблона")).setView(input)
                            .setPositiveButton(a.t("Save", "Сохранить"), (dd, w) -> {
                                String name = input.getText().toString().trim();
                                if (name.isEmpty()) return;
                                try { now.getJSONObject(at).put("name", name); saveTemplates(a, now); } catch (Exception ignored) {}
                                manage(back);
                            }).setNegativeButton(a.t("Cancel", "Отмена"), null).show();
                    }).show());
        }
        a.back();
    }

    // ---- step 3: full body or muscle group ----

    void type() {
        new AlertDialog.Builder(a).setTitle(a.t("3 · Training type", "3 · Тип тренировки"))
            .setItems(new String[]{a.t("🏋 Full body", "🏋 Всё тело"), a.t("💪 Muscle group", "💪 Группа мышц")}, (d, which) -> {
                // The type follows the ticks: Full body with only legs and shoulders ticked becomes "Legs, Shoulders".
                if (which == 0) exercises(FULL_BODY, allGroupIds(), new JSONArray(), this::source, plan -> calendar.edit(null, fromClient, client, plan, typeFor(plan), 60));
                else chooseGroups(groups -> exercises(MUSCLE_GROUP, groups, new JSONArray(), this::source, plan -> calendar.edit(null, fromClient, client, plan, typeFor(plan), 60)));
            })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }

    static List<String> allGroupIds() {
        ArrayList<String> ids = new ArrayList<>();
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) ids.add(g.id);
        return ids;
    }

    interface Done<T> { void accept(T value); }

    void chooseGroups(Done<List<String>> next) {
        String[] titles = new String[ExerciseCatalog.GROUPS.length];
        boolean[] on = new boolean[titles.length];
        for (int i = 0; i < titles.length; i++) titles[i] = ExerciseCatalog.GROUPS[i].title(a.ru);
        new AlertDialog.Builder(a).setTitle(a.t("Muscle groups", "Группы мышц"))
            .setMultiChoiceItems(titles, on, (d, i, checked) -> on[i] = checked)
            .setPositiveButton(a.t("Next", "Далее"), (d, w) -> {
                ArrayList<String> ids = new ArrayList<>();
                for (int i = 0; i < on.length; i++) if (on[i]) ids.add(ExerciseCatalog.GROUPS[i].id);
                if (ids.isEmpty()) { a.toast(a.t("Choose at least one muscle group", "Выберите хотя бы одну группу мышц")); return; }
                next.accept(ids);
            })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }

    // ---- step 4: exercises ----

    /** Catalog plus the trainer's own exercises of [group]. */
    List<ExerciseCatalog.Exercise> choices(String group) {
        List<ExerciseCatalog.Exercise> list = new ArrayList<>(ExerciseCatalog.inGroup(group));
        JSONArray custom = a.customEditor.all();
        for (int i = 0; i < custom.length(); i++) {
            JSONObject x = custom.optJSONObject(i);
            if (x != null && group.equals(x.optString("group")) && ExerciseCatalog.find(x.optString("name")) == null)
                list.add(new ExerciseCatalog.Exercise(group, x.optString("name"), x.optString("name"), x.optString("muscles")));
        }
        return list;
    }

    /**
     * One page with every exercise of [groups], under a heading per group. Full body with
     * nothing chosen yet starts with the first exercise of every group ticked.
     */
    void exercises(String type, List<String> groups, JSONArray current, Runnable back, Done<JSONArray> next) {
        a.page(FULL_BODY.equals(type) ? a.t("Full body · exercises", "Всё тело · упражнения") : a.t("Muscle group · exercises", "Группа мышц · упражнения"));
        a.backTo = back;
        a.text(FULL_BODY.equals(type)
            ? a.t("4 · Tick the exercises — one or more for each part of the body", "4 · Отметьте упражнения — по одному или больше на каждую часть тела")
            : a.t("4 · Tick the exercises", "4 · Отметьте упражнения"));
        problemsNote(a, a.root, client);
        ArrayList<CheckBox> boxes = new ArrayList<>();
        ArrayList<ExerciseCatalog.Exercise> items = new ArrayList<>();
        boolean defaults = FULL_BODY.equals(type) && current.length() == 0;
        for (String g : groups) {
            TextView head = a.text(ExerciseCatalog.group(g).title(a.ru));
            head.setTypeface(null, android.graphics.Typeface.BOLD);
            List<ExerciseCatalog.Exercise> list = choices(g);
            ExerciseCatalog.Exercise main = defaults ? mainExercise(g, client) : null;
            for (int j = 0; j < list.size(); j++) {
                ExerciseCatalog.Exercise e = list.get(j);
                CheckBox box = new CheckBox(a);
                box.setText(boxText(a, e.en, client));
                box.setTextSize(16);
                box.setTextColor(0xff171717);
                box.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
                box.setGravity(Gravity.CENTER_VERTICAL);
                a.exerciseIcon(box, e.en);
                boolean was = false;
                for (int k = 0; k < current.length(); k++) if (current.optJSONObject(k) != null && e.en.equals(current.optJSONObject(k).optString("name"))) was = true;
                box.setChecked(was || (main != null && main.en.equals(e.en)));
                a.root.addView(box, new LinearLayout.LayoutParams(-1, -2));
                boxes.add(box);
                items.add(e);
            }
            a.secondary(a.t("＋ New exercise in ", "＋ Новое упражнение: ") + ExerciseCatalog.group(g).title(a.ru), () ->
                a.customEditor.quickAdd(g, x -> exercises(type, groups, collect(boxes, items, current, x, g), back, next)));
        }
        a.button(a.t("Next →", "Далее →"), () -> {
            JSONArray plan = collect(boxes, items, current, null, null);
            if (plan.length() == 0) { a.toast(a.t("Tick at least one exercise", "Отметьте хотя бы одно упражнение")); return; }
            next.accept(plan);
        });
        a.back();
    }

    /** Ticked exercises: an existing plan's order kept, new ones in page order, plus [extra] if given. */
    static JSONArray collect(List<CheckBox> boxes, List<ExerciseCatalog.Exercise> items, JSONArray current, JSONObject extra, String extraGroup) {
        JSONArray plan = new JSONArray();
        ArrayList<String> ticked = new ArrayList<>();
        for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).isChecked()) ticked.add(items.get(i).en);
        try {
            for (int k = 0; k < current.length(); k++) {
                JSONObject x = current.optJSONObject(k);
                if (x != null && ticked.remove(x.optString("name"))) plan.put(x);
            }
            for (int i = 0; i < boxes.size(); i++) {
                ExerciseCatalog.Exercise e = items.get(i);
                if (ticked.remove(e.en)) plan.put(new JSONObject().put("name", e.en).put("group", e.group).put("done", false));
            }
            if (extra != null) plan.put(new JSONObject().put("name", extra.optString("name")).put("group", extraGroup).put("done", false));
        } catch (Exception ignored) {}
        return plan;
    }

    /** "Save as template" from the form. */
    void askSaveTemplate(String type, JSONArray plan, int duration, Done<String> saved) {
        if (plan.length() == 0) { a.toast(a.t("Add exercises first", "Сначала добавьте упражнения")); return; }
        EditText input = new EditText(a);
        input.setHint(a.t("e.g. Full body A", "напр. Всё тело А"));
        LinearLayout box = new LinearLayout(a);
        box.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a).setTitle(a.t("Save as template", "Сохранить как шаблон")).setView(box)
            .setPositiveButton(a.t("Save", "Сохранить"), (d, w) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) { a.toast(a.t("Enter a name", "Введите название")); return; }
                try { saveTemplate(a, name, type, plan, duration); a.toast(a.t("Template saved: ", "Шаблон сохранён: ") + name); if (saved != null) saved.accept(name); }
                catch (Exception e) { a.toast(a.t("Could not save template", "Не удалось сохранить шаблон")); }
            })
            .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
    }
}
