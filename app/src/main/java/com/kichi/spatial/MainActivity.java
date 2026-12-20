package com.kichi.spatial;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private boolean manage;
    private EditText search;
    private LinearLayout apps;
    private SharedPreferences prefs;

    @Override public void onCreate(Bundle state) {
        // The starting window uses KichiLaunch. Keep Home instant on every return.
        setTheme(R.style.KichiTheme);
        super.onCreate(state);
        prefs = getSharedPreferences("visibility", MODE_PRIVATE);
        build();
        // The app icon enters the workspace. Android Home keeps the native launcher.
        if (state == null && !getIntent().hasCategory(Intent.CATEGORY_HOME)) {
            enterSpatialMode();
        }
    }

    private void enterSpatialMode() {
        launch(new Intent(this, SpatialActivity.class));
    }

    @Override public void onResume() {
        super.onResume();
        refresh();
    }

    private int dp(int n) {
        return Math.round(n * getResources().getDisplayMetrics().density);
    }

    private void button(LinearLayout parent, String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
    }

    private void launch(Intent i) {
        try {
            startActivity(i);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "No compatible app available", Toast.LENGTH_SHORT).show();
        }
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(Color.rgb(19, 28, 39));
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom);
                return insets;
            });
        }
        setContentView(root);
        getLayoutInflater().inflate(R.layout.kichi_header, root, true);
        button(root, "Enter Spatial Mode", this::enterSpatialMode);
        button(root, "Switch default Home app", () -> launch(new Intent(Settings.ACTION_HOME_SETTINGS)));
        button(root, "Play Store", () -> launch(new Intent(Intent.ACTION_VIEW,
                Uri.parse("market://search?q=apps&c=apps"))));
        button(root, "Manage hidden apps", () -> {
            manage = !manage;
            refresh();
        });

        search = new EditText(this);
        search.setSingleLine();
        search.setHint("Search installed apps");
        root.addView(search);
        ScrollView sc = new ScrollView(this);
        apps = new LinearLayout(this);
        apps.setOrientation(LinearLayout.VERTICAL);
        sc.addView(apps);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int f) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { refresh(); }
            @Override public void afterTextChanged(Editable e) {}
        });
    }

    private void refresh() {
        apps.removeAllViews();
        PackageManager pm = getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
        Collections.sort(list, new ResolveInfo.DisplayNameComparator(pm));
        String filter = search.getText().toString().toLowerCase(Locale.ROOT);
        for (ResolveInfo r : list) {
            String pkg = r.activityInfo.packageName;
            String label = r.loadLabel(pm).toString();
            if (pkg.equals(getPackageName()) || !label.toLowerCase(Locale.ROOT).contains(filter)) {
                continue;
            }
            boolean hidden = prefs.getBoolean(pkg, false);
            if (manage) {
                CheckBox box = new CheckBox(this);
                box.setText("Hide " + label);
                box.setChecked(hidden);
                box.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean(pkg, on).apply());
                apps.addView(box);
            } else if (!hidden) {
                Button b = new Button(this);
                b.setAllCaps(false);
                b.setText(label);
                b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                Drawable d = r.loadIcon(pm);
                d.setBounds(0, 0, dp(32), dp(32));
                b.setCompoundDrawablesRelative(d, null, null, null);
                b.setCompoundDrawablePadding(dp(8));
                b.setOnClickListener(v -> {
                    Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                    i.setComponent(new ComponentName(pkg, r.activityInfo.name));
                    launch(i);
                });
                apps.addView(b);
            }
        }
    }
}
