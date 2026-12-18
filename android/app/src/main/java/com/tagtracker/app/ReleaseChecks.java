package com.tagtracker.app;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Android-independent checks shared with the release tests. */
final class ReleaseChecks {
    static final String APK = "FindLog.apk";
    private static final Pattern TAG = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]{0,79}-jp\\.([1-9][0-9]{0,9})");
    private static final long MAX_BYTES = 512L * 1024 * 1024;

    private ReleaseChecks() {}

    static int code(String tag) throws IOException {
        Matcher m = TAG.matcher(tag);
        if (m.matches()) {
            long n = Long.parseLong(m.group(1));
            if (n <= Integer.MAX_VALUE) return (int) n;
        }
        throw new IOException("FindLog のバージョン番号が不正です。");
    }

    static void checkAsset(long size, String digest) throws IOException {
        if (size < 1 || size > MAX_BYTES || !digest.matches("sha256:[A-Fa-f0-9]{64}"))
            throw new IOException("APK のサイズまたは SHA-256 を確認できません。");
    }

    static void checkUrl(URL url) throws IOException {
        String host = url.getHost();
        if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || (url.getPort() != -1 && url.getPort() != 443)
                || !("github.com".equals(host) || "api.github.com".equals(host)
                        || host.endsWith(".githubusercontent.com")))
            throw new IOException("更新の配布元が一致しません。");
    }

    interface Progress {
        void update(int percent) throws IOException;
    }

    static void copyVerified(InputStream in, OutputStream out, long size, String digest,
                             Progress progress) throws IOException {
        checkAsset(size, digest);
        MessageDigest hash;
        try {
            hash = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        int n;
        long count = 0;
        byte[] buf = new byte[65536];
        while ((n = in.read(buf)) != -1) {
            count += n;
            if (count > size) throw new IOException("APK が指定サイズを超えています。");
            hash.update(buf, 0, n);
            out.write(buf, 0, n);
            progress.update((int) (count * 100L / size));
        }
        if (count != size) throw new IOException("ダウンロードが途中で終了しました。");
        StringBuilder hex = new StringBuilder("sha256:");
        for (byte b : hash.digest()) {
            hex.append(Character.forDigit((b & 255) >> 4, 16));
            hex.append(Character.forDigit(b & 15, 16));
        }
        if (!digest.equalsIgnoreCase(hex.toString()))
            throw new IOException("APK の SHA-256 が一致しません。");
    }

    static void checkIdentity(String expectedId, String actualId, String tag, String version,
                              long installed, long candidate, byte[] signer, byte[] newSigner)
            throws IOException {
        if (!expectedId.equals(actualId) || !tag.equals(version)
                || candidate <= installed || candidate != code(tag))
            throw new IOException("アプリの ID またはバージョンが一致しません。");
        if (signer == null || newSigner == null || signer.length == 0
                || !MessageDigest.isEqual(signer, newSigner))
            throw new IOException("インストール中の FindLog と署名が一致しません。");
    }
}
