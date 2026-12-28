package com.ashkanrafiee.balance;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Sayyad cheques the user tracks: amount, payee, optional Sayyad id, due date.
 *  Reminders are scheduled by ChequeReminders (due-3d and due-day alarms). */
final class ChequeStore {
    private static final String PREFS = "planning_cheques";

    static final class Cheque {
        final String id;
        final long amountRials;
        final String payee;
        final String sayyadId;
        final long dueMs;
        final boolean done;
        Cheque(String id, long amountRials, String payee, String sayyadId, long dueMs, boolean done) {
            this.id = id; this.amountRials = amountRials;
            this.payee = payee == null ? "" : payee;
            this.sayyadId = sayyadId == null ? "" : sayyadId;
            this.dueMs = dueMs; this.done = done;
        }
    }

    private ChequeStore() {}

    static synchronized List<Cheque> cheques(Context context) {
        List<Cheque> out = new ArrayList<>();
        JSONArray arr = PlanningStorage.loadArray(context, PREFS);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            out.add(new Cheque(o.optString("id", UUID.randomUUID().toString()),
                    o.optLong("amount", 0), o.optString("payee", ""),
                    o.optString("sayyad", ""), o.optLong("due", 0), o.optBoolean("done", false)));
        }
        Collections.sort(out, Comparator.comparingLong((Cheque c) -> c.done ? Long.MAX_VALUE : c.dueMs));
        return out;
    }

    static synchronized Cheque find(Context context, String id) {
        if (id == null) return null;
        for (Cheque c : cheques(context)) if (id.equals(c.id)) return c;
        return null;
    }

    static synchronized boolean add(Context context, long amountRials, String payee,
            String sayyadId, long dueMs) {
        List<Cheque> all = cheques(context);
        all.add(new Cheque(UUID.randomUUID().toString(), amountRials, payee, sayyadId, dueMs, false));
        return save(context, all);
    }

    static synchronized boolean setDone(Context context, String id, boolean done) {
        List<Cheque> all = cheques(context);
        for (int i = 0; i < all.size(); i++) {
            Cheque c = all.get(i);
            if (!c.id.equals(id)) continue;
            all.set(i, new Cheque(c.id, c.amountRials, c.payee, c.sayyadId, c.dueMs, done));
            return save(context, all);
        }
        return false;
    }

    static synchronized boolean delete(Context context, String id) {
        List<Cheque> all = cheques(context);
        List<Cheque> kept = new ArrayList<>();
        for (Cheque c : all) if (!c.id.equals(id)) kept.add(c);
        return save(context, kept);
    }

    private static boolean save(Context context, List<Cheque> all) {
        JSONArray arr = new JSONArray();
        try {
            for (Cheque c : all) {
                JSONObject o = new JSONObject();
                o.put("id", c.id); o.put("amount", c.amountRials); o.put("payee", c.payee);
                o.put("sayyad", c.sayyadId); o.put("due", c.dueMs); o.put("done", c.done);
                arr.put(o);
            }
        } catch (Exception e) {
            return false;
        }
        return PlanningStorage.saveArray(context, PREFS, arr);
    }
}
