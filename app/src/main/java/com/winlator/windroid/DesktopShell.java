package com.winlator.windroid;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;

import com.winlator.R;
import com.winlator.XServerDisplayActivity;
import com.winlator.container.Container;
import com.winlator.core.FileUtils;
import com.winlator.core.WineUtils;
import com.winlator.xserver.Window;
import com.winlator.xserver.WindowManager;
import com.winlator.xserver.XLock;
import com.winlator.xserver.XServer;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Taskbar and Start menu drawn over the running Wine desktop. */
@SuppressLint("ViewConstructor")
public class DesktopShell extends FrameLayout implements WindowManager.OnWindowModificationListener {
    private static final int BAR_HEIGHT = 48;
    private static final int COLUMNS = 6;
    private static final long REFRESH_DELAY = 250;
    private static final int SW_MINIMIZE = 6;
    private static final int SW_RESTORE = 9;
    private static final String[][] APPS = {
        {"Files", "F", "C:\\windows\\wfm.exe"},
        {"Notepad", "N", "C:\\windows\\notepad.exe"},
        {"WordPad", "W", "C:\\windows\\system32\\write.exe"},
        {"Internet", "e", "C:\\windows\\system32\\iexplore.exe"},
        {"7-Zip", "7z", "Z:\\opt\\apps\\7-Zip\\7zFM.exe"},
        {"WineMine", "M", "C:\\windows\\system32\\winemine.exe"},
        {"Terminal", ">_", "C:\\windows\\system32\\cmd.exe"},
        {"Task Manager", "TM", "C:\\windows\\system32\\taskmgr.exe"},
        {"3D Test", "3D", "Z:\\opt\\apps\\TestD3D.exe"},
        {"GPU Info", "GP", "Z:\\opt\\apps\\GPUInfo.exe"},
        {"Registry", "R", "C:\\windows\\regedit.exe"},
        {"Wine Settings", "S", "C:\\windows\\system32\\winecfg.exe"}
    };

    private static final class Task {
        final String title;
        final String className;
        final long handle;
        final boolean minimized;
        final Bitmap icon;

        Task(String title, String className, long handle, boolean minimized, Bitmap icon) {
            this.title = title;
            this.className = className;
            this.handle = handle;
            this.minimized = minimized;
            this.icon = icon;
        }
    }

    private final XServerDisplayActivity activity;
    private final XServer xServer;
    private final Runnable openQuickSettings;
    private final Runnable shutDown;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LinearLayout bar;
    private final LinearLayout taskList;
    private final LinearLayout startMenu;
    private final GridLayout results;
    private final TextView message;
    private final EditText search;
    private final Runnable refresh = this::refreshTasks;
    private List<ProgramFinder.Program> programs = new ArrayList<>();
    private boolean scanning = false;
    private boolean fullscreen = false;
    private long lastRaised = 0;

