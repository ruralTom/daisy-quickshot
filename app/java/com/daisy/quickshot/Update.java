package com.daisy.quickshot;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Once-a-day look at the GitHub release feed.
 *
 * <p>This app is sideloaded, so there is no store to tell anyone an update exists. The
 * cheap, boring answer that most GitHub-distributed apps use is exactly this: ask
 * {@code /releases/latest} at most once a day, compare the tag with the version we were
 * built as, and put a line on screen if there is something newer. No account, no
 * Firebase, no push channel, no notification permission prompt.
 *
 * <p>Everything about it fails quietly. Airplane mode, no releases published yet, GitHub
 * rate limiting the IP — all of it ends in "no banner", never in a dialog or a spinner.
 */
public final class Update {

    public static final String API =
            "https://api.github.com/repos/ruralTom/daisy-quickshot/releases/latest";
    public static final String PAGE =
            "https://github.com/ruralTom/daisy-quickshot/releases/latest";

    private static final long DAY = 24L * 60 * 60 * 1000;

    public interface Done {
        /** Called on the main thread. {@code info} is null if the check failed. */
        void onResult(Info info);
    }

    public static final class Info {
        public final String name;   // "0.4.4"
        public final String apk;    // direct download, or the release page
        public final String page;   // release notes

        Info(String name, String apk, String page) {
            this.name = name;
            this.apk = apk;
            this.page = page;
        }

        public boolean newer() {
            return compare(name, BuildInfo.NAME) > 0;
        }
    }

    /**
     * True when the last check is older than a day (or never happened). A check that
     * came back empty — offline, rate limited, no releases yet — is retried on the next
     * launch after ten minutes instead of being written off for a whole day.
     */
    public static boolean due(Prefs p) {
        long last = p.updateCheckedAt();
        if (last <= 0) return true;
        long age = System.currentTimeMillis() - last;
        if (p.updateLatest().isEmpty()) return age > 10L * 60 * 1000;
        return age > DAY;
    }

    /** Fire the check. Never throws; callback gets null on any failure. */
    public static void check(final Context ctx, final Done done) {
        final Prefs p = new Prefs(ctx);
        p.updateCheckedAt(System.currentTimeMillis());
        new Thread(new Runnable() {
            @Override public void run() {
                Info got = null;
                try {
                    got = fetch();
                } catch (Throwable t) {
                    // offline, 404, rate limit, DNS, TLS, malformed JSON — all the same
                    Log.w("qs-update", "check failed: " + t);
                }
                Log.i("qs-update", "result " + (got == null ? "none" : got.name));
                if (got != null) p.updateLatest(got.name, got.apk, got.page);
                final Info res = got;
                if (done != null) {
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override public void run() { done.onResult(res); }
                    });
                }
            }
        }, "qs-update").start();
    }

    static Info fetch() throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(6000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "daisy-quickshot/" + BuildInfo.NAME);
        try {
            int code = c.getResponseCode();
            if (code != 200) {
                Log.w("qs-update", "http " + code);
                return null;
            }
            String body = slurp(c.getInputStream());
            JSONObject o = new JSONObject(body);
            String tag = o.optString("tag_name", "");
            String name = tag.startsWith("v") ? tag.substring(1) : tag;
            if (compare(name, "0") <= 0) return null;
            String page = o.optString("html_url", PAGE);
            String apk = null;
            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.optString("name", "").endsWith(".apk")) {
                        apk = a.optString("browser_download_url", null);
                        break;
                    }
                }
            }
            if (apk == null || apk.isEmpty()) apk = page;
            return new Info(name, apk, page);
        } finally {
            c.disconnect();
        }
    }

    /** Semver-ish compare: "0.4.4" vs "0.4.3" → 1. Missing parts count as 0. */
    static int compare(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = part(x, i);
            int yi = part(y, i);
            if (xi != yi) return xi > yi ? 1 : -1;
        }
        return 0;
    }

    private static int part(String[] v, int i) {
        if (i >= v.length) return 0;
        try {
            return Integer.parseInt(v[i].replaceAll("[^0-9].*$", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private static String slurp(InputStream in) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            in.close();
        }
    }
}
