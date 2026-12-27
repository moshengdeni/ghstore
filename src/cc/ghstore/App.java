package cc.ghstore;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** 记录所有存活页面，主题切换时统一通知刷新，避免切过去才刷新。 */
public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeSync.init(this);
        UpdateScheduler.cancelAll(this);
        MessageScheduler.schedule(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            public void onActivityCreated(Activity a, Bundle b) {
                ThemeSync.add(a);
            }

            public void onActivityStarted(Activity a) {}
            public void onActivityResumed(Activity a) {}
            public void onActivityPaused(Activity a) {}
            public void onActivityStopped(Activity a) {}

            public void onActivitySaveInstanceState(Activity a, Bundle b) {}

            public void onActivityDestroyed(Activity a) {
                ThemeSync.remove(a);
            }
        });
    }
}
