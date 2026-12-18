package com.amy.app.data;

import android.os.Handler;
import android.os.Looper;

import androidx.fragment.app.Fragment;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs slow work (API calls, Firebase, photos) in the background, then gives the answer back on the
 * screen's thread. Android forbids network calls on the screen's thread, so every API call goes through here.
 *
 * Example:
 *   Work.run(this, () -> Net.get(Net.api().product(id)), product -> show(product), problem -> showError(problem));
 */
public final class Work {
    private Work() {}

    public interface Job<T> {
        T run() throws Exception;
    }

    public interface Done<T> {
        void ok(T value);
    }

    public interface Failed {
        void fail(String message);
    }

    /** A job with no answer (just "it worked"). */
    public interface Action {
        void run() throws Exception;
    }

    private static final ExecutorService pool = Executors.newFixedThreadPool(4);
    private static final Handler main = new Handler(Looper.getMainLooper());

    /**
     * @param owner the screen asking (the answer is dropped if the screen was closed meanwhile), or null
     */
    public static <T> void run(Object owner, Job<T> job, Done<T> ok, Failed fail) {
        pool.execute(() -> {
            try {
                T value = job.run();
                main.post(() -> {
                    if (alive(owner) && ok != null) ok.ok(value);
                });
            } catch (Exception e) {
                String message = Net.message(e);
                main.post(() -> {
                    if (alive(owner) && fail != null) fail.fail(message);
                });
            }
        });
    }

    public static void action(Object owner, Action job, Runnable ok, Failed fail) {
        run(owner, () -> {
            job.run();
            return Boolean.TRUE;
        }, done -> {
            if (ok != null) ok.run();
        }, fail);
    }

    /** Background work whose result nobody waits for (marking a notice as read…). */
    public static void quietly(Action job) {
        pool.execute(() -> {
            try {
                job.run();
            } catch (Exception ignored) {
                // nothing to show
            }
        });
    }

    public static void onMain(Runnable r) {
        main.post(r);
    }

    public static void later(Runnable r, long millis) {
        main.postDelayed(r, millis);
    }

    public static void cancel(Runnable r) {
        main.removeCallbacks(r);
    }

    private static boolean alive(Object owner) {
        if (owner instanceof Fragment) {
            Fragment f = (Fragment) owner;
            return f.isAdded() && f.getView() != null;
        }
        if (owner instanceof android.view.View) {
            return ((android.view.View) owner).isAttachedToWindow();
        }
        return true;
    }
}
