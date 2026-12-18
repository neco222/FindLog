package com.tagtracker.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class ReleaseChecksTest {
    interface Check { void run() throws IOException; }

    private static void reject(Check check) {
        try { check.run(); } catch (IOException expected) { return; }
        throw new AssertionError("Invalid input accepted");
    }

    public static void main(String[] args) throws IOException {
        if (!"FindLog.apk".equals(ReleaseChecks.APK)) throw new AssertionError("Unexpected asset");
        if (ReleaseChecks.code("v4.0-jp.5") != 5) throw new AssertionError("Legacy tag");
        byte[] cert = {1, 2};
        ReleaseChecks.checkIdentity("com.tagtracker.app.jp", "com.tagtracker.app.jp",
                "v4.1-jp.6", "v4.1-jp.6", 5, 6, cert, cert);
        String tag = "v3.23-jp.42";
        if (ReleaseChecks.code(tag) != 42) throw new AssertionError();
        for (String bad : new String[]{"v3.23", "x-jp.0", "v3.23-jp.01", "x-jp.9999999999",
                "../x-jp.1", "v3.23-jp.42\n", "v3.23-jp.42-beta"})
            reject(() -> ReleaseChecks.code(bad));

        ReleaseChecks.checkUrl(new URL("https://release-assets.githubusercontent.com/ok"));
        for (String bad : new String[]{"http://github.com", "https://github.com.evil.test",
                "https://evilgithubusercontent.com", "https://user@github.com", "https://github.com:444"})
            reject(() -> ReleaseChecks.checkUrl(new URL(bad)));

        byte[] data = "abc".getBytes(StandardCharsets.UTF_8);
        String sha = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ReleaseChecks.copyVerified(new ByteArrayInputStream(data), out, 3, sha, n -> {
            if (n != 100) throw new AssertionError();
        });
        if (!Arrays.equals(data, out.toByteArray())) throw new AssertionError();
        for (long size : new long[]{-1, 0, 2, 4, Long.MAX_VALUE})
            reject(() -> ReleaseChecks.copyVerified(new ByteArrayInputStream(data), out, size, sha, n -> {}));
        for (String bad : new String[]{"", "sha1:bad", sha.substring(0, sha.length() - 1) + "f"})
            reject(() -> ReleaseChecks.copyVerified(new ByteArrayInputStream(data), out, 3, bad, n -> {}));

        ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 41, 42, data, data);
        reject(() -> ReleaseChecks.checkIdentity("jp", "en", tag, tag, 41, 42, data, data));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, "v1-jp.42", 41, 42, data, data));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 42, 42, data, data));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 43, 42, data, data));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 41, 43, data, data));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 41, 42, data, new byte[]{0}));
        reject(() -> ReleaseChecks.checkIdentity("jp", "jp", tag, tag, 41, 42, null, null));
        System.out.println("ReleaseChecks passed");
    }
}
