package dev.local.honorhealthskip;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.regex.Pattern;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class SkipModule implements IXposedHookLoadPackage {
    private static final String TARGET = "com.hihonor.health";
    private static final Pattern SKIP = Pattern.compile(
            "^跳过\\s*[（(]?\\s*[0-9]{1,2}\\s*(?:秒|[sS])?\\s*[）)]?$"
    );

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam pkg) {
        if (!TARGET.equals(pkg.packageName)) return;

        XposedHelpers.findAndHookMethod(
                Instrumentation.class, "callActivityOnResume", Activity.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Activity activity = (Activity) param.args[0];
                        View root = activity.getWindow().getDecorView();
                        root.post(new SkipSearch(activity, root));
                    }
                });
    }

    private static final class SkipSearch implements Runnable {
        private final Activity activity;
        private final View root;
        private final long deadline = SystemClock.uptimeMillis() + 6500;

        SkipSearch(Activity activity, View root) {
            this.activity = activity;
            this.root = root;
        }

        @Override
        public void run() {
            if (activity.isFinishing() || activity.isDestroyed()
                    || !root.isAttachedToWindow()
                    || SystemClock.uptimeMillis() >= deadline) return;

            if (activity.hasWindowFocus() && findAndClick(root)) return;
            root.postDelayed(this, 180);
        }

        private boolean findAndClick(View view) {
            if (view.getVisibility() != View.VISIBLE || view.getAlpha() == 0f) {
                return false;
            }

            CharSequence text = view instanceof TextView
                    ? ((TextView) view).getText() : null;
            if (matches(text) || matches(view.getContentDescription())) {
                View button = smallClickableTarget(view);
                if (button != null && button.performClick()) return true;
            }

            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (findAndClick(group.getChildAt(i))) return true;
                }
            }
            return false;
        }

        private View smallClickableTarget(View label) {
            Rect window = new Rect();
            if (!root.getGlobalVisibleRect(window)) return null;

            View candidate = label;
            for (int level = 0; level < 3 && candidate != root; level++) {
                Rect area = new Rect();
                if (!candidate.getGlobalVisibleRect(area)
                        || area.centerX() < window.left + window.width() * 0.65
                        || area.centerY() > window.top + window.height() * 0.25
                        || area.width() > window.width() * 0.35
                        || area.height() > window.height() * 0.15) return null;

                if (candidate.isEnabled() && candidate.hasOnClickListeners()) {
                    return candidate;
                }
                if (!(candidate.getParent() instanceof View)) return null;
                candidate = (View) candidate.getParent();
            }
            return null;
        }

        private boolean matches(CharSequence text) {
            return text != null && text.length() <= 20
                    && SKIP.matcher(text.toString().trim()).matches();
        }
    }
}
