package com.ashkanrafiee.balance;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Savings goals: a named target amount (optionally with a due date) and the
 *  contributions the user adds toward it. Progress is contributions / target. */
final class GoalStore {
    private static final String PREFS = "planning_goals";

    static final class Goal {
        final String id;
        final String name;
        final long targetRials;
        final long dueMs; // 0 = no due date
        final List<Long> contributions; // rials, in date order
        Goal(String id, String name, long targetRials, long dueMs, List<Long> contributions) {
            this.id = id; this.name = name; this.targetRials = targetRials;
            this.dueMs = dueMs; this.contributions = contributions;
        }
        long saved() {
            long s = 0;
            for (Long c : contributions) if (c != null) s += c;
            return s;
        }
        int percent() {
            if (targetRials <= 0) return 0;
            long p = saved() * 100 / targetRials;
            return (int) Math.min(100, Math.max(0, p));
        }
    }

    private GoalStore() {}

    static synchronized List<Goal> goals(Context context) {
        List<Goal> out = new ArrayList<>();
        JSONArray arr = PlanningStorage.loadArray(context, PREFS);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            List<Long> contrib = new ArrayList<>();
            JSONArray ca = o.optJSONArray("contributions");
            if (ca != null) for (int j = 0; j < ca.length(); j++) contrib.add(ca.optLong(j, 0));
            out.add(new Goal(o.optString("id", UUID.randomUUID().toString()),
                    o.optString("name", ""), o.optLong("target", 0), o.optLong("due", 0), contrib));
        }
        Collections.sort(out, Comparator.comparingLong((Goal g) -> g.dueMs == 0 ? Long.MAX_VALUE : g.dueMs));
        return out;
    }

    static synchronized boolean addGoal(Context context, String name, long targetRials, long dueMs) {
        List<Goal> all = goals(context);
        all.add(new Goal(UUID.randomUUID().toString(), name == null ? "" : name.trim(),
                targetRials, dueMs, new ArrayList<Long>()));
        return save(context, all);
    }

    static synchronized boolean addContribution(Context context, String goalId, long rials) {
        List<Goal> all = goals(context);
        for (int i = 0; i < all.size(); i++) {
            Goal g = all.get(i);
            if (!g.id.equals(goalId)) continue;
            List<Long> contrib = new ArrayList<>(g.contributions);
            contrib.add(rials);
            all.set(i, new Goal(g.id, g.name, g.targetRials, g.dueMs, contrib));
            return save(context, all);
        }
        return false;
    }

    static synchronized boolean deleteGoal(Context context, String goalId) {
        List<Goal> all = goals(context);
        List<Goal> kept = new ArrayList<>();
        for (Goal g : all) if (!g.id.equals(goalId)) kept.add(g);
        return save(context, kept);
    }

    private static boolean save(Context context, List<Goal> goals) {
        JSONArray arr = new JSONArray();
        try {
            for (Goal g : goals) {
                JSONObject o = new JSONObject();
                o.put("id", g.id); o.put("name", g.name); o.put("target", g.targetRials);
                o.put("due", g.dueMs);
                JSONArray ca = new JSONArray();
                for (Long c : g.contributions) ca.put(c);
                o.put("contributions", ca);
                arr.put(o);
            }
        } catch (Exception e) {
            return false;
        }
        return PlanningStorage.saveArray(context, PREFS, arr);
    }
}
