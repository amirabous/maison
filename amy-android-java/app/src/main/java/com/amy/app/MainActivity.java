package com.amy.app;

import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.FrameLayout;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentActivity;

import com.amy.app.data.Session;
import com.amy.app.data.Work;
import com.amy.app.ui.Nav;
import com.amy.app.ui.kit.Ui;

/** The only Activity: it holds the screens (Fragments) and moves between them with Nav. */
public class MainActivity extends FragmentActivity {
    private static final String LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK";

    /** Android 17+: the phone asks before an app talks to computers on the local network (here, the Amy API on the Mac). */
    private final ActivityResultLauncher<String> askLocalNetwork = registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
        // Now the API can be reached: load the signed-in person again.
        if (granted && Session.currentState() == Session.AuthState.ERROR) Work.quietly(Session::loadProfile);
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        FrameLayout root = new FrameLayout(this);
        root.setId(Nav.CONTAINER);
        root.setBackgroundColor(Ui.BONE);
        // The keyboard pushes the screen up (so the field being typed in stays visible).
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Nav.statusBar = bars.top;
            Nav.navBar = bars.bottom;
            v.setPadding(0, 0, 0, Math.max(0, ime.bottom - bars.bottom));
            return insets;
        });
        setContentView(root);
        Nav.attach(this);
        if (savedInstanceState == null) {
            // For testing: adb shell am start -n com.amy.app/.MainActivity --es route shop/123
            String route = getIntent().getStringExtra("route");
            Nav.start(this, BuildConfig.DEBUG && route != null ? route : "home");
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!Nav.back(MainActivity.this)) finish();
            }
        });

        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(this, LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
            askLocalNetwork.launch(LOCAL_NETWORK);
        }
    }
}
