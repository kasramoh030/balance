package com.ashkanrafiee.balance;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Smart-alert rules plus the persisted dedupe set of already-fired alert keys. */
final class AlertStore {
    private static final String PREFS = "planning_alerts";

    private AlertStore() {}

    static synchronized List<AlertRules.Rule> rules(Context context) {
        List<AlertRules.Rule> out = new ArrayList<>();
        JSONArray arr = load(context).optJSONArray("rules");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new AlertRules.Rule(o.optString("id", UUID.randomUUID().toString()),
                        o.optInt("type", 0), o.optString("bankKey", ""),
                        o.optLong("threshold", 0), o.optBoolean("enabled", true)));
            }
        }
        return out;
    }

    static synchronized void saveRules(Context context, List<AlertRules.Rule> rules) {
        JSONObject root = load(context);
        JSONArray arr = new JSONArray();
        try {
            if (rules != null) {
                for (AlertRules.Rule r : rules) {
                    JSONObject o = new JSONObject();
                    o.put("id", r.id); o.put("type", r.type); o.put("bankKey", r.bankKey);
                    o.put("threshold", r.threshold); o.put("enabled", r.enabled);
                    arr.put(o);
                }
            }
            root.put("rules", arr);
        } catch (Exception e) {
            return;
        }
        PlanningStorage.saveObject(context, PREFS, root);
    }

    static synchronized Set<String> firedKeys(Context context) {
        Set<String> out = new LinkedHashSet<>();
        JSONObject o = load(context).optJSONObject("fired");
        if (o != null) {
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) out.add(it.next());
        }
        return out;
    }

    static synchronized void markFired(Context context, java.util.Collection<String> keys, String stamp) {
        if (keys == null || keys.isEmpty()) return;
        JSONObject root = load(context);
        JSONObject o = root.optJSONObject("fired");
        if (o == null) { o = new JSONObject(); }
        try {
            for (String k : keys) if (k != null) o.put(k, stamp);
            root.put("fired", o);
        } catch (Exception e) {
            return;
        }
        PlanningStorage.saveObject(context, PREFS, root);
    }

    private static JSONObject load(Context context) {
        return PlanningStorage.loadObject(context, PREFS);
    }
}
