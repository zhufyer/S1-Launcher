package com.winlator.s1;

import android.app.Application;

public class S1App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        S1Report.installCrashHandler(this);
    }
}
