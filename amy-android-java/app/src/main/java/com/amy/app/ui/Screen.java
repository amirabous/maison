package com.amy.app.ui;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.view.WindowCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

import com.amy.app.data.Session;
import com.amy.app.data.Session.AuthState;
import com.amy.app.data.Work;
import com.amy.app.ui.kit.Ui;

import java.util.List;

/**
 * One page of the app. Every screen extends this and writes build(), which returns the page's views.
 *
 *   public class ContactScreen extends Screen {
 *       @Override protected View build() {
 *           Shell.Page page = Shell.page(this, "contact", false, true);
 *           page.content.addView(Ui.pageIntro(ctx(), "Amy — Contact", "Write to", "us", null));
 *           return page.root;
 *       }
 *   }
 *
 * The guard (who may open the page) is checked here once, when the page opens, like the website.
 */
public abstract class Screen extends Fragment {
    private FrameLayout host;
    private boolean decided = false;

    private java.util.function.Consumer<Uri> onImage;
    private java.util.function.Consumer<List<Uri>> onImages;

    /** "Choose a photo" (image/*) or "choose a document" (any type given to pickFile). */
    private final ActivityResultLauncher<String> getContent = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
        if (uri != null && onImage != null) onImage.accept(uri);
    });
    private final ActivityResultLauncher<String> getMany = registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), uris -> {
        if (uris != null && !uris.isEmpty() && onImages != null) onImages.accept(uris);
    });

    static Screen create(Class<? extends Screen> type, String route, String pattern, Rule rule) {
        try {
            Screen s = type.getDeclaredConstructor().newInstance();
            Bundle args = new Bundle();
            args.putString("route", route);
            args.putString("pattern", pattern);
            args.putString("rule", rule.toString());
            s.setArguments(args);
            return s;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot open " + type.getSimpleName(), e);
        }
    }

    /** The page's address, e.g. "shop/123?x=1". */
    public String route() {
        Bundle a = getArguments();
        return a == null ? "" : a.getString("route", "");
    }

    /** A part of the address: for "shop/{id}", param("id") on "shop/123" is "123". */
    public String param(String name) {
        Bundle a = getArguments();
        if (a == null) return null;
        String[] want = a.getString("pattern", "").split("/");
        String path = route();
        int q = path.indexOf('?');
        String[] parts = (q >= 0 ? path.substring(0, q) : path).split("/");
        for (int i = 0; i < want.length && i < parts.length; i++) {
            if (want[i].equals("{" + name + "}")) return parts[i];
        }
        return null;
    }

    /** A query value: on "shop?category=sofas", query("category") is "sofas" (null when missing). */
    public String query(String name) {
        String path = route();
        int q = path.indexOf('?');
        if (q < 0) return null;
        for (String pair : path.substring(q + 1).split("&")) {
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            if (key.equals(name)) {
                String value = eq >= 0 ? pair.substring(eq + 1) : "";
                try {
                    return java.net.URLDecoder.decode(value, "UTF-8");
                } catch (Exception e) {
                    return value;
                }
            }
        }
        return null;
    }

    public Context ctx() {
        return requireContext();
    }

    /** Makes the page's views. Called when the page opens, and again by rebuild(). */
    protected abstract View build();

    /** The phone's Back button: return true when the screen used it (closing a panel…). */
    public boolean onBack() {
        return false;
    }

    /** Builds the whole page again (after a change that touches everything). */
    public void rebuild() {
        if (host == null || getContext() == null) return;
        // The old views' listeners go away with them (otherwise each rebuild would add more).
        for (Runnable stop : watching) stop.run();
        watching.clear();
        host.removeAllViews();
        host.addView(build(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public final View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        host = new FrameLayout(requireContext());
        host.setBackgroundColor(Ui.BONE);
        host.setClickable(true);
        decided = false;
        return host;
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        statusIcons(false);
        Rule rule = Rule.parse(getArguments() == null ? null : getArguments().getString("rule"));
        if (rule == Rule.NONE) {
            decided = true;
            rebuild();
            return;
        }
        host.addView(Ui.loading(requireContext()));
        // Waits until Amy knows who is signed in, then decides once.
        observe(Session.state(), state -> {
            if (decided || state == AuthState.LOADING) return;
            decided = true;
            // A problem reaching the API: let the page open and show its own "Try again".
            String target = state == AuthState.ERROR ? null : rule.redirect(state, Session.currentUser());
            if (target == null) rebuild();
            else Work.onMain(() -> {
                if ("home".equals(target)) Nav.home();
                else Nav.replace(target);
            });
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        host = null;
    }

    /** Follows a value of the session (bag count, user…) while the page is open. */
    public <T> void observe(LiveData<T> data, Observer<T> observer) {
        data.observe(getViewLifecycleOwner(), observer);
        watching.add(() -> data.removeObserver(observer));
    }

    private final java.util.List<Runnable> watching = new java.util.ArrayList<>();

    /** Light status-bar icons (clock, battery) over dark screens, dark icons over the bone pages. */
    public void statusIcons(boolean light) {
        if (getActivity() == null || getView() == null) return;
        WindowCompat.getInsetsController(requireActivity().getWindow(), getView()).setAppearanceLightStatusBars(!light);
    }

    /** Opens the phone's photo picker; the chosen photo comes back in done. */
    public void pickImage(java.util.function.Consumer<Uri> done) {
        onImage = done;
        getContent.launch("image/*");
    }

    /** Like pickImage, but several photos at once. */
    public void pickImages(java.util.function.Consumer<List<Uri>> done) {
        onImages = done;
        getMany.launch("image/*");
    }

    /** Any file type, e.g. "*\/*" for documents (PDF or photo). */
    public void pickFile(String mime, java.util.function.Consumer<Uri> done) {
        onImage = done;
        getContent.launch(mime);
    }

    /**
     * Loads data into a part of the page: a spinner first, then render(value),
     * or the problem with a "Try again" button.
     */
    public <T> void load(ViewGroup into, Work.Job<T> job, Work.Done<T> render) {
        load(into, job, render, false);
    }

    public <T> void load(ViewGroup into, Work.Job<T> job, Work.Done<T> render, boolean dark) {
        into.removeAllViews();
        into.addView(Ui.loading(ctx(), dark));
        Work.run(this, job, value -> {
            into.removeAllViews();
            render.ok(value);
        }, message -> {
            into.removeAllViews();
            into.addView(Ui.problem(ctx(), message, () -> load(into, job, render, dark)));
        });
    }
}
