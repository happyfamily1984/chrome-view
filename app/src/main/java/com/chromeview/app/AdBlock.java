package com.chromeview.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 광고 차단. 광고 서버 도메인 목록(StevenBlack hosts, MIT + 한국 광고 네트워크)을 해시로 들고 있다가,
 * 페이지가 그 도메인(또는 하위 도메인)에서 무언가를 불러오려 하면 빈 응답을 돌려준다.
 * 목록은 tools/make_adblock.py 로 만든 assets/adblock.bin (8만여 개, 640KB 의 정렬된 64비트 해시).
 * 사이트별로 끌 수 있다(차단 때문에 사이트가 제대로 안 될 때).
 */
final class AdBlock {
    private static volatile long[] hashes;
    private static volatile Set<String> allowedSites = new HashSet<>();
    private static volatile boolean enabled = true;

    private AdBlock() {
    }

    /** 앱 시작 때 한 번, 백그라운드에서 목록을 읽는다. */
    static void load(Context c) {
        Context app = c.getApplicationContext();
        SharedPreferences p = prefs(app);
        enabled = app.getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("adblock", true);
        allowedSites = new HashSet<>(p.getStringSet("allow", new HashSet<>()));
        new Thread(() -> {
            try (InputStream in = app.getAssets().open("adblock.bin");
                 DataInputStream d = new DataInputStream(new java.io.BufferedInputStream(in, 65536))) {
                int n = in.available() / 8;
                long[] h = new long[n];
                for (int i = 0; i < n; i++) h[i] = d.readLong();
                hashes = h;
            } catch (Exception e) {
                Diag.log(app, "광고 차단 목록을 읽지 못함: " + e);
            }
        }, "adblock-load").start();
    }

    static boolean isEnabled() {
        return enabled;
    }

    static void setEnabled(Context c, boolean on) {
        enabled = on;
        c.getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("adblock", on).apply();
    }

    /** 이 사이트(페이지 주소의 호스트)에서 광고 차단을 켜 둘지. */
    static boolean activeFor(String pageHost) {
        return enabled && (pageHost == null || !allowedSites.contains(site(pageHost)));
    }

    static void setAllowed(Context c, String pageHost, boolean allow) {
        if (pageHost == null) return;
        Set<String> s = new HashSet<>(allowedSites);
        if (allow) s.add(site(pageHost));
        else s.remove(site(pageHost));
        allowedSites = s;
        prefs(c).edit().putStringSet("allow", s).apply();
    }

    /** m.fmkorea.com, www.fmkorea.com 을 같은 사이트로 본다. */
    static String site(String host) {
        return host.toLowerCase(Locale.ROOT).replaceFirst("^(www|m)\\.", "");
    }

    /** 이 호스트(또는 상위 도메인)가 광고 서버 목록에 있는지. */
    static boolean isAdHost(String host) {
        long[] h = hashes;
        if (h == null || host == null) return false;
        String d = host.toLowerCase(Locale.ROOT);
        while (d.indexOf('.') > 0) {
            if (Arrays.binarySearch(h, fnv(d)) >= 0) return true;
            d = d.substring(d.indexOf('.') + 1);
        }
        return false;
    }

    static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
    }

    /** tools/make_adblock.py 와 같은 FNV-1a 64비트 해시. */
    static long fnv(String s) {
        long h = 0xcbf29ce484222325L;
        for (byte b : s.getBytes(StandardCharsets.UTF_8)) {
            h ^= (b & 0xff);
            h *= 0x100000001b3L;
        }
        return h;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("adblock", Context.MODE_PRIVATE);
    }
}
