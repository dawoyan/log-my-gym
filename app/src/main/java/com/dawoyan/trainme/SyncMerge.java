package com.dawoyan.trainme;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Three-way merge of two phones' settings files against what they had at their last sync.
 * A change made on one phone wins; a deletion on one phone is applied on the other; both
 * phones' new items are kept. Lists (clients, trainings, records…) are merged item by item.
 * Both phones run it with the same inputs (A = the phone with the smaller device id), so
 * both end with exactly the same data.
 */
final class SyncMerge {
    private SyncMerge() {}

    /** Keys that belong to one phone only and are never sent or replaced. */
    static boolean local(String key) {
        return key.startsWith("sync_") || key.equals("auto_backup_day") || key.startsWith("custom_draft_") || key.equals("ru");
    }

    /** Files of {"t":type,"v":value} entries: {file: {key: entry}}. [base] may be null (first sync). */
    static JSONObject merge(JSONObject a, JSONObject b, JSONObject base) throws Exception {
        if (base == null) base = new JSONObject();
        JSONObject out = new JSONObject();
        LinkedHashSet<String> names = new LinkedHashSet<>();
        addKeys(names, a); addKeys(names, b);
        for (String name : names) {
            JSONObject fa = obj(a, name), fb = obj(b, name), fbase = obj(base, name);
            LinkedHashSet<String> keys = new LinkedHashSet<>();
            addKeys(keys, fa); addKeys(keys, fb);
            JSONObject file = new JSONObject();
            for (String key : keys) {
                if (local(key)) continue;
                JSONObject v = mergeEntry(fa.optJSONObject(key), fb.optJSONObject(key), fbase.optJSONObject(key));
                if (v != null) file.put(key, v);
            }
            if (file.length() > 0 || (a.has(name) && b.has(name))) out.put(name, file);
        }
        return out;
    }

    static JSONObject mergeEntry(JSONObject va, JSONObject vb, JSONObject vbase) throws Exception {
        if (eq(va, vb)) return va;
        if (eq(va, vbase)) return vb;
        if (eq(vb, vbase)) return va;
        if (va == null) return vb;
        if (vb == null) return va;
        if ("s".equals(va.optString("t")) && "s".equals(vb.optString("t"))) {
            JSONArray la = array(va.optString("v")), lb = array(vb.optString("v"));
            if (la != null && lb != null) {
                JSONArray lbase = vbase == null ? new JSONArray() : array(vbase.optString("v"));
                return new JSONObject().put("t", "s").put("v", mergeArray(la, lb, lbase == null ? new JSONArray() : lbase).toString());
            }
        }
        return va;
    }

    static JSONArray mergeArray(JSONArray a, JSONArray b, JSONArray base) {
        Map<String, Object> ma = items(a), mb = items(b), mbase = items(base);
        LinkedHashSet<String> keys = new LinkedHashSet<>(ma.keySet());
        keys.addAll(mb.keySet());
        JSONArray out = new JSONArray();
        for (String k : keys) {
            Object x = ma.get(k), y = mb.get(k), z = mbase.get(k);
            Object pick;
            if (same(x, y)) pick = x;
            else if (same(x, z)) pick = y;
            else if (same(y, z)) pick = x;
            else pick = x != null ? x : y;
            if (pick != null) out.put(pick);
        }
        return out;
    }

    /** Items by identity: "id:<id>" for objects with an id, otherwise the value and its occurrence. */
    static Map<String, Object> items(JSONArray list) {
        LinkedHashMap<String, Object> out = new LinkedHashMap<>();
        HashMap<String, Integer> seen = new HashMap<>();
        for (int i = 0; i < list.length(); i++) {
            Object x = list.opt(i);
            String id = x instanceof JSONObject ? ((JSONObject) x).optString("id") : "";
            String key;
            if (!id.isEmpty() && !out.containsKey("id:" + id)) key = "id:" + id;
            else { String w = String.valueOf(x); int n = seen.merge(w, 1, Integer::sum); key = "w:" + w + "#" + n; }
            out.put(key, x);
        }
        return out;
    }

    static boolean same(Object x, Object y) { return x == null ? y == null : y != null && String.valueOf(x).equals(String.valueOf(y)); }
    static boolean eq(JSONObject x, JSONObject y) { return x == null ? y == null : y != null && x.optString("t").equals(y.optString("t")) && String.valueOf(x.opt("v")).equals(String.valueOf(y.opt("v"))); }
    static JSONObject obj(JSONObject o, String k) { JSONObject v = o.optJSONObject(k); return v == null ? new JSONObject() : v; }
    static void addKeys(LinkedHashSet<String> set, JSONObject o) { if (o == null) return; ArrayList<String> ks = new ArrayList<>(); for (Iterator<String> it = o.keys(); it.hasNext(); ) ks.add(it.next()); java.util.Collections.sort(ks); set.addAll(ks); }
    static JSONArray array(String s) { try { String t = s.trim(); return t.startsWith("[") ? new JSONArray(t) : null; } catch (Exception e) { return null; } }

    /** Number of entries that differ between [mine] and [merged] (what this phone got). */
    static int changes(JSONObject mine, JSONObject merged) {
        int n = 0;
        LinkedHashSet<String> names = new LinkedHashSet<>(); addKeys(names, mine); addKeys(names, merged);
        for (String name : names) {
            JSONObject f1 = obj(mine, name), f2 = obj(merged, name);
            LinkedHashSet<String> keys = new LinkedHashSet<>(); addKeys(keys, f1); addKeys(keys, f2);
            for (String k : keys) if (!local(k) && !eq(f1.optJSONObject(k), f2.optJSONObject(k))) n++;
        }
        return n;
    }
}
