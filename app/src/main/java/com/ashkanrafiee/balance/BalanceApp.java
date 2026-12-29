package com.ashkanrafiee.balance;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Application entry point that installs the app-wide seasonal overlay.
 *
 *  <p>Every activity gets one {@link SeasonalScreenView} added above its
 *  content (and therefore above the planning sidebar, which lives inside
 *  MainActivity's hierarchy): falling weather for the current season plus
 *  settled accumulation along the screen edges. The season re-reads on each
 *  activity attach, so it switches automatically as the Jalali season turns
 *  (or follows the manual override in Settings). Registration is guarded by
 *  a view tag so re-created activities never stack two overlays. */
public final class BalanceApp extends Application {
    private static final String OVERLAY_TAG = "seasonal_screen_overlay";

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                // Attach after the window's first layout pass instead of mutating the
                // hierarchy from inside the creation callback.
                try {
                    android.view.View decor = activity.getWindow().getDecorView();
                    if (decor != null) decor.post(() -> attach(activity));
                } catch (Throwable ignored) { }
            }

            @Override public void onActivityStarted(Activity activity) { }

            @Override public void onActivityResumed(Activity activity) { }

            @Override public void onActivityPaused(Activity activity) { }

            @Override public void onActivityStopped(Activity activity) { }

            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) { }

            @Override public void onActivityDestroyed(Activity activity) { }
        });
    }

    private static void attach(Activity activity) {
        // Seasonal decoration must never break startup (a crashing build once shipped
        // from a non-public Application class): any failure here is swallowed.
        try {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            if (content.findViewWithTag(OVERLAY_TAG) != null) return;
            SeasonalScreenView overlay = new SeasonalScreenView(activity);
            overlay.setTag(OVERLAY_TAG);
            content.addView(overlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } catch (Throwable ignored) { }
    }
}
