package com.dawoyan.trainme;

import android.graphics.Canvas;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import org.json.JSONException;
import org.json.JSONObject;

/** Body -> muscle group -> exercise -> last training, summary and the form for a new entry. */
final class ExerciseScreens {
    private final MainActivity a;
    ExerciseScreens(MainActivity a) { this.a = a; }

    private boolean lb() { return a.prefs.getBoolean("lb", false); }
    String unit() { return lb() ? a.t("lb", "фунт") : a.t("kg", "кг"); }
    String weight(double v) { return v <= 0 ? a.t("no weight", "без веса") : TrainingStats.format(v) + " " + unit(); }

    String when(String day) {
        int ago = TrainingStats.daysAgo(day, System.currentTimeMillis());
        String date = Charts.shortDate(TrainingStats.parse(day), a.ru);
        return date + " · " + (ago < 1 ? a.t("today", "сегодня") : ago == 1 ? a.t("yesterday", "вчера") : ago + " " + a.t("days ago", "дн. назад"));
    }
    String sets(JSONObject o) {
        if (o.has("set_list")) return FreeTraining.text(o, lb(), unit());
        double top = TrainingStats.top(o, lb()), working = TrainingStats.working(o, lb());
        String s = o.optString("sets") + " × " + o.optString("reps") + "  ·  " + weight(working);
        return top > working ? s + "  ·  " + a.t("max ", "макс. ") + weight(top) : s;
    }

    // ---- Muscle group --------------------------------------------------------------------------

