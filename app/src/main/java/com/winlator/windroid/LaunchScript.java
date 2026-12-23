package com.winlator.windroid;

/** Builds the batch file that starts a program from its own folder, which most games require. */
public final class LaunchScript {
    private LaunchScript() {}

    public static String forProgram(String dosPath) {
        String path = dosPath.replace('/', '\\');
        int separator = path.lastIndexOf('\\');
        String dir = path.substring(0, separator);
        if (dir.endsWith(":")) dir += "\\";
        String file = path.substring(separator + 1);
        String command = file.toLowerCase(java.util.Locale.ENGLISH).endsWith(".msi")
            ? "start \"\" msiexec /i \"" + escape(file) + "\""
            : "start \"\" \"" + escape(file) + "\"";
        return "@echo off\r\ncd /d \"" + escape(dir) + "\"\r\n" + command + "\r\n";
    }

    private static String escape(String value) {
        return value.replace("%", "%%");
    }
}
