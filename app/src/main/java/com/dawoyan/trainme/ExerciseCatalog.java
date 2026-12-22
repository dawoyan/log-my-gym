package com.dawoyan.trainme;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Muscle groups and the exercises offered for each of them. Plain Java, no Android dependencies. */
final class ExerciseCatalog {
    private ExerciseCatalog() {}

    /** A tappable area of the body. Its parts are the detailed muscle names stored in each record. */
    static final class Group {
        final String id, en, ru;
        final String[] parts, partsRu;
        Group(String id, String en, String ru, String[] parts, String[] partsRu) {
            this.id = id; this.en = en; this.ru = ru; this.parts = parts; this.partsRu = partsRu;
        }
        String title(boolean russian) { return russian ? ru : en; }
    }

    static final class Exercise {
        final String group, en, ru, muscles;
        Exercise(String group, String en, String ru, String muscles) {
            this.group = group; this.en = en; this.ru = ru; this.muscles = muscles;
        }
    }

    static final Group[] GROUPS = {
        new Group("legs", "Legs", "Ноги",
            new String[]{"Quadriceps", "Hamstrings", "Glutes", "Calves"},
            new String[]{"Квадрицепсы", "Бицепс бедра", "Ягодицы", "Икры"}),
        new Group("chest", "Chest", "Грудь", new String[]{"Chest"}, new String[]{"Грудь"}),
        new Group("back", "Back", "Спина", new String[]{"Back"}, new String[]{"Спина"}),
        new Group("shoulders", "Shoulders", "Плечи", new String[]{"Shoulders"}, new String[]{"Плечи"}),
        new Group("arms", "Arms", "Руки", new String[]{"Biceps", "Triceps"}, new String[]{"Бицепс", "Трицепс"}),
        new Group("core", "Core", "Пресс", new String[]{"Abdominals"}, new String[]{"Пресс"}),
    };

    static final Exercise[] EXERCISES = {
        new Exercise("legs", "Squats", "Приседания", "Quadriceps, Glutes"),
        new Exercise("legs", "Leg press", "Жим ногами", "Quadriceps, Glutes"),
        new Exercise("legs", "Romanian deadlift", "Румынская тяга", "Hamstrings, Glutes"),
        new Exercise("legs", "Lunges", "Выпады", "Quadriceps, Glutes"),
        new Exercise("legs", "Leg extension", "Разгибание ног", "Quadriceps"),
        new Exercise("legs", "Leg curl", "Сгибание ног", "Hamstrings"),
        new Exercise("legs", "Hip thrust", "Ягодичный мост", "Glutes"),
        new Exercise("legs", "Calf raise", "Подъём на носки", "Calves"),
        new Exercise("chest", "Bench press", "Жим лёжа", "Chest, Triceps"),
        new Exercise("chest", "Incline dumbbell press", "Жим гантелей на наклонной", "Chest, Shoulders"),
        new Exercise("chest", "Chest fly", "Разведение гантелей", "Chest"),
        new Exercise("chest", "Cable crossover", "Сведение в кроссовере", "Chest"),
        new Exercise("chest", "Push-ups", "Отжимания", "Chest, Triceps"),
        new Exercise("back", "Deadlift", "Становая тяга", "Back, Hamstrings, Glutes"),
        new Exercise("back", "Pull-ups", "Подтягивания", "Back, Biceps"),
        new Exercise("back", "Lat pulldown", "Тяга верхнего блока", "Back, Biceps"),
        new Exercise("back", "Barbell row", "Тяга штанги в наклоне", "Back, Biceps"),
        new Exercise("back", "Seated cable row", "Тяга нижнего блока", "Back"),
        new Exercise("shoulders", "Overhead press", "Жим над головой", "Shoulders, Triceps"),
        new Exercise("shoulders", "Lateral raise", "Махи в стороны", "Shoulders"),
        new Exercise("shoulders", "Front raise", "Подъём перед собой", "Shoulders"),
        new Exercise("shoulders", "Rear delt fly", "Обратные разведения", "Shoulders"),
        new Exercise("shoulders", "Face pull", "Тяга к лицу", "Shoulders"),
        new Exercise("arms", "Barbell curl", "Подъём штанги на бицепс", "Biceps"),
        new Exercise("arms", "Hammer curl", "Молотковые сгибания", "Biceps"),
        new Exercise("arms", "Preacher curl", "Сгибания на скамье Скотта", "Biceps"),
        new Exercise("arms", "Triceps pushdown", "Разгибание на блоке", "Triceps"),
        new Exercise("arms", "Skull crusher", "Французский жим", "Triceps"),
        new Exercise("arms", "Triceps dips", "Отжимания на брусьях", "Triceps"),
        new Exercise("legs", "Hack squat machine", "Гакк-приседания в тренажёре", "Quadriceps, Glutes"),
        new Exercise("legs", "Smith machine squat", "Приседания в Смите", "Quadriceps, Glutes"),
        new Exercise("legs", "Seated leg curl machine", "Сгибание ног сидя в тренажёре", "Hamstrings"),
        new Exercise("legs", "Hip abduction machine", "Разведение ног в тренажёре", "Glutes"),
        new Exercise("legs", "Hip adduction machine", "Сведение ног в тренажёре", "Quadriceps"),
        new Exercise("legs", "Seated calf raise machine", "Подъём на носки сидя в тренажёре", "Calves"),
        new Exercise("chest", "Machine chest press", "Жим от груди в тренажёре", "Chest, Triceps"),
        new Exercise("chest", "Pec deck fly", "Сведение рук в тренажёре бабочка", "Chest"),
        new Exercise("chest", "Smith machine incline press", "Наклонный жим в Смите", "Chest, Shoulders"),
        new Exercise("chest", "Cable chest press", "Жим от груди на блоках", "Chest, Triceps"),
        new Exercise("back", "Assisted pull-up machine", "Подтягивания в гравитроне", "Back, Biceps"),
        new Exercise("back", "Chest-supported machine row", "Тяга в тренажёре с упором грудью", "Back, Biceps"),
        new Exercise("back", "Straight-arm cable pulldown", "Тяга блока прямыми руками", "Back"),
        new Exercise("back", "Single-arm dumbbell row", "Тяга гантели одной рукой", "Back, Biceps"),
        new Exercise("back", "Back extension bench", "Гиперэкстензия на скамье", "Back, Glutes"),
        new Exercise("shoulders", "Machine shoulder press", "Жим плечами в тренажёре", "Shoulders, Triceps"),
        new Exercise("shoulders", "Cable lateral raise", "Махи в сторону на блоке", "Shoulders"),
        new Exercise("shoulders", "Reverse pec deck", "Обратная бабочка в тренажёре", "Shoulders"),
        new Exercise("shoulders", "Dumbbell shoulder press", "Жим гантелей сидя", "Shoulders, Triceps"),
        new Exercise("arms", "Cable biceps curl", "Сгибание рук на блоке", "Biceps"),
        new Exercise("arms", "Biceps curl machine", "Сгибание рук в тренажёре", "Biceps"),
        new Exercise("arms", "Rope triceps pushdown", "Разгибание рук с канатом на блоке", "Triceps"),
        new Exercise("arms", "Overhead cable triceps extension", "Разгибание рук из-за головы на блоке", "Triceps"),
        new Exercise("arms", "Assisted dip machine", "Отжимания в гравитроне", "Triceps, Chest"),
        new Exercise("core", "Abdominal crunch machine", "Скручивания в тренажёре", "Abdominals"),
        new Exercise("core", "Captain's chair knee raise", "Подъём коленей в упоре", "Abdominals"),
        new Exercise("core", "Ab wheel rollout", "Прокатка с роликом для пресса", "Abdominals"),
        new Exercise("core", "Pallof cable press", "Жим Паллофа на блоке", "Abdominals"),
        new Exercise("core", "Crunches", "Скручивания", "Abdominals"),
        new Exercise("core", "Cable crunch", "Скручивания на блоке", "Abdominals"),
        new Exercise("core", "Hanging leg raise", "Подъём ног в висе", "Abdominals"),
        new Exercise("core", "Russian twist", "Русские скручивания", "Abdominals"),
    };

