package com.dawoyan.trainme;

import android.graphics.Canvas;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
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
        double top = TrainingStats.top(o, lb()), working = TrainingStats.working(o, lb());
        String s = o.optString("sets") + " × " + o.optString("reps") + "  ·  " + weight(working);
        return top > working ? s + "  ·  " + a.t("max ", "макс. ") + weight(top) : s;
    }

    // ---- Muscle group --------------------------------------------------------------------------

    void body() {
        a.page(a.t("Choose a muscle group", "Выберите группу мышц"));
        a.text(a.t("Tap a muscle on the body, or use the list below.", "Нажмите на мышцу или выберите группу в списке."));
        BodyView body = new BodyView(a, this::group);
        body.setContentDescription(a.t("Human body, front and back. The same groups are listed below.", "Тело человека спереди и сзади. Те же группы есть в списке ниже."));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, a.dp(14));
        a.root.addView(body, lp);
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

    // ---- Exercises of a group ------------------------------------------------------------------

    void group(String id) {
        ExerciseCatalog.Group g = ExerciseCatalog.group(id);
        a.page(g.title(a.ru));
        a.backTo = this::body;
        a.text(a.t("Choose an exercise.", "Выберите упражнение."));
        List<String> names = TrainingStats.logged(a.entries, id);
        for (ExerciseCatalog.Exercise e : ExerciseCatalog.inGroup(id)) if (!names.contains(e.en)) names.add(e.en);
        for (String name : names) {
            List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
            String detail = a.t("Not logged yet", "Записей пока нет");
            if (!days.isEmpty()) {
                TrainingStats.Day best = TrainingStats.best(days);
                detail = when(days.get(days.size() - 1).date) + (best == null ? "" : "\n" + a.t("Top weight ", "Лучший вес ") + weight(best.top));
            }
            card(ExerciseCatalog.display(name, a.ru), detail, () -> exercise(name, () -> group(id)));
        }
        a.secondary(a.t("Another exercise", "Другое упражнение"), () -> {
            a.scanKey = ""; a.scanSuggestion = "";
            a.form("strength", null);
            a.muscles.setText(android.text.TextUtils.join(", ", g.parts));
            a.backTo = () -> group(id);
        });
        a.back();
    }

    // ---- One exercise --------------------------------------------------------------------------

    void exercise(String name, Runnable from) {
        a.page(ExerciseCatalog.display(name, a.ru));
        a.backTo = from;
        List<TrainingStats.Day> days = TrainingStats.days(a.entries, name, lb());
        TrainingStats.Day last = days.isEmpty() ? null : days.get(days.size() - 1), best = TrainingStats.best(days);

        ExerciseMotion motion = ExerciseMotion.of(name);
        if (motion != null) {
            ExerciseAnimationView demo = new ExerciseAnimationView(a, motion);
            demo.setBackground(a.shape(0xffffffff, 12));
            demo.setContentDescription(a.t("Animation showing how to do ", "Анимация: как выполнять упражнение ") + ExerciseCatalog.display(name, a.ru)
                + a.t(". Tap to pause.", ". Нажмите, чтобы приостановить."));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, a.dp(200));
            lp.setMargins(0, a.dp(4), 0, a.dp(4));
            a.root.addView(demo, lp);
            ExerciseCatalog.Exercise known = ExerciseCatalog.find(name);
            TextView works = new TextView(a);
            works.setText(a.t("● Works: ", "● Работают: ") + muscleNames(known.muscles));
            works.setTextSize(15); works.setTextColor(0xffc4501b); works.setTypeface(null, 1);
            works.setPadding(a.dp(4), a.dp(2), 0, 0);
            a.root.addView(works);
        }

        heading(a.t("Last training", "Последняя тренировка"));
        if (last == null) a.text(a.t("Nothing logged yet. Your first entry will appear here.", "Записей пока нет. Здесь появится первая запись."));
        else {
            StringBuilder lines = new StringBuilder();
            for (JSONObject o : last.records) lines.append(lines.length() > 0 ? "\n" : "").append(sets(o));
            card(when(last.date), lines.toString(), null);
            heading(a.t("Summary", "Итоги"));
            tiles(new String[][]{
                {best == null ? "—" : weight(best.top), a.t("Top weight", "Лучший вес") + (best == null ? "" : "\n" + Charts.shortDate(TrainingStats.parse(best.date), a.ru))},
                {weight(last.working), a.t("Working weight", "Рабочий вес")},
                {String.valueOf(days.size()), a.t("Trainings", "Тренировок")}});
        }

        heading(a.t("New entry", "Новая запись"));
        JSONObject previous = last == null ? null : last.records.get(last.records.size() - 1);
        double step = lb() ? 5 : 2.5;
        EditText sets = stepper(a.t("Sets", "Подходы"), previous == null ? "3" : previous.optString("sets"), "", 1, null);
        EditText reps = stepper(a.t("Repeats per set", "Повторы в подходе"), previous == null ? "10" : previous.optString("reps"), "", 1, null);
        EditText work = stepper(a.t("Working weight, ", "Рабочий вес, ") + unit(), previous == null || last.working <= 0 ? "" : TrainingStats.format(TrainingStats.working(previous, lb())), "0", step, null);
        EditText max = stepper(a.t("Maximum weight, ", "Максимальный вес, ") + unit(), "", a.t("optional", "необяз."), step, work);
        a.text(a.t("The working weight is filled in next time. Add a maximum only if you lifted heavier today.",
            "Рабочий вес подставится в следующий раз. Максимум укажите, только если сегодня поднимали больше."));
        a.button(a.t("Save exercise", "Сохранить упражнение"), () -> save(name, from, best == null ? 0 : best.top, sets, reps, work, max));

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
        a.back();
    }

    private void save(String name, Runnable from, double record, EditText sets, EditText reps, EditText work, EditText max) {
        double s = value(sets), r = value(reps), w = value(work), m = value(max);
        if (s < 1 || r < 1 || s != Math.rint(s) || r != Math.rint(r)) { a.toast(a.t("Enter whole numbers of sets and repeats", "Введите целое число подходов и повторов")); return; }
        if (m > 0 && m < w) { a.toast(a.t("The maximum cannot be lower than the working weight", "Максимум не может быть меньше рабочего веса")); return; }
        ExerciseCatalog.Exercise known = ExerciseCatalog.find(name);
        String muscles = known == null ? "" : known.muscles;
        if (known == null) for (TrainingStats.Day d : TrainingStats.days(a.entries, name, lb()))
            for (JSONObject o : d.records) if (!o.optString("muscles").isEmpty()) muscles = o.optString("muscles");
        try {
            JSONObject o = new JSONObject();
            o.put("type", "strength"); o.put("name", name); o.put("muscles", muscles);
            o.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
            o.put("sets", TrainingStats.format(s)); o.put("reps", TrainingStats.format(r));
            o.put("weight", plain(w)); o.put("max_weight", m > 0 ? plain(m) : "");
            o.put("unit", lb() ? "lb" : "kg");
            a.entries.put(o);
            a.persist();
        } catch (JSONException e) { a.toast(a.t("Could not save", "Не удалось сохранить")); return; }
        a.event("Exercise saved");
        double top = Math.max(w, m);
        a.toast(record > 0 && top > record + .05 ? a.t("Saved. New top weight: ", "Сохранено. Новый рекорд: ") + weight(top) : a.t("Saved", "Сохранено"));
        exercise(name, from);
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
            card(time + title + (o.optBoolean("sample") ? a.t("  (sample)", "  (тест)") : ""), detail, () -> a.recordMenu(o, index, () -> log(limit)));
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
            box.setBackground(a.shape(i == 0 ? Charts.GREEN : 0xffe6efea, 12));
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
    private EditText stepper(String label, String value, String hint, double step, EditText base) {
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
        row.addView(round("−", label, () -> change(e, -step, base)), new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(a.dp(82), a.dp(48));
        middle.setMargins(a.dp(6), 0, a.dp(6), 0);
        row.addView(e, middle);
        row.addView(round("+", label, () -> change(e, step, base)), new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, a.dp(5), 0, a.dp(5));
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
        v.setBackground(a.shape(0xffe6efea, 12));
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
