package com.winlator.windroid;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Point;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.winlator.MainActivity;
import com.winlator.R;
import com.winlator.XServerDisplayActivity;
import com.winlator.container.Container;
import com.winlator.container.ContainerManager;
import com.winlator.core.AppUtils;
import com.winlator.core.LocaleHelper;
import com.winlator.core.WineThemeManager;
import com.winlator.core.WineUtils;
import com.winlator.xenvironment.RootFS;
import com.winlator.xenvironment.RootFSInstaller;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

/** Lock screen. Sets everything up on first use, then starts the desktop. */
public class HomeActivity extends AppCompatActivity {
    private static final int STORAGE_REQUEST = 1;
    private static final int DESKTOP_HEIGHT = 720;
    private static final int WINDOWS_11 = 0;
    private static final String CONTAINER_KEY = "windroid_container_id";
    private static final String THEME = WineThemeManager.Theme.DARK + "," + WineThemeManager.BackgroundType.IMAGE + ",#0b1033," + Wallpaper.ID;
    private SharedPreferences preferences;
    private TextView startButton;
    private boolean busy = false;

    private static final class WallpaperView extends View {
        WallpaperView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Wallpaper.draw(canvas, getWidth(), getHeight());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppUtils.hideSystemUI(this);
        preferences = PreferenceManager.getDefaultSharedPreferences(this);
        if (!preferences.contains("move_cursor_to_touchpoint")) {
            preferences.edit()
                .putBoolean("move_cursor_to_touchpoint", true)
                .putBoolean("capture_pointer_on_external_mouse", false)
                .apply();
        }
        setContentView(createContent());
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LocaleHelper.setSystemLocale(newBase));
    }

    @Override
    protected void onResume() {
        super.onResume();
        setBusy(false);
    }

    private View createContent() {
        FrameLayout root = new FrameLayout(this);
        root.addView(new WallpaperView(this));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);

        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("h:mm");
        clock.setTextSize(64);
        clock.setTextColor(Ui.TEXT);
        center.addView(clock);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.windroid_logo);
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56));
        logoParams.topMargin = Ui.dp(this, 20);
        center.addView(logo, logoParams);
        center.addView(Ui.text(this, "WinDroid", 24, Ui.TEXT, true));

        startButton = Ui.text(this, "Start", 18, 0xff1b1433, true);
        startButton.setGravity(Gravity.CENTER);
        startButton.setBackground(Ui.pressable(this, Ui.ACCENT, 26));
        startButton.setOnClickListener((view) -> begin());
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(Ui.dp(this, 200), Ui.dp(this, 52));
        startParams.topMargin = Ui.dp(this, 20);
        center.addView(startButton, startParams);

        TextView advanced = Ui.text(this, "Advanced settings", 14, Ui.TEXT, false);
        advanced.setGravity(Gravity.CENTER);
        advanced.setBackground(Ui.pressable(this, 0, 22));
        advanced.setOnClickListener((view) -> startActivity(new Intent(this, MainActivity.class)));
        LinearLayout.LayoutParams advancedParams = new LinearLayout.LayoutParams(Ui.dp(this, 200), Ui.dp(this, 44));
        advancedParams.topMargin = Ui.dp(this, 6);
        center.addView(advanced, advancedParams);

        root.addView(center, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return root;
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        startButton.setText(busy ? "Getting ready..." : "Start");
        startButton.setEnabled(!busy);
    }

    private void begin() {
        if (busy) return;
        boolean allowed = ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
        if (!allowed) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE}, STORAGE_REQUEST);
            return;
        }
        setBusy(true);
        RootFS rootFS = RootFS.find(this);
        if (rootFS.isValid() && rootFS.getVersion() >= RootFSInstaller.LATEST_VERSION) openDesktop();
        else RootFSInstaller.install(this, (success) -> {
            if (success) openDesktop();
            else setBusy(false);
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != STORAGE_REQUEST) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) startButton.post(this::begin);
        else AppUtils.showToast(this, "WinDroid needs storage access to find your games");
    }

    private void openDesktop() {
        ContainerManager manager = new ContainerManager(this);
        Container container = manager.getContainerById(preferences.getInt(CONTAINER_KEY, 0));
        if (container == null) {
            ArrayList<Container> containers = manager.getContainers();
            if (!containers.isEmpty()) container = containers.get(0);
        }
        if (container != null) {
            startDesktop(container);
            return;
        }

        try {
            JSONObject data = new JSONObject();
            data.put("name", "WinDroid");
            data.put("screenSize", desktopSize());
            data.put("desktopTheme", THEME);
            manager.createContainerAsync(data, (created) -> {
                if (created != null) {
                    WineUtils.setWinVersion(created, WINDOWS_11);
                    startDesktop(created);
                }
                else {
                    setBusy(false);
                    AppUtils.showToast(this, "Could not create the desktop. Check your free storage.");
                }
            });
        }
        catch (JSONException e) {
            setBusy(false);
        }
    }

    /** Matches the phone's shape so the desktop fills the screen, at a height that is easy on the GPU. */
    private String desktopSize() {
        Point size = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(size);
        int width = Math.round((float)DESKTOP_HEIGHT * Math.max(size.x, size.y) / Math.min(size.x, size.y));
        return (width - width % 8) + "x" + DESKTOP_HEIGHT;
    }

    private void startDesktop(Container container) {
        preferences.edit().putInt(CONTAINER_KEY, container.id).apply();
        Intent intent = new Intent(this, XServerDisplayActivity.class);
        intent.putExtra("container_id", container.id);
        intent.putExtra("windroid_shell", true);
        startActivity(intent);
    }
}
