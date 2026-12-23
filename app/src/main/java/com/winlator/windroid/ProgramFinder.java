package com.winlator.windroid;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Finds Windows programs in a folder tree. No Android dependencies, so it can be tested on a PC. */
public final class ProgramFinder {
    private static final int MAX_DEPTH = 5;
    private static final int MAX_RESULTS = 200;
    private static final Set<String> SKIPPED_DIRS = new HashSet<>(Arrays.asList(
        "common files", "internet explorer", "windows media player", "windows nt", "_commonredist", "redist", "android"));
    private static final String[] SKIPPED_NAMES = {"unins", "crashhandler", "crashreport", "crashpad", "vcredist", "vc_redist", "dxsetup", "dotnetfx"};

    public static final class Program {
        public final File file;
        public final String title;

        Program(File file) {
            this.file = file;
            String name = file.getName();
            this.title = name.substring(0, name.lastIndexOf('.'));
        }

        public String folder() {
            File parent = file.getParentFile();
            return parent != null ? parent.getName() : "";
        }
    }

    private ProgramFinder() {}

    public static List<Program> find(File... roots) {
        List<Program> result = new ArrayList<>();
        for (File root : roots) collect(root, 0, result);
        result.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        return result;
    }

    private static void collect(File dir, int depth, List<Program> result) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (result.size() >= MAX_RESULTS) return;
            String name = file.getName().toLowerCase(Locale.ENGLISH);
            if (file.isDirectory()) {
                if (depth < MAX_DEPTH && !name.startsWith(".") && !SKIPPED_DIRS.contains(name)) collect(file, depth + 1, result);
            }
            else if (isProgram(name)) result.add(new Program(file));
        }
    }

    static boolean isProgram(String lowerCaseName) {
        if (!lowerCaseName.endsWith(".exe") && !lowerCaseName.endsWith(".msi")) return false;
        for (String skipped : SKIPPED_NAMES) if (lowerCaseName.startsWith(skipped)) return false;
        return true;
    }
}
