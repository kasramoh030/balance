package com.ashkanrafiee.balance;

import android.content.Context;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Category overrides (keyed by transaction signature) and per-category monthly
 *  budgets. Classification itself is MoneyCategories plus the user's override. */
final class CategoryStore {
    private static final String PREFS = "planning_categories";

    private CategoryStore() {}

    static String categoryOf(Context context, Transaction t) {
        if (t == null) return MoneyCategories.OTHER;
        if (t.sig != null && !t.sig.isEmpty()) {
            String override = overrides(context).get(t.sig);
            if (override != null) return override;
        }
        return MoneyCategories.classify(t.content, t.amount);
    }

    static synchronized Map<String, String> overrides(Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        JSONObject o = load(context).optJSONObject("overrides");
        if (o != null) {
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, o.optString(k, MoneyCategories.OTHER));
            }
        }
        return out;
    }

    static synchronized void setOverride(Context context, String sig, String category) {
        if (sig == null || sig.isEmpty() || category == null) return;
        JSONObject root = load(context);
        JSONObject o = root.optJSONObject("overrides");
        if (o == null) { o = new JSONObject(); }
        try {
            o.put(sig, category);
            root.put("overrides", o);
        } catch (Exception e) {
            return;
        }
        PlanningStorage.saveObject(context, PREFS, root);
    }

    static synchronized Map<String, Long> budgets(Context context) {
        Map<String, Long> out = new LinkedHashMap<>();
        JSONObject o = load(context).optJSONObject("budgets");
        if (o != null) {
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                out.put(k, o.optLong(k, 0));
            }
        }
        return out;
    }

    static synchronized long budget(Context context, String category) {
        Long v = budgets(context).get(category);
        return v == null ? 0 : v;
    }

    static synchronized void setBudget(Context context, String category, long rials) {
        JSONObject root = load(context);
        JSONObject o = root.optJSONObject("budgets");
        if (o == null) { o = new JSONObject(); }
        try {
            if (rials > 0) o.put(category, rials); else o.remove(category);
            root.put("budgets", o);
        } catch (Exception e) {
            return;
        }
        PlanningStorage.saveObject(context, PREFS, root);
    }

    private static JSONObject load(Context context) {
        return PlanningStorage.loadObject(context, PREFS);
    }
}
