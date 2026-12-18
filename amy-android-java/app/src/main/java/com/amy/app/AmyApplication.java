package com.amy.app;

import android.app.Application;

import com.amy.app.data.Session;
import com.amy.app.ui.kit.Fonts;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

/**
 * Runs once when the app starts.
 * Firebase is set up with the SAME public project settings as the website (environment.ts),
 * so people sign in with the same accounts on the phone and on the website.
 */
public class AmyApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseOptions options = new FirebaseOptions.Builder()
                    .setApiKey("AIzaSyBhBHXv-uPFQlWxLAtMtyeVXRCdFe-fgAc")
                    .setProjectId("maison-8a11f")
                    .setApplicationId("1:5736101539:web:16aa3dececc36cd5dcb116")
                    .setGcmSenderId("5736101539")
                    .setStorageBucket("maison-8a11f.firebasestorage.app")
                    .build();
            FirebaseApp.initializeApp(this, options);
        }
        Fonts.load(this);
        Session.start();
    }
}
