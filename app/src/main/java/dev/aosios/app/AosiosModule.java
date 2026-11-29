package dev.aosios.app;

import android.graphics.Insets;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/** Xposed/LSPosed entry. Injected only into the packages listed in META-INF/xposed/scope.list. */
public final class AosiosModule extends XposedModule {

    private static final String TAG = "AOSiOS";
    private static final String PREFS = "aosios_prefs";

    public AosiosModule() {
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        super.onPackageReady(param);
        String pkg = param.getPackageName();
        if (pkg == null) return;

        String key;
        if (pkg.equals("com.google.android.youtube")) key = "youtube";
        else if (pkg.equals("com.whatsapp")) key = "whatsapp";
        else if (pkg.equals("com.instagram.android")) key = "instagram";
        else return;

        if (!enabled(key)) {
            Log.i(TAG, "disabled for " + key + ", skipping injection");
            return;
        }

        hookAttach(pkg);
        if (pkg.equals("com.google.android.youtube")) hookYoutubeInsets(pkg);
    }

    private boolean enabled(String key) {
        try {
            return getRemotePreferences(PREFS).getBoolean(key, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private void hookAttach(final String pkg) {
        try {
            hook(View.class.getDeclaredMethod("onAttachedToWindow"))
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object result = chain.proceed();
                            Object self = chain.getThisObject();
                            if (self instanceof View) NavOverlay.tryInject((View) self, pkg);
                            return result;
                        }
                    });
        } catch (Throwable t) {
            Log.w(TAG, "onAttachedToWindow hook failed for " + pkg, t);
        }
    }

    /** Zero bottom system inset on YouTube player containers so the custom bar hugs the edge. */
    private void hookYoutubeInsets(final String pkg) {
        try {
            hook(View.class.getDeclaredMethod("dispatchApplyWindowInsets", WindowInsets.class))
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object self = chain.getThisObject();
                            if (!(self instanceof View)) return chain.proceed();
                            View v = (View) self;
                            if (v.getId() == -1 || v.getResources() == null) return chain.proceed();

                            int[] ids = {
                                    v.getResources().getIdentifier("watch_while_layout_coordinator_layout", "id", pkg),
                                    v.getResources().getIdentifier("pane_fragment_container", "id", pkg),
                                    v.getResources().getIdentifier("reel_watch_fragment_root", "id", pkg)
                            };
                            boolean match = false;
                            for (int id : ids) if (id != 0 && id == v.getId()) match = true;
                            if (!match) return chain.proceed();

                            Object arg = chain.getArgs().get(0);
                            if (!(arg instanceof WindowInsets)) return chain.proceed();
                            WindowInsets insets = (WindowInsets) arg;
                            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                            if (bars.bottom <= 0) return chain.proceed();

                            WindowInsets replaced = new WindowInsets.Builder(insets)
                                    .setInsets(WindowInsets.Type.systemBars(),
                                            Insets.of(bars.left, bars.top, bars.right, 0))
                                    .build();
                            return chain.proceed(new Object[]{replaced});
                        }
                    });
        } catch (Throwable t) {
            Log.w(TAG, "insets hook failed for " + pkg, t);
        }
    }
}