    static Group group(String id) {
        for (Group g : GROUPS) if (g.id.equals(id)) return g;
        return GROUPS[0];
    }

    /** The trainer's own names: lower-case exercise id → shown name, and back. Records keep the id. */
    static final java.util.HashMap<String, String> ALIAS = new java.util.HashMap<>(), ID_OF_ALIAS = new java.util.HashMap<>();

    /** Loads display names from the trainer's exercise entries ({"name": id, "display": shown}). */
    static void loadAliases(org.json.JSONArray custom) {
        ALIAS.clear(); ID_OF_ALIAS.clear();
        for (int i = 0; i < custom.length(); i++) {
            org.json.JSONObject o = custom.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("name").trim(), shown = o.optString("display").trim();
            if (id.isEmpty() || shown.isEmpty()) continue;
            ALIAS.put(id.toLowerCase(Locale.ROOT), shown);
            ID_OF_ALIAS.put(shown.toLowerCase(Locale.ROOT), id);
        }
    }

    static Exercise find(String name) {
        String n = name.trim();
        for (Exercise e : EXERCISES) if (e.en.equalsIgnoreCase(n) || e.ru.equalsIgnoreCase(n)) return e;
        String id = ID_OF_ALIAS.get(n.toLowerCase(Locale.ROOT));
        if (id != null) for (Exercise e : EXERCISES) if (e.en.equalsIgnoreCase(id)) return e;
        return null;
    }

    /** Name without the trainer's renaming. */
    static String baseName(String name, boolean russian) {
        Exercise e = find(name);
        return e == null ? name.trim() : russian ? e.ru : e.en;
    }

    /** The name under which records are stored, so one exercise keeps one history in both languages. */
    static String canonical(String name) {
        Exercise e = find(name);
        if (e != null) return e.en;
        String id = ID_OF_ALIAS.get(name.trim().toLowerCase(Locale.ROOT));
        return id != null ? id : name.trim();
    }

    static String display(String name, boolean russian) {
        String shown = ALIAS.get(canonical(name).toLowerCase(Locale.ROOT));
        if (shown != null) return shown;
        Exercise e = find(name);
        return e == null ? name.trim() : russian ? e.ru : e.en;
    }

    static List<Exercise> inGroup(String id) {
        List<Exercise> list = new ArrayList<>();
        for (Exercise e : EXERCISES) if (e.group.equals(id)) list.add(e);
        return list;
    }

    /** Main group of a record: from the catalogue if the exercise is known, else from its muscles. */
    static String groupOf(String name, String muscles) {
        Exercise e = find(name);
        if (e != null) return e.group;
        String text = muscles.toLowerCase(Locale.ROOT);
        String best = "";
        int first = Integer.MAX_VALUE;
        for (Group g : GROUPS) {
            for (String[] names : new String[][]{g.parts, g.partsRu}) for (String part : names) {
                int at = text.indexOf(part.toLowerCase(Locale.ROOT));
                // On a tie the longer name wins: "Бицепс бедра" belongs to legs, not arms.
                if (at >= 0 && at < first) { first = at; best = g.id; }
            }
        }
        return best;
    }
}
