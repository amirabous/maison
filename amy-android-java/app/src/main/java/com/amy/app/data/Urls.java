package com.amy.app.data;

import com.amy.app.BuildConfig;

import java.util.regex.Pattern;

/** Photo links saved by the website point at localhost (the Mac). The phone reaches the Mac through API_URL instead. */
public final class Urls {
    private Urls() {}

    private static final String API_ROOT = BuildConfig.API_URL.replaceAll("/$", "").replaceAll("/api/v1$", "");
    private static final Pattern LOCALHOST = Pattern.compile("^https?://(localhost|127\\.0\\.0\\.1)(:\\d+)?(?=/api/)");
    private static final Pattern ANY_HOST_FILES = Pattern.compile("^https?://[^/]+(?=/api/v1/files/)");

    /** "http://localhost:4200/api/v1/files/123" → "http://10.0.2.2:8090/api/v1/files/123" */
    public static String forPhone(String url) {
        return url == null ? null : LOCALHOST.matcher(url).replaceFirst(API_ROOT);
    }

    /** What we save in the database: the same form the website saves, so photos added on the phone also show on the website. */
    public static String forDatabase(String url) {
        return ANY_HOST_FILES.matcher(url).replaceFirst("http://localhost:4200");
    }
}
