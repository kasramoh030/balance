package com.ashkanrafiee.balance;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

/** Encrypted JSON persistence for the planning features (categories, alerts,
 *  goals, cheques). Reuses BalanceData's store payload encryption so planning
 *  amounts get the same at-rest treatment as the rest of the app's data;
 *  SharedPreferences only ever holds the ciphertext blob. */
final class PlanningStorage {
    private static final String TAG = "PlanningStore";
    private static final String KEY = "data";

    private PlanningStorage() {}

    static JSONObject loadObject(Context context, String prefsName) {
        String plain = loadText(context, prefsName);
        if (plain == null) return new JSONObject();
        try { return new JSONObject(plain); }
        catch (Exception e) { Log.w(TAG, "corrupt planning object in " + prefsName, e); return new JSONObject(); }
    }

    static JSONArray loadArray(Context context, String prefsName) {
        String plain = loadText(context, prefsName);
        if (plain == null) return new JSONArray();
        try { return new JSONArray(plain); }
        catch (Exception e) { Log.w(TAG, "corrupt planning array in " + prefsName, e); return new JSONArray(); }
    }

    static boolean saveObject(Context context, String prefsName, JSONObject value) {
        return saveText(context, prefsName, value == null ? "{}" : value.toString());
    }

    static boolean saveArray(Context context, String prefsName, JSONArray value) {
        return saveText(context, prefsName, value == null ? "[]" : value.toString());
    }

    private static String loadText(Context context, String prefsName) {
        try {
            String blob = prefs(context, prefsName).getString(KEY, null);
            if (blob == null || blob.isEmpty()) return null;
            return BalanceData.decryptStorePayload(blob);
        } catch (Exception e) {
            Log.w(TAG, "planning load failed for " + prefsName, e);
            return null;
        }
    }

    private static boolean saveText(Context context, String prefsName, String plain) {
        try {
            String blob = BalanceData.encryptStorePayload(plain);
            prefs(context, prefsName).edit().putString(KEY, blob).apply();
            return true;
        } catch (Exception e) {
            Log.w(TAG, "planning save failed for " + prefsName, e);
            return false;
        }
    }

    private static SharedPreferences prefs(Context context, String prefsName) {
        return context.getSharedPreferences(prefsName, Context.MODE_PRIVATE);
    }
}