    void body() {
        a.page(a.t("Choose a muscle group", "Выберите группу мышц"));
        a.own();
        if (a.prefs.getLong("session_start", 0) > 0) a.backTo = a::session;
        a.text(a.t("Tap a muscle on the body, or use the list below.", "Нажмите на мышцу или выберите группу в списке."));
        BodyView body = new BodyView(a, this::group);
        body.setContentDescription(a.t("Human body, front and back. The same groups are listed below.", "Тело человека спереди и сзади. Те же группы есть в списке ниже."));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, a.dp(14));
        a.root.addView(body, lp);
        card(a.t("🏋 Full body", "🏋 Всё тело"), a.t("Exercises for every part of the body", "Упражнения на все части тела"), this::fullBody);
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) {
            List<String> logged = TrainingStats.logged(a.entries, g.id);
            String last = "";
            for (String name : logged) {
                List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
                String d = days.get(days.size() - 1).date;
                if (d.compareTo(last) > 0) last = d;
            }
            card(g.title(a.ru), last.isEmpty() ? a.t("Not trained yet", "Ещё не тренировали") : a.t("Last trained ", "Последняя тренировка ") + when(last), () -> group(g.id));
        }
        a.back();
    }

    // ---- Full body: every group on one page ----------------------------------------------------

    void fullBody() {
        a.page(a.t("Full body", "Всё тело"));
        a.own();
        a.backTo = this::body;
        boolean started = a.prefs.getLong("session_start", 0) > 0 && !a.free.on();
        a.text(a.t("Every part of the body. Tap an exercise to do it now.", "Все части тела. Нажмите на упражнение, чтобы выполнить его."));
        if (started) a.button(a.t("Plan: one exercise for each group  →", "План: по упражнению на каждую группу  →"), () -> {
            org.json.JSONArray plan = a.workflow.plan();
            for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) {
                boolean has = false;
                for (int i = 0; i < plan.length(); i++) { JSONObject x = plan.optJSONObject(i); if (x != null && g.id.equals(x.optString("group"))) has = true; }
                if (has) continue;
                List<String> names = namesForGroup(g.id);
                sortByRating(names);
                if (names.isEmpty()) continue;
                try { plan.put(new JSONObject().put("name", names.get(0)).put("group", g.id).put("done", false)); } catch (Exception ignored) {}
            }
            a.workflow.savePlan(plan);
            a.toast(a.t("Full body plan added to this training", "План на всё тело добавлен в тренировку"));
            a.session();
        });
        for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS) {
            android.widget.TextView head = a.text(g.title(a.ru));
            head.setTypeface(null, android.graphics.Typeface.BOLD);
            head.setTextSize(20);
            List<String> names = namesForGroup(g.id);
            sortByRating(names);
            int shown = 0;
            for (String name : names) {
                if (shown++ == 4) break;
                List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
                String detail = days.isEmpty() ? a.t("Not logged yet", "Записей пока нет") : when(days.get(days.size() - 1).date);
                exerciseCard(name, detail, () -> { if (a.prefs.getString("exercise_active", "").isEmpty()) a.prefs.edit().remove("selected_equipment_id").remove("selected_equipment_name").apply(); chooseExercise(name, g.id); });
            }
            if (names.size() > 4) a.secondary(a.t("All ", "Все: ") + g.title(a.ru) + " (" + names.size() + ")", () -> group(g.id));
        }
        a.back();
    }

    // ---- Exercises of a group ------------------------------------------------------------------

    void group(String id) {
        ExerciseCatalog.Group g = ExerciseCatalog.group(id);
        a.page(g.title(a.ru));
        a.own();
        a.backTo = this::body;
        a.text(a.t("Choose an exercise.", "Выберите упражнение."));
        a.secondary(a.t("Add new exercise", "Добавить новое упражнение"), () -> a.customEditor.quickAdd(id, x -> { if (a.free.on()) a.free.exercise(x.optString("name")); else group(id); }));
        List<String> names = namesForGroup(id);
        String goal = a.traineeGoal();
        if (!goal.isEmpty() && !a.master.contains("exercise_order:" + id)) {
            java.util.Collections.sort(names, (x,y) -> Integer.compare(recommendation(y, goal), recommendation(x, goal)));
            a.text(a.t("Suggested first for: ", "Сначала рекомендации для цели: ") + a.goalName(goal));
        }
        sortByRating(names);
        a.text(a.t("Like or dislike an exercise on its detail screen to change its position.", "Отметьте упражнение на его странице, чтобы изменить его место в списке."));
        if (a.master.getBoolean("ai_enabled", false)) a.secondary(a.t("Ask Gemma for suggestions", "Спросить Gemma об упражнениях"), () -> a.gymAi.suggestForGroup(id));
        for (String name : names) {
            List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
            String detail = a.t("Not logged yet", "Записей пока нет");
            if (!days.isEmpty()) {
                TrainingStats.Day best = TrainingStats.best(days);
                detail = when(days.get(days.size() - 1).date) + (best == null ? "" : "\n" + a.t("Top weight ", "Лучший вес ") + weight(best.top));
            }
            if (!goal.isEmpty() && recommendation(name, goal) > 0) detail = a.t("Suggested for this goal", "Подходит для цели") + " · " + detail;
            exerciseCard(name, detail, () -> { if (a.prefs.getString("exercise_active", "").isEmpty()) a.prefs.edit().remove("selected_equipment_id").remove("selected_equipment_name").apply(); chooseExercise(name, id); });
        }
        if (!a.free.on()) a.secondary(a.t("Another exercise", "Другое упражнение"), () -> {
            a.scanKey = ""; a.scanSuggestion = "";
            a.form("strength", null);
            a.muscles.setText(android.text.TextUtils.join(", ", g.parts));
            a.backTo = () -> group(id);
        });
        a.back();
    }

    private org.json.JSONArray custom() { try { return new org.json.JSONArray(a.master.getString("custom_exercises", "[]")); } catch (Exception e) { return new org.json.JSONArray(); } }
    private String customGroup(String name) { org.json.JSONArray all=custom(); for(int i=0;i<all.length();i++){JSONObject o=all.optJSONObject(i); if(o!=null&&o.optString("name").equalsIgnoreCase(name)) return o.optString("group");} return ""; }
    List<String> namesForGroup(String id) {
        List<String> names=TrainingStats.logged(a.entries,id);
        for(ExerciseCatalog.Exercise e:ExerciseCatalog.inGroup(id)) if(!names.contains(e.en)) names.add(e.en);
        org.json.JSONArray custom=custom();for(int i=0;i<custom.length();i++){JSONObject o=custom.optJSONObject(i);if(o!=null&&id.equals(o.optString("group"))&&!names.contains(o.optString("name")))names.add(o.optString("name"));}
        try { org.json.JSONArray saved=new org.json.JSONArray(a.master.getString("exercise_order:"+id,"[]")); List<String> ordered=new ArrayList<>();for(int i=0;i<saved.length();i++){String name=saved.optString(i);if(names.contains(name)&&!ordered.contains(name))ordered.add(name);}for(String name:names)if(!ordered.contains(name))ordered.add(name);return ordered; } catch(Exception e){return names;}
    }
    int rating(String name) { return a.prefs.getInt("exercise_rating:" + ExerciseCatalog.canonical(name), 0); }
    void sortByRating(List<String> names) { java.util.Collections.sort(names, (x, y) -> Integer.compare(rating(y), rating(x))); }
    private void setRating(String name, int value) {
        a.prefs.edit().putInt("exercise_rating:" + ExerciseCatalog.canonical(name), rating(name) == value ? 0 : value).apply();
    }
    void editMenu() {
        a.page(a.t("Edit exercises", "Изменить упражнения"));
        a.backTo = a::mainMenu;
        a.text(a.t("Choose a muscle group to add or edit exercises and arrange their order.", "Выберите группу мышц, чтобы добавлять и изменять упражнения и их порядок."));
        for (ExerciseCatalog.Group group : ExerciseCatalog.GROUPS) a.secondary(group.title(a.ru), () -> editGroup(group.id));
        a.back();
    }
    void editGroup(String id) {
        a.page(ExerciseCatalog.group(id).title(a.ru));
        a.backTo = this::editMenu;
        a.text(a.t("Choose an exercise to edit its muscles and equipment. Exercise names keep their training history.", "Выберите упражнение, чтобы изменить мышцы и оборудование. Названия сохраняют историю тренировок."));
        a.secondary(a.t("Add exercise", "Добавить упражнение"), () -> a.customEditor.start(id, ""));
        a.secondary(a.t("Arrange exercise order", "Изменить порядок упражнений"), () -> reorder(id));
        for (String name : namesForGroup(id)) if (ExerciseCatalog.find(name) != null || a.customEditor.find(name) != null) a.exerciseSecondary(name,ExerciseCatalog.display(name, a.ru), () -> a.customEditor.start(id, name));
        a.back();
    }
    private void reorder(String id) {
        a.page(a.t("Arrange exercises", "Порядок упражнений"));
        a.backTo = () -> editGroup(id);
        a.text(a.t("Touch and hold an exercise, then drag it up or down. Your order is saved automatically.", "Нажмите и удерживайте упражнение, затем перетащите его вверх или вниз. Порядок сохраняется автоматически."));
        List<String> names = namesForGroup(id);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        a.root.addView(list, new LinearLayout.LayoutParams(-1, -2));
        android.widget.ScrollView scroll = (android.widget.ScrollView) a.root.getParent();
        for (String name : names) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(a.dp(16), a.dp(8), a.dp(12), a.dp(8));
            row.setBackground(a.shape(0xffffffff, 12));
            row.setTag(name);
            TextView label = new TextView(a);
            label.setText(ExerciseCatalog.display(name, a.ru));
            a.exerciseIcon(label,name);
            label.setTextSize(17); label.setTextColor(Charts.INK);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            TextView handle = new TextView(a);
            handle.setText("☰"); handle.setTextSize(23); handle.setTextColor(Charts.MUTED);
            handle.setGravity(Gravity.CENTER);
            handle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(handle, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, a.dp(4), 0, a.dp(4));
            list.addView(row, lp);
            row.setContentDescription(ExerciseCatalog.display(name, a.ru) + ". " + a.t("Hold and drag to reorder", "Удерживайте и перетащите для изменения порядка"));
            row.setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                v.setBackground(a.shape(0xffffd21c,12)); boolean ok=v.startDragAndDrop(android.content.ClipData.newPlainText("exercise", name), new View.DragShadowBuilder(v), v, 0); if(!ok)v.setBackground(a.shape(0xffffffff,12)); return ok;
            });
            row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(0x01020001, a.t("Move up", "Вверх")));
                    info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(0x01020002, a.t("Move down", "Вниз")));
                }
                @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                    int delta = action == 0x01020001 ? -1 : action == 0x01020002 ? 1 : 0;
                    if (delta == 0) return super.performAccessibilityAction(host, action, args);
                    int from = list.indexOfChild(host), to = from + delta;
                    if (to < 0 || to >= list.getChildCount()) return false;
                    list.removeView(host); list.addView(host, to); saveExerciseOrder(id, list);
                    host.announceForAccessibility(a.t("Moved to position ", "Новая позиция: ") + (to + 1));
                    host.requestFocus();
                    return true;
                }
            });
        }
        final View[] dragging = {null};
        final int[] pointerY = {0};
        final Runnable[] autoScroll = {null};
        Runnable place = () -> {
            View row = dragging[0]; if (row == null) return;
            int[] location = new int[2]; list.getLocationOnScreen(location);
            int y = pointerY[0] - location[1], target = list.getChildCount() - 1;
            for (int i = 0; i < list.getChildCount(); i++) {
                View child = list.getChildAt(i);
                if (y < child.getTop() + child.getHeight() / 2) { target = i; break; }
            }
            int from = list.indexOfChild(row);
            if (from >= 0 && target != from) { list.removeView(row); list.addView(row, target); }
        };
        autoScroll[0] = () -> {
            if (dragging[0] == null) return;
            int[] location = new int[2]; scroll.getLocationOnScreen(location);
            int edge = a.dp(72), y = pointerY[0] - location[1];
            int amount = y < edge ? -a.dp(12) : y > scroll.getHeight() - edge ? a.dp(12) : 0;
            if (amount != 0) { scroll.scrollBy(0, amount); place.run(); }
            list.postDelayed(autoScroll[0], 40);
        };
        list.setOnDragListener((view, event) -> {
            switch (event.getAction()) {
                case android.view.DragEvent.ACTION_DRAG_STARTED:
                    if (!(event.getLocalState() instanceof View) || list.indexOfChild((View) event.getLocalState()) < 0) return false;
                    dragging[0] = (View) event.getLocalState();
                    int[] start = new int[2]; list.getLocationOnScreen(start); pointerY[0] = start[1] + (int) event.getY();
                    list.post(autoScroll[0]); return true;
                case android.view.DragEvent.ACTION_DRAG_LOCATION:
                    int[] location = new int[2]; list.getLocationOnScreen(location); pointerY[0] = location[1] + (int) event.getY();
                    place.run(); return true;
                case android.view.DragEvent.ACTION_DROP:
                    saveExerciseOrder(id, list); return true;
                case android.view.DragEvent.ACTION_DRAG_ENDED:
                    if (dragging[0] != null) dragging[0].setBackground(a.shape(0xffffffff,12));
                    dragging[0] = null; list.removeCallbacks(autoScroll[0]);
                    if (!event.getResult()) reorder(id);
                    return true;
                default: return true;
            }
        });
        a.back();
    }
    private void saveExerciseOrder(String id, LinearLayout list) {
        org.json.JSONArray order = new org.json.JSONArray();
        for (int i = 0; i < list.getChildCount(); i++) order.put((String) list.getChildAt(i).getTag());
        a.master.edit().putString("exercise_order:" + id, order.toString()).apply();
    }

    // Simple goal-based ordering, not a personalized prescription or a substitute for trainer judgment.
    private int recommendation(String name, String goal) {
        String list;
        switch (goal) {
            case "strength": list="Squats|Leg press|Deadlift|Bench press|Barbell row|Overhead press|Pull-ups|Barbell curl|Cable crunch"; break;
            case "muscle": list="Leg press|Leg extension|Leg curl|Hip thrust|Incline dumbbell press|Chest fly|Lat pulldown|Seated cable row|Lateral raise|Barbell curl|Triceps pushdown|Cable crunch"; break;
            case "endurance": list="Lunges|Calf raise|Push-ups|Cable crossover|Seated cable row|Face pull|Hammer curl|Triceps dips|Crunches|Russian twist"; break;
            case "fitness": list="Squats|Lunges|Push-ups|Bench press|Lat pulldown|Seated cable row|Overhead press|Hammer curl|Crunches"; break;
            default: return 0;
        }
        for (String item : list.split("\\|")) if (item.equalsIgnoreCase(name)) return 1;
        return 0;
    }

    void chooseExercise(String name, String group) {
        if (a.free.on()) { a.free.exercise(name); return; }
        if (a.prefs.getLong("session_start", 0) == 0) { exercise(name, () -> group(group)); return; }
        String active = a.prefs.getString("exercise_active", "");
        if (!active.isEmpty() && !active.equals(name)) {
            new android.app.AlertDialog.Builder(a).setTitle(a.t("Another exercise is active", "Другое упражнение активно"))
                .setMessage(a.t("Save the current exercise before starting another one.", "Сохраните текущее упражнение перед началом другого."))
                .setPositiveButton(a.t("Open current exercise", "Открыть текущее упражнение"), (d, w) -> exercise(active, a::session))
                .setNegativeButton(a.t("Cancel", "Отмена"), null).show();
            return;
        }
        if (active.isEmpty()) a.startExercise(name);
        exercise(name, () -> group(group));
    }

    private void exerciseCard(String name, String detail, Runnable click) {
        ExerciseCatalog.Exercise known = ExerciseCatalog.find(name);
        LinearLayout row = new LinearLayout(a); row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(a.dp(10), a.dp(6), a.dp(14), a.dp(6)); row.setBackground(a.shape(0xffffffff, 12));
        BodyView image = new BodyView(a, ignored -> {});
        JSONObject custom = a.customEditor.find(name);
        String selectedMuscles = custom != null ? custom.optString("muscles", "") : known != null ? known.muscles : "";
        if (selectedMuscles.isEmpty() && custom != null) selectedMuscles = android.text.TextUtils.join(", ", ExerciseCatalog.group(custom.optString("group")).parts);
        image.highlightMuscles(selectedMuscles);
        image.setContentDescription(a.t("Muscles: ", "Мышцы: ") + muscleNames(selectedMuscles));
        row.addView(image, new LinearLayout.LayoutParams(a.dp(64), a.dp(90)));
        ExerciseMotion motion = ExerciseMotion.of(name);
        if (motion != null) {
            ExerciseAnimationView demonstration = new ExerciseAnimationView(a, motion);
            demonstration.setClickable(false);
            demonstration.setFocusable(false);
            demonstration.setBackground(a.shape(0xfffff6d7, 10));
            demonstration.setContentDescription(a.t("Exercise movement: ", "Как выполняется упражнение: ") + ExerciseCatalog.display(name, a.ru));
            LinearLayout.LayoutParams demoSize = new LinearLayout.LayoutParams(a.dp(76), a.dp(90));
            demoSize.setMargins(a.dp(4), 0, 0, 0);
            row.addView(demonstration, demoSize);
        }
        android.graphics.Bitmap picture = a.exercisePicture(name, a.dp(76));
        if (picture != null) {
            android.widget.ImageView pic = new android.widget.ImageView(a); pic.setImageBitmap(picture); pic.setContentDescription(a.t("Exercise picture", "Картинка упражнения"));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(a.dp(76), a.dp(76)); size.setMargins(a.dp(4),0,0,0); row.addView(pic,size);
        } else if (custom != null) {
            EquipmentIcon icon = new EquipmentIcon(a, custom.optString("icon", "machine"));
            icon.setBackground(a.shape(0xfffff6d7, 10)); icon.setContentDescription(a.t("Equipment icon", "Значок оборудования"));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(a.dp(76), a.dp(90)); size.setMargins(a.dp(4),0,0,0); row.addView(icon,size);
        }
        LinearLayout labels = new LinearLayout(a); labels.setOrientation(LinearLayout.VERTICAL); labels.setPadding(a.dp(10), 0, 0, 0);
        TextView title = new TextView(a), desc = new TextView(a); title.setText(ExerciseCatalog.display(name, a.ru)); a.equipmentIcon(title,custom==null?EquipmentIcon.infer(name):custom.optString("icon","machine")); title.setTextSize(16); title.setTypeface(null, 1); title.setTextColor(Charts.INK);
        desc.setText((selectedMuscles.isEmpty() ? "" : muscleNames(selectedMuscles) + "\n") + detail); desc.setTextSize(14); desc.setTextColor(Charts.MUTED);
        labels.addView(title); labels.addView(desc); row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, a.dp(4), 0, a.dp(4)); a.root.addView(row, lp);
        a.pressable(row); row.setOnClickListener(v -> click.run());
    }

    // ---- One exercise --------------------------------------------------------------------------

    void exercise(String name, Runnable from) {
        boolean active = name.equals(a.prefs.getString("exercise_active", "")) && a.prefs.getLong("session_start", 0) > 0;
        if (active) { activeExercise(name, from); return; }
        a.page(ExerciseCatalog.display(name, a.ru));
        a.own();
        a.backTo = from;
        int currentRating = rating(name);
        a.text(a.t("Your rating: ", "Ваша оценка: ") + (currentRating > 0 ? a.t("Liked", "Нравится") : currentRating < 0 ? a.t("Disliked", "Не нравится") : a.t("Not rated", "Нет оценки")));
        a.root.addView(ratingRow(name, from, 56, 52, 24));
        JSONObject customItem = a.customEditor.find(name);
        List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
        TrainingStats.Day last = days.isEmpty() ? null : days.get(days.size() - 1), best = TrainingStats.best(days);
        demo(name, customItem);
        heading(a.t("Last training", "Последняя тренировка"));
        if (last == null) a.text(a.t("Nothing logged yet. Your first entry will appear here.", "Записей пока нет. Здесь появится первая запись."));
        else { lastCard(last); summary(days, last, best); }
        heading(a.t("New entry", "Новая запись"));
        EditText[] f = entryFields(name, last, false);
        a.text(a.t("The working weight is filled in next time. Add a maximum only if you lifted heavier today.",
            "Рабочий вес подставится в следующий раз. Максимум укажите, только если сегодня поднимали больше."));
        a.button(a.t("Save exercise", "Сохранить упражнение"), () -> save(name, from, best == null ? 0 : best.top, f[0], f[1], f[2], f[3]));
        history(days, best);
        a.back();
    }

    /** During a workout: client, exercise, timer, last result, the entry and Done fit on one screen; the rest is below. */
    private void activeExercise(String name, Runnable from) {
        a.page("");
        a.own();
        a.backTo = from;
        JSONObject customItem = a.customEditor.find(name);
        List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
        TrainingStats.Day last = days.isEmpty() ? null : days.get(days.size() - 1), best = TrainingStats.best(days);
        if (a.trainerUi && !a.traineeId.isEmpty()) {
            TextView who = new TextView(a); who.setText("👤 " + a.traineeName(a.traineeId)); who.setTextSize(20); who.setTypeface(null, 1); who.setTextColor(Charts.INK);
            a.root.addView(who);
        }
        LinearLayout top = new LinearLayout(a); top.setGravity(Gravity.CENTER_VERTICAL); top.setPadding(0, a.dp(8), 0, a.dp(4));
        TextView title = new TextView(a); title.setText(ExerciseCatalog.display(name, a.ru)); a.exerciseIcon(title, name);
        title.setTextSize(20); title.setTypeface(null, 1); title.setTextColor(0xff151515); title.setMaxLines(2);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(ratingRow(name, from, 42, 40, 18));
        a.root.addView(top);

        LinearLayout clock = new LinearLayout(a); clock.setGravity(Gravity.CENTER_VERTICAL);
        TextView timer = new TextView(a); timer.setText(a.formatMillis(a.exerciseMillis())); timer.setTextSize(30); timer.setTypeface(null, 1); timer.setTextColor(Charts.GREEN);
        clock.addView(timer, new LinearLayout.LayoutParams(0, -2, 1));
        boolean running = a.prefs.getLong("exercise_running_since", 0) > 0;
        TextView pause = new TextView(a); pause.setText(running ? a.t("⏸ Pause", "⏸ Пауза") : a.t("▶ Resume", "▶ Дальше"));
        pause.setTextSize(16); pause.setTypeface(null, 1); pause.setTextColor(0xff111111); pause.setGravity(Gravity.CENTER); pause.setPadding(a.dp(14), 0, a.dp(14), 0);
        pause.setBackground(a.shape(0xffffd21c, 12)); a.pressable(pause);
        pause.setOnClickListener(v -> { if (running) a.pauseExercise(); else a.resumeExercise(); exercise(name, from); });
        clock.addView(pause, new LinearLayout.LayoutParams(-2, a.dp(44)));
        a.root.addView(clock);
        a.timerTick = new Runnable() { public void run() { timer.setText(a.formatMillis(a.exerciseMillis())); a.timerHandler.postDelayed(this, 1000); } };
        a.timerHandler.postDelayed(a.timerTick, 1000);

        TextView previous = new TextView(a); previous.setTextSize(15); previous.setTextColor(Charts.MUTED); previous.setPadding(0, a.dp(4), 0, a.dp(4));
        if (last == null) previous.setText(a.t("Last: first time", "Прошлый раз: впервые"));
        else {
            JSONObject o = last.records.get(last.records.size() - 1);
            previous.setText(a.t("Last", "Прошлый раз") + " (" + Charts.shortDate(TrainingStats.parse(last.date), a.ru) + "): " + sets(o)
                + (best != null && best.top > TrainingStats.top(o, lb()) ? "  ·  " + a.t("top ", "рекорд ") + weight(best.top) : ""));
        }
        a.root.addView(previous);

        EditText[] f = entryFields(name, last, true);
        Button done = new Button(a); done.setText(a.t("✓ Done", "✓ Готово")); done.setAllCaps(false); done.setTextSize(18); done.setTypeface(null, 1);
        done.setTextColor(0xffffffff); done.setBackground(a.shape(Charts.GREEN, 14)); a.pressable(done);
        done.setOnClickListener(v -> save(name, from, best == null ? 0 : best.top, f[0], f[1], f[2], f[3]));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, a.dp(54)); lp.setMargins(0, a.dp(8), 0, a.dp(4));
        a.root.addView(done, lp);

        demo(name, customItem);
        if (last != null) { heading(a.t("Last training", "Последняя тренировка")); lastCard(last); summary(days, last, best); }
        history(days, best);
        a.back();
    }

    private LinearLayout ratingRow(String name, Runnable from, int w, int h, int size) {
        int currentRating = rating(name);
        LinearLayout ratingButtons = new LinearLayout(a);
        for (int value : new int[]{1, -1}) {
            TextView icon = new TextView(a); icon.setText(value > 0 ? "👍" : "👎"); icon.setTextSize(size); icon.setGravity(Gravity.CENTER);
            icon.setContentDescription(value > 0 ? a.t("Like exercise", "Нравится упражнение") : a.t("Dislike exercise", "Не нравится упражнение"));
            icon.setSelected(currentRating == value); icon.setBackground(a.shape(currentRating == value ? 0xffffd21c : 0xfff4ebcf, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(a.dp(w), a.dp(h)); lp.setMargins(value > 0 ? 0 : a.dp(6), 0, w < 50 ? 0 : a.dp(10), 0); ratingButtons.addView(icon, lp);
            icon.setOnClickListener(v -> { setRating(name, value); exercise(name, from); });
        }
        return ratingButtons;
    }

    private void demo(String name, JSONObject customItem) {
        ExerciseMotion motion = ExerciseMotion.of(name);
        if (motion == null) return;
        ExerciseAnimationView demo = new ExerciseAnimationView(a, motion);
        demo.setBackground(a.shape(0xffffffff, 12));
        demo.setContentDescription(a.t("Animation showing how to do ", "Анимация: как выполнять упражнение ") + ExerciseCatalog.display(name, a.ru)
            + a.t(". Tap to pause.", ". Нажмите, чтобы приостановить."));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, a.dp(200));
        lp.setMargins(0, a.dp(4), 0, a.dp(4));
        a.root.addView(demo, lp);
        ExerciseCatalog.Exercise known = ExerciseCatalog.find(name);
        TextView works = new TextView(a);
        works.setText(a.t("● Works: ", "● Работают: ") + muscleNames(customItem != null ? customItem.optString("muscles", known.muscles) : known.muscles));
        works.setTextSize(15); works.setTextColor(0xff735400); works.setTypeface(null, 1);
        works.setPadding(a.dp(4), a.dp(2), 0, 0);
        a.root.addView(works);
    }

    private void lastCard(TrainingStats.Day last) {
        StringBuilder lines = new StringBuilder();
        for (JSONObject o : last.records) lines.append(lines.length() > 0 ? "\n" : "").append(sets(o));
        card(when(last.date), lines.toString(), null);
    }

    private void summary(List<TrainingStats.Day> days, TrainingStats.Day last, TrainingStats.Day best) {
        heading(a.t("Summary", "Итоги"));
        tiles(new String[][]{
            {best == null ? "—" : weight(best.top), a.t("Top weight", "Лучший вес") + (best == null ? "" : "\n" + Charts.shortDate(TrainingStats.parse(best.date), a.ru))},
            {weight(last.working), a.t("Working weight", "Рабочий вес")},
            {String.valueOf(days.size()), a.t("Trainings", "Тренировок")}});
    }

    private EditText[] entryFields(String name, TrainingStats.Day last, boolean compact) {
        JSONObject previous = last == null ? null : last.records.get(last.records.size() - 1);
        double step = lb() ? 5 : 2.5;
        stepperCompact = compact;
        EditText sets = stepper(a.t("Sets", "Подходы"), previous == null ? "3" : previous.optString("sets"), "", 1, null);
        EditText reps = stepper(compact ? a.t("Repeats", "Повторы") : a.t("Repeats per set", "Повторы в подходе"), previous == null ? "10" : FreeTraining.firstNumber(previous.optString("reps")), "", 1, null);
        EditText work = stepper((compact ? a.t("Weight, ", "Вес, ") : a.t("Working weight, ", "Рабочий вес, ")) + unit(), previous == null || last.working <= 0 ? "" : TrainingStats.format(TrainingStats.working(previous, lb())), "0", step, null);
        EditText max = stepper((compact ? a.t("Max, ", "Макс., ") : a.t("Maximum weight, ", "Максимальный вес, ")) + unit(), "", a.t("optional", "необяз."), step, work);
        stepperCompact = false;
        if (compact) { draft(name, "sets", sets); draft(name, "reps", reps); draft(name, "work", work); draft(name, "max", max); }
        return new EditText[]{sets, reps, work, max};
    }

    private void history(List<TrainingStats.Day> days, TrainingStats.Day best) {
        if (best != null) {
            heading(a.t("Progress", "Прогресс"));
            chart(240, (c, v) -> Charts.progress(c, v.getWidth(), v.getHeight(), a.dp(100) / 100f, "", days, unit(), a.ru),
                a.t("Weight over time, top ", "Вес по времени, лучший ") + weight(best.top));
        }
        if (days.size() > 1) {
            heading(a.t("Earlier trainings", "Предыдущие тренировки"));
            for (int i = days.size() - 2; i >= Math.max(0, days.size() - 6); i--) {
                StringBuilder lines = new StringBuilder();
                for (JSONObject o : days.get(i).records) lines.append(lines.length() > 0 ? "\n" : "").append(sets(o));
                card(when(days.get(i).date), lines.toString(), null);
            }
        }
    }

    private void draft(String name, String key, EditText input) {
        String prefix = "draft:" + name + ":" + key;
        if (a.prefs.contains(prefix)) input.setText(a.prefs.getString(prefix, ""));
        android.content.SharedPreferences owner = a.prefs;
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { owner.edit().putString(prefix, s.toString()).apply(); }
            public void afterTextChanged(android.text.Editable e) {}
        });
    }

    /** Muscles of an exercise: the trainer's own choice, the catalogue's, or those of its earlier records. */
    String musclesOf(String name) {
        ExerciseCatalog.Exercise known = ExerciseCatalog.find(name);
        String muscles = known == null ? "" : known.muscles;
        JSONObject edited = a.customEditor.find(name);
        if (edited != null) { muscles=edited.optString("muscles", ""); if(muscles.isEmpty()) muscles=android.text.TextUtils.join(", ", ExerciseCatalog.group(edited.optString("group")).parts); }
        if (known == null && customGroup(name).isEmpty()) for (TrainingStats.Day d : TrainingStats.days(a.entries, name, lb()))
            for (JSONObject o : d.records) if (!o.optString("muscles").isEmpty()) muscles = o.optString("muscles");
        return muscles;
    }

    private void save(String name, Runnable from, double record, EditText sets, EditText reps, EditText work, EditText max) {
        double s = value(sets), r = value(reps), w = value(work), m = value(max);
        if (s < 1 || r < 1 || s != Math.rint(s) || r != Math.rint(r)) { a.toast(a.t("Enter whole numbers of sets and repeats", "Введите целое число подходов и повторов")); return; }
        if (m > 0 && m < w) { a.toast(a.t("The maximum cannot be lower than the working weight", "Максимум не может быть меньше рабочего веса")); return; }
        String muscles = musclesOf(name);
        try {
            JSONObject o = new JSONObject();
            o.put("type", "strength"); o.put("name", name); o.put("muscles", muscles);
            o.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
            o.put("sets", TrainingStats.format(s)); o.put("reps", TrainingStats.format(r));
            o.put("weight", plain(w)); o.put("max_weight", m > 0 ? plain(m) : "");
            o.put("unit", lb() ? "lb" : "kg");
            String equipmentId=a.prefs.getString("selected_equipment_id", ""); if (!equipmentId.isEmpty()) { o.put("equipment_id", equipmentId); o.put("equipment", a.prefs.getString("selected_equipment_name", "")); }
            if (name.equals(a.prefs.getString("exercise_active", ""))) { o.put("duration_seconds", a.exerciseMillis() / 1000); o.put("start_millis",a.prefs.getLong("exercise_started_at",System.currentTimeMillis())); o.put("end_millis",System.currentTimeMillis()); }
            a.entries.put(o);
            a.persist();
        } catch (JSONException e) { a.toast(a.t("Could not save", "Не удалось сохранить")); return; }
        a.prefs.edit().remove("selected_equipment_id").remove("selected_equipment_name").apply();
        a.workflow.markDone(name);
        a.event("Exercise saved");
        double top = Math.max(w, m);
        a.toast(record > 0 && top > record + .05 ? a.t("Saved. New top weight: ", "Сохранено. Новый рекорд: ") + weight(top) : a.t("Saved", "Сохранено"));
        if (name.equals(a.prefs.getString("exercise_active", ""))) { android.content.SharedPreferences.Editor edit=a.prefs.edit(); for (String key : new String[]{"sets","reps","work","max"}) edit.remove("draft:"+name+":"+key); edit.apply(); a.clearExercise(); a.session(); }
        else exercise(name, from);
    }
    /** "Quadriceps, Glutes" in the app language. */
    private String muscleNames(String muscles) {
        if (!a.ru) return muscles;
        StringBuilder out = new StringBuilder();
        for (String m : muscles.split(",\\s*")) {
            String name = m;
            for (ExerciseCatalog.Group g : ExerciseCatalog.GROUPS)
                for (int i = 0; i < g.parts.length; i++) if (g.parts[i].equals(m)) name = g.partsRu[i];
            out.append(out.length() > 0 ? ", " : "").append(name);
        }
        return out.toString();
    }
    private static double value(EditText e) { return TrainingStats.number(e.getText().toString()); }
    private static String plain(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }

    // ---- Statistics and log --------------------------------------------------------------------

    void statistics() {
        long now = System.currentTimeMillis();
        a.page(a.t("Statistics", "Статистика"));
        sampleNote();
        List<String> names = TrainingStats.logged(a.entries, null);
        double[] weeks = TrainingStats.weeklyVolume(a.entries, 12, now, lb());
        int[] groupSets = TrainingStats.setsByGroup(a.entries, 30, now);
        int total = 0;
        for (int n : groupSets) total += n;
        if (a.entries.length() == 0) a.text(a.t("No entries yet. Log an exercise to see your statistics.", "Записей пока нет. Запишите упражнение, чтобы увидеть статистику."));
        else {
            heading(a.t("Last 30 days", "Последние 30 дней"));
            tiles(new String[][]{
                {String.valueOf(TrainingStats.trainingDays(a.entries, 30, now)), a.t("Training days", "Дней тренировок")},
                {String.valueOf(total), a.t("Sets", "Подходов")},
                {Charts.compact(weeks[weeks.length - 1]) + " " + unit(), a.t("Lifted this week", "Поднято за неделю")}});
        }
        if (!names.isEmpty()) {
            heading(a.t("Weight lifted per week, ", "Поднятый вес по неделям, ") + unit());
            chart(190, (c, v) -> Charts.weeks(c, v.getWidth(), v.getHeight(), a.dp(100) / 100f, weeks, now, a.ru),
                a.t("Weight lifted per week over 12 weeks", "Поднятый вес по неделям за 12 недель"));
            heading(a.t("Sets per muscle group, 30 days", "Подходы по группам мышц, 30 дней"));
            chart(216, (c, v) -> Charts.groups(c, v.getWidth(), v.getHeight(), a.dp(100) / 100f, groupSets, a.ru),
                a.t("Sets per muscle group in 30 days", "Подходы по группам мышц за 30 дней"));
            heading(a.t("Top weights", "Лучшие веса"));
            int shown = 0;
            for (String name : names) {
                TrainingStats.Day best = TrainingStats.best(TrainingStats.days(a.entries, name, lb()));
                if (best == null) continue;
                card(ExerciseCatalog.display(name, a.ru) + "  ·  " + weight(best.top), when(best.date), () -> exercise(name, this::statistics));
                LinearLayout cardBox=(LinearLayout)a.root.getChildAt(a.root.getChildCount()-1);a.exerciseIcon((TextView)cardBox.getChildAt(0),name);
                if (++shown == 6) break;
            }
        }
        a.secondary(a.t("Training log", "Журнал тренировок"), () -> log(40));
        a.secondary(a.t("All progress charts", "Все графики прогресса"), a::chart);
        a.secondary(a.t("Muscle history", "История мышц"), a::map);
        a.secondary(a.t("Export CSV", "Экспорт CSV"), () -> a.export(20, "text/csv", "log-my-gym-history.csv"));
        a.secondary(a.t("Export chart image", "Экспорт графика"), () -> a.export(21, "image/png", "log-my-gym-progress.png"));
        a.back();
    }

    void sampleNote() {
        if (!SampleData.present(a.entries)) return;
        card(a.t("Sample data is included", "Добавлены тестовые данные"), a.t("Tap to remove it. Your own records stay.", "Нажмите, чтобы удалить. Ваши записи останутся."), () -> {
            a.entries = SampleData.without(a.entries);
            a.persist();
            a.event("Sample data removed");
            statistics();
        });
    }

    void log(int limit) {
        a.page(a.t("Training log", "Журнал тренировок"));
        a.backTo = this::statistics;
        if (a.entries.length() == 0) a.text(a.t("No entries yet.", "Записей пока нет."));
        String day = "";
        int from = a.entries.length() - 1, to = Math.max(0, a.entries.length() - limit);
        for (int i = from; i >= to; i--) {
            int index = i;
            JSONObject o = a.entries.optJSONObject(i);
            if (o == null) continue;
            if (!TrainingStats.day(o).equals(day)) heading(when(day = TrainingStats.day(o)));
            String type = o.optString("type"), time = o.optString("date").length() > 11 ? o.optString("date").substring(11) + "  " : "";
            String detail = type.equals("session") ? o.optLong("duration_seconds") / 60 + a.t(" min · ", " мин · ") + o.optString("intensity") + (o.optString("goal").isEmpty() ? "" : " · " + o.optString("goal"))
                : type.equals("strength") ? sets(o)
                : type.equals("cardio") ? o.optString("duration") + a.t(" min", " мин") + (o.optString("calories").isEmpty() ? "" : " · " + o.optString("calories") + a.t(" kcal", " ккал"))
                : o.optString("calories") + a.t(" kcal", " ккал");
            String title = type.equals("daily") ? a.t("Daily calories burned", "Сожжено калорий за день") : ExerciseCatalog.display(o.optString("name"), a.ru);
            if (type.equals("strength") && !o.optString("equipment").isEmpty()) detail += " · " + o.optString("equipment");
            card(time + title + (o.optBoolean("sample") ? a.t("  (sample)", "  (тест)") : ""), detail, () -> a.recordMenu(o, index, () -> log(limit)));
            if(type.equals("strength")){LinearLayout cardBox=(LinearLayout)a.root.getChildAt(a.root.getChildCount()-1);a.exerciseIcon((TextView)cardBox.getChildAt(0),o.optString("name"));}
        }
        if (to > 0) a.secondary(a.t("Show older", "Показать более ранние"), () -> log(limit + 80));
        a.back();
    }

    // ---- Building blocks -----------------------------------------------------------------------

    private void heading(String s) {
        TextView v = new TextView(a);
        v.setText(s); v.setTextSize(18); v.setTypeface(null, 1); v.setTextColor(Charts.INK);
        v.setPadding(0, a.dp(18), 0, a.dp(6));
        a.root.addView(v);
    }

    void card(String title, String detail, Runnable click) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        box.setMinimumHeight(a.dp(56));
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(a.shape(0xffffffff, 12));
        TextView t = new TextView(a), d = new TextView(a);
        t.setText(title); t.setTextSize(16); t.setTypeface(null, 1); t.setTextColor(Charts.INK);
        d.setText(detail); d.setTextSize(15); d.setTextColor(Charts.MUTED); d.setPadding(0, a.dp(2), 0, 0);
        box.addView(t); box.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(4), 0, a.dp(4));
        a.root.addView(box, lp);
        if (click != null) { a.pressable(box); box.setOnClickListener(v -> click.run()); }
    }

    private void tiles(String[][] items) {
        LinearLayout row = new LinearLayout(a);
        for (int i = 0; i < items.length; i++) {
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(a.dp(10), a.dp(12), a.dp(10), a.dp(12));
            box.setBackground(a.shape(i == 0 ? Charts.GREEN : 0xfff4ebcf, 12));
            TextView n = new TextView(a), l = new TextView(a);
            n.setText(items[i][0]); n.setTextSize(20); n.setTypeface(null, 1); n.setTextColor(i == 0 ? 0xffffffff : Charts.INK);
            l.setText(items[i][1]); l.setTextSize(13); l.setTextColor(i == 0 ? 0xffffffff : Charts.MUTED);
            box.addView(n); box.addView(l);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.setMargins(i == 0 ? 0 : a.dp(4), 0, i == items.length - 1 ? 0 : a.dp(4), 0);
            row.addView(box, lp);
        }
        a.root.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Label, minus, number, plus. An empty field starts counting from the value of base, if given. */
    private boolean stepperCompact;
    EditText stepper(String label, String value, String hint, double step, EditText base) {
        int size = stepperCompact ? 44 : 48;
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(a);
        name.setText(label); name.setTextSize(16); name.setTextColor(Charts.INK);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        EditText e = new EditText(a);
        e.setSingleLine(true); e.setGravity(Gravity.CENTER); e.setTextSize(18); e.setPadding(0, 0, 0, 0);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | (step == 1 ? 0 : InputType.TYPE_NUMBER_FLAG_DECIMAL));
        e.setHint(hint); e.setText(value); e.setSelectAllOnFocus(true);
        e.setContentDescription(label);
        e.setBackground(a.shape(0xffffffff, 12));
        row.addView(round("−", label, () -> change(e, -step, base)), new LinearLayout.LayoutParams(a.dp(size), a.dp(size)));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(a.dp(82), a.dp(size));
        middle.setMargins(a.dp(6), 0, a.dp(6), 0);
        row.addView(e, middle);
        row.addView(round("+", label, () -> change(e, step, base)), new LinearLayout.LayoutParams(a.dp(size), a.dp(size)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(stepperCompact ? 3 : 5), 0, a.dp(stepperCompact ? 3 : 5));
        a.root.addView(row, lp);
        return e;
    }
    private void change(EditText e, double by, EditText base) {
        double now = e.getText().toString().trim().isEmpty() && base != null ? value(base) : value(e);
        e.setText(plain(Math.max(Math.abs(by) == 1 ? 1 : 0, now + by)));
    }
    private View round(String sign, String label, Runnable f) {
        TextView v = new TextView(a);
        v.setText(sign); v.setTextSize(24); v.setGravity(Gravity.CENTER); v.setTextColor(Charts.GREEN);
        v.setContentDescription(label + " " + sign);
        v.setBackground(a.shape(0xfff4ebcf, 12));
        a.pressable(v);
        v.setOnClickListener(w -> f.run());
        return v;
    }

    void chart(int height, BiConsumer<Canvas, View> draw, String description) {
        View v = new View(a) {
            @Override protected void onDraw(Canvas c) { super.onDraw(c); draw.accept(c, this); }
        };
        v.setBackground(a.shape(0xffffffff, 12));
        v.setClipToOutline(true);
        v.setContentDescription(description);
        a.root.addView(v, new LinearLayout.LayoutParams(-1, a.dp(height)));
    }
}
