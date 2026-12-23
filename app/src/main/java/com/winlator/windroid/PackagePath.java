package com.winlator.windroid;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Prebuilt binaries embed Winlator's data path. WinDroid's package name has the same length,
 * so the path can be rewritten in place without moving anything inside ELF or PE files.
 */
public final class PackagePath {
    private static final String UPSTREAM = "/data/data/com.winlator/";
    private static final String OURS = "/data/data/com.windroid/";
    private static final byte[] FROM = UPSTREAM.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] TO = OURS.getBytes(StandardCharsets.US_ASCII);
    private static final int BUFFER_SIZE = 64 * 1024;

    static {
        if (FROM.length != TO.length) throw new IllegalStateException("Package paths must have equal length");
    }

    private PackagePath() {}

    public static String rewrite(String value) {
        return value.replace(UPSTREAM, OURS);
    }

    public static boolean copy(InputStream in, OutputStream out) {
        try {
            byte[] buffer = new byte[BUFFER_SIZE + FROM.length];
            int held = 0;
            int read;
            while ((read = in.read(buffer, held, buffer.length - held)) != -1) {
                int length = held + read;
                replaceAll(buffer, length);
                held = partialMatchLength(buffer, length);
                out.write(buffer, 0, length - held);
                System.arraycopy(buffer, length - held, buffer, 0, held);
            }
            out.write(buffer, 0, held);
            out.flush();
            return true;
        }
        catch (IOException e) {
            return false;
        }
    }

    private static void replaceAll(byte[] buffer, int length) {
        int last = length - FROM.length;
        for (int i = 0; i <= last; i++) {
            if (buffer[i] == FROM[0] && matches(buffer, i, FROM.length)) {
                System.arraycopy(TO, 0, buffer, i, TO.length);
                i += TO.length - 1;
            }
        }
    }

    private static int partialMatchLength(byte[] buffer, int length) {
        for (int size = Math.min(FROM.length - 1, length); size > 0; size--) {
            if (matches(buffer, length - size, size)) return size;
        }
        return 0;
    }

    private static boolean matches(byte[] buffer, int offset, int size) {
        for (int i = 0; i < size; i++) if (buffer[offset + i] != FROM[i]) return false;
        return true;
    }
}