    public DesktopShell(XServerDisplayActivity activity, Runnable openQuickSettings, Runnable shutDown) {
        super(activity);
        this.activity = activity;
        this.xServer = activity.getXServer();
        this.openQuickSettings = openQuickSettings;
        this.shutDown = shutDown;

        search = createSearch();
        message = Ui.text(activity, "", 13, Ui.TEXT_DIM, false);
        message.setSingleLine(false);
        results = new GridLayout(activity);
        results.setColumnCount(COLUMNS);
        startMenu = createStartMenu();
        taskList = new LinearLayout(activity);
        taskList.setGravity(Gravity.CENTER_VERTICAL);
        bar = createBar();

        LayoutParams menuParams = new LayoutParams(Ui.dp(activity, 560), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL);
        menuParams.setMargins(0, Ui.dp(activity, 12), 0, Ui.dp(activity, BAR_HEIGHT + 10));
        addView(startMenu, menuParams);
        addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, BAR_HEIGHT), Gravity.BOTTOM));

        startMenu.setVisibility(GONE);
        xServer.windowManager.addOnWindowModificationListener(this);
    }

    private EditText createSearch() {
        EditText view = new EditText(activity);
        view.setHint("Search apps and games");
        view.setHintTextColor(Ui.TEXT_DIM);
        view.setTextColor(Ui.TEXT);
        view.setTextSize(14);
        view.setSingleLine(true);
        view.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        view.setPadding(Ui.dp(activity, 14), 0, Ui.dp(activity, 14), 0);
        view.setBackground(Ui.rounded(activity, Ui.CARD, 20));
        view.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                showResults();
            }

            @Override
            public void afterTextChanged(Editable text) {}
        });
        return view;
    }

    private LinearLayout createStartMenu() {
        LinearLayout menu = new LinearLayout(activity);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(Ui.rounded(activity, Ui.PANEL, 14));
        menu.setElevation(Ui.dp(activity, 12));
        menu.setClickable(true);
        int padding = Ui.dp(activity, 16);
        menu.setPadding(padding, padding, padding, Ui.dp(activity, 10));
        menu.addView(search, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 40)));

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);
        content.addView(message);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        scrollParams.topMargin = Ui.dp(activity, 10);
        menu.addView(scroll, scrollParams);

        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.addView(Ui.text(activity, "WinDroid", 14, Ui.TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView power = Ui.text(activity, "Shut down", 14, Ui.TEXT, false);
        power.setGravity(Gravity.CENTER);
        power.setPadding(padding, 0, padding, 0);
        power.setBackground(Ui.pressable(activity, Ui.CARD, 8));
        power.setOnClickListener((view) -> shutDown.run());
        footer.addView(power, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(activity, 40)));
        menu.addView(footer);
        return menu;
    }

    private LinearLayout createBar() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        layout.setBackgroundColor(Ui.BAR);
        layout.setClickable(true);
        layout.setPadding(Ui.dp(activity, 12), 0, Ui.dp(activity, 12), 0);

        ImageView start = new ImageView(activity);
        start.setImageResource(R.drawable.windroid_logo);
        start.setContentDescription("Start");
        int inset = Ui.dp(activity, 9);
        start.setPadding(inset, inset, inset, inset);
        start.setBackground(Ui.pressable(activity, 0, 8));
        start.setOnClickListener((view) -> toggleStartMenu());

        LinearLayout center = new LinearLayout(activity);
        center.setGravity(Gravity.CENTER_VERTICAL);
        center.addView(start, new LinearLayout.LayoutParams(Ui.dp(activity, 44), Ui.dp(activity, 44)));
        center.addView(taskList);
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        FrameLayout holder = new FrameLayout(activity);
        holder.addView(center, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        scroll.addView(holder);
        layout.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));

        LinearLayout tray = new LinearLayout(activity);
        tray.setOrientation(LinearLayout.VERTICAL);
        tray.setGravity(Gravity.CENTER);
        tray.setContentDescription("Quick settings");
        tray.setPadding(Ui.dp(activity, 12), 0, Ui.dp(activity, 12), 0);
        tray.setBackground(Ui.pressable(activity, 0, 8));
        tray.setOnClickListener((view) -> {
            closeStartMenu();
            openQuickSettings.run();
        });
        tray.addView(createClock("HH:mm", "h:mm a", 13, Ui.TEXT));
        tray.addView(createClock("d MMM", "d MMM", 11, Ui.TEXT_DIM));
        layout.addView(tray, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(activity, 44)));
        return layout;
    }

    private TextClock createClock(String format24, String format12, float size, int color) {
        TextClock clock = new TextClock(activity);
        clock.setFormat24Hour(format24);
        clock.setFormat12Hour(format12);
        clock.setTextSize(size);
        clock.setTextColor(color);
        clock.setGravity(Gravity.CENTER);
        return clock;
    }

    private void toggleStartMenu() {
        if (startMenu.getVisibility() == VISIBLE) {
            closeStartMenu();
            return;
        }
        search.setText("");
        startMenu.setVisibility(VISIBLE);
        startMenu.setAlpha(0);
        startMenu.setTranslationY(Ui.dp(activity, 40));
        startMenu.animate().alpha(1).translationY(0).setDuration(160).start();
        showResults();
        scanPrograms();
    }

    private void closeStartMenu() {
        if (startMenu.getVisibility() != VISIBLE) return;
        startMenu.setVisibility(GONE);
        search.clearFocus();
        android.view.inputmethod.InputMethodManager keyboard = (android.view.inputmethod.InputMethodManager)activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(getWindowToken(), 0);
    }

    /** While the search box is in use, keys belong to it and not to the Windows program behind it. */
    public boolean isTyping() {
        return startMenu.getVisibility() == VISIBLE && search.hasFocus();
    }

    /** Returns true when the shell used the Back press itself. */
    public boolean onBackPressed() {
        if (startMenu.getVisibility() == VISIBLE) closeStartMenu();
        else bar.setVisibility(bar.getVisibility() == VISIBLE ? GONE : VISIBLE);
        return true;
    }

    private void scanPrograms() {
        if (scanning) return;
        scanning = true;
        File driveC = new File(activity.getContainer().getRootDir(), ".wine/drive_c");
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        worker.execute(() -> {
            List<ProgramFinder.Program> found = ProgramFinder.find(downloads, new File(driveC, "Program Files"), new File(driveC, "Program Files (x86)"), new File(driveC, "Games"));
            post(() -> {
                programs = found;
                scanning = false;
                showResults();
            });
        });
    }

    private void showResults() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ENGLISH);
        results.removeAllViews();
        for (String[] app : APPS) {
            if (app[0].toLowerCase(Locale.ENGLISH).contains(query)) addResult(app[0], new Ui.Tile(app[1], app[0]), () -> run(app[2]));
        }
        for (ProgramFinder.Program program : programs) {
            String text = (program.title + " " + program.folder()).toLowerCase(Locale.ENGLISH);
            if (text.contains(query)) {
                String letter = program.title.isEmpty() ? "?" : program.title.substring(0, 1).toUpperCase(Locale.ENGLISH);
                addResult(program.title, new Ui.Tile(letter, program.title), () -> run(program));
            }
        }
        if (scanning) message.setText("Looking for games...");
        else if (programs.isEmpty()) message.setText("Put your games' folders in Downloads and they will show up here.");
        else message.setText(results.getChildCount() == 0 ? "Nothing found." : "");
    }

    private void addResult(String title, Drawable icon, Runnable action) {
        LinearLayout item = new LinearLayout(activity);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setBackground(Ui.pressable(activity, 0, 8));
        item.setContentDescription(title);
        ImageView image = new ImageView(activity);
        image.setImageDrawable(icon);
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        item.addView(image, new LinearLayout.LayoutParams(Ui.dp(activity, 36), Ui.dp(activity, 36)));
        TextView label = Ui.text(activity, title, 11, Ui.TEXT, false);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = Ui.dp(activity, 5);
        item.addView(label, labelParams);
        item.setOnClickListener((view) -> {
            closeStartMenu();
            action.run();
        });
        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = Ui.dp(activity, 88);
        params.height = Ui.dp(activity, 78);
        results.addView(item, params);
    }

    private void run(String dosPath) {
        activity.getWinHandler().exec(dosPath, null);
    }

    private void run(ProgramFinder.Program program) {
        Container container = activity.getContainer();
        String dosPath = WineUtils.unixToDOSPath(program.file.getPath(), container);
        File script = new File(container.getRootDir(), ".wine/drive_c/windows/windroid-launch.bat");
        FileUtils.writeString(script, LaunchScript.forProgram(dosPath));
        activity.getWinHandler().exec("C:\\windows\\system32\\cmd.exe", "/c C:\\windows\\windroid-launch.bat");
    }

    private void collectTasks(Window window, Map<Long, Task> tasks, boolean[] coversScreen) {
        if (!window.isRenderable()) return;
        boolean isRoot = window == xServer.windowManager.rootWindow;
        if (!isRoot && !window.isDesktopWindow()) {
            boolean covers = window.getWidth() >= xServer.screenInfo.width && window.getHeight() >= xServer.screenInfo.height;
            if (covers && !window.isIconic()) coversScreen[0] = true;
            String title = window.getName();
            long handle = window.getHandle();
            if (!title.isEmpty() && handle != 0) {
                tasks.put(handle, new Task(title, window.getClassName(), handle, window.isIconic(), xServer.pixmapManager.getWindowIcon(window)));
            }
        }
        for (Window child : window.getChildren()) collectTasks(child, tasks, coversScreen);
    }

    private void refreshTasks() {
        Map<Long, Task> tasks = new LinkedHashMap<>();
        boolean[] coversScreen = {false};
        try (XLock lock = xServer.lock(XServer.Lockable.WINDOW_MANAGER, XServer.Lockable.DRAWABLE_MANAGER)) {
            collectTasks(xServer.windowManager.rootWindow, tasks, coversScreen);
        }

        taskList.removeAllViews();
        List<Long> order = new ArrayList<>(tasks.keySet());
        order.sort(Long::compare);
        for (long handle : order) taskList.addView(createTaskButton(tasks.get(handle)));

        if (coversScreen[0] != fullscreen) {
            fullscreen = coversScreen[0];
            bar.setVisibility(fullscreen ? GONE : VISIBLE);
            if (fullscreen) closeStartMenu();
        }
    }

    private View createTaskButton(Task task) {
        ImageView button = new ImageView(activity);
        button.setImageDrawable(task.icon != null
            ? new BitmapDrawable(getResources(), task.icon)
            : new Ui.Tile(task.title.substring(0, 1).toUpperCase(Locale.ENGLISH), task.title));
        button.setScaleType(task.icon != null ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.FIT_XY);
        button.setContentDescription(task.title);
        button.setTooltipText(task.title);
        button.setAlpha(task.minimized ? 0.55f : 1f);
        int inset = Ui.dp(activity, 9);
        button.setPadding(inset, inset, inset, inset);
        button.setBackground(Ui.pressable(activity, task.minimized ? 0 : Ui.CARD, 8));
        button.setOnClickListener((view) -> {
            closeStartMenu();
            if (task.minimized) {
                activity.getWinHandler().showWindow(task.handle, SW_RESTORE);
                activity.getWinHandler().bringToFront(task.className, task.handle);
                lastRaised = task.handle;
            }
            else if (lastRaised == task.handle) {
                activity.getWinHandler().showWindow(task.handle, SW_MINIMIZE);
                lastRaised = 0;
            }
            else {
                activity.getWinHandler().bringToFront(task.className, task.handle);
                lastRaised = task.handle;
            }
            scheduleRefresh();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Ui.dp(activity, 44), Ui.dp(activity, 40));
        params.leftMargin = Ui.dp(activity, 4);
        button.setLayoutParams(params);
        return button;
    }

    private void scheduleRefresh() {
        removeCallbacks(refresh);
        postDelayed(refresh, REFRESH_DELAY);
    }

    @Override
    public void onMapWindow(Window window) {
        scheduleRefresh();
    }

    @Override
    public void onUnmapWindow(Window window) {
        scheduleRefresh();
    }

    @Override
    public void onUpdateWindowGeometry(Window window, boolean resized) {
        if (resized) scheduleRefresh();
    }

    public void destroy() {
        xServer.windowManager.removeOnWindowModificationListener(this);
        removeCallbacks(refresh);
        worker.shutdownNow();
    }
}
