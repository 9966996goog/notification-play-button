package com.muse996.listenbar.lite;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class MainActivity extends Activity {
    private TextView statusView;
    private TextView seenView;
    private Button listenerButton;
    private Button notificationButton;
    private Button overlayButton;
    private Button fadeButton;
    private Button doubleTapButton;
    private Button edgeButton;
    private EditText packageInput;
    private LinearLayout packageList;
    private boolean permissionPromptDismissed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B0F14"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(22);
        root.setPadding(pad, dp(34), pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        TextView title = text("通知栏播放键", 30, "#FFFFFF", true);
        root.addView(title);

        TextView version = text("v0.06", 14, "#9CA3AF", false);
        version.setPadding(0, dp(6), 0, dp(24));
        root.addView(version);

        statusView = cardText();
        root.addView(statusView);

        listenerButton = button("打开通知使用权设置", "#F97316");
        listenerButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                openListenerSettings();
            }
        });
        root.addView(listenerButton, buttonParams());

        notificationButton = button("允许发通知", "#1F2937");
        notificationButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                requestNotificationPermission();
            }
        });
        root.addView(notificationButton, buttonParams());







        TextView packageTitle = text("自己加包名", 17, "#FFFFFF", true);
        packageTitle.setPadding(0, dp(14), 0, dp(4));
        root.addView(packageTitle);

        TextView packageHint = text(
                "内置番茄 Play 版与红果。其他软件填包名添加",
                13, "#9CA3AF", false);
        packageHint.setPadding(0, 0, 0, dp(10));
        root.addView(packageHint);

        packageInput = new EditText(this);
        packageInput.setHint("例如 com.example.read");
        packageInput.setHintTextColor(Color.parseColor("#6B7280"));
        packageInput.setTextColor(Color.WHITE);
        packageInput.setTextSize(15);
        packageInput.setSingleLine(true);
        packageInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        packageInput.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#151B24"));
        inputBg.setCornerRadius(dp(16));
        packageInput.setBackground(inputBg);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        inputParams.bottomMargin = dp(10);
        root.addView(packageInput, inputParams);

        Button addButton = button("添加这个包名", "#F97316");
        addButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                addPackage();
            }
        });
        root.addView(addButton, buttonParams());

        packageList = new LinearLayout(this);
        packageList.setOrientation(LinearLayout.VERTICAL);
        root.addView(packageList);

        TextView help = text("听书时下拉通知栏使用播放键", 15, "#D1D5DB", false);
        help.setPadding(0, dp(24), 0, 0);
        help.setLineSpacing(0, 1.25f);
        root.addView(help);

        seenView = text("", 12, "#6B7280", false);
        seenView.setPadding(0, dp(28), 0, 0);
        root.addView(seenView);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isListenerEnabled()) {
            try {
                NotificationListenerService.requestRebind(
                        new ComponentName(this, ListenService.class));
            } catch (Exception ignored) {
            }
            try {
                startForegroundService(new Intent(this, AliveService.class));
            } catch (Exception ignored) {
            }
        }
        refreshUi();
        promptMissingPermissions();
    }

    private void promptMissingPermissions() {
        if (permissionPromptDismissed) return;
        final boolean listenerOn = isListenerEnabled();
        final boolean notificationOn = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        if (listenerOn && notificationOn) return;
        StringBuilder message = new StringBuilder();
        if (!listenerOn) message.append("通知使用权未开启\n");
        if (!notificationOn) message.append("发通知未开启\n");
        new AlertDialog.Builder(this)
                .setTitle("权限未开启")
                .setMessage(message.toString())
                .setPositiveButton("去设置", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (!listenerOn) {
                            openListenerSettings();
                        } else {
                            requestNotificationPermission();
                        }
                    }
                })
                .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        permissionPromptDismissed = true;
                    }
                })
                .show();
    }

    private String[] liveStatus() {
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> controllers = manager.getActiveSessions(
                    new ComponentName(this, ListenService.class));
            StringBuilder seen = new StringBuilder();
            MediaController chosen = null;
            for (MediaController controller : controllers) {
                String pkg = controller.getPackageName();
                if (pkg != null && seen.indexOf(pkg) < 0) {
                    if (seen.length() > 0) seen.append('\n');
                    seen.append(pkg);
                }
                if (!Engine.get(this).isTarget(pkg)) {
                    continue;
                }
                PlaybackState state = controller.getPlaybackState();
                boolean playing = state != null
                        && state.getState() == PlaybackState.STATE_PLAYING;
                if (chosen == null || playing) chosen = controller;
                if (playing) break;
            }
            if (chosen == null) {
                return new String[]{"未检测到听书", seen.toString()};
            }
            String source = ListenService.HONGGUO_PACKAGE.equals(chosen.getPackageName())
                    ? "红果听书"
                    : (ListenService.FANQIE_PACKAGE.equals(chosen.getPackageName())
                    ? "番茄听书" : "听书");
            PlaybackState state = chosen.getPlaybackState();
            boolean playing = state != null
                    && state.getState() == PlaybackState.STATE_PLAYING;
            String title = null;
            MediaMetadata metadata = chosen.getMetadata();
            if (metadata != null) {
                CharSequence value = metadata.getText(MediaMetadata.METADATA_KEY_TITLE);
                if (value == null) {
                    value = metadata.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                }
                if (value != null) title = value.toString();
            }
            if (title == null || title.trim().isEmpty()) title = source;
            return new String[]{
                    source + (playing ? "正在播放：" : "已暂停：") + title,
                    seen.toString()};
        } catch (Exception e) {
            return null;
        }
    }

    private void refreshUi() {
        boolean listenerOn = isListenerEnabled();
        boolean notificationOn = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;

        String[] live = listenerOn ? liveStatus() : null;
        String detected;
        String seen;
        if (live != null) {
            detected = live[0];
            seen = live[1];
        } else {
            detected = "检测中";
            seen = "";
        }

        statusView.setText(
                "通知使用权：" + (listenerOn ? "开" : "关") + "\n"
                        + "发通知：" + (notificationOn ? "开" : "关") + "\n"
                        + "现在：" + detected);

        listenerButton.setText("打开通知使用权设置");
        listenerButton.setVisibility(listenerOn ? View.GONE : View.VISIBLE);
        notificationButton.setVisibility(notificationOn ? View.GONE : View.VISIBLE);

        refreshPackageList();

        if (seen == null || seen.trim().isEmpty()) {
            seenView.setText("检测到的播放软件：暂无");
        } else {
            seenView.setText("检测到的播放软件：\n" + seen);
        }
    }

    private boolean isListenerEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName component = new ComponentName(this, ListenService.class);
        String flattened = component.flattenToString();
        String shortFlattened = component.flattenToShortString();
        for (String item : enabled.split(":")) {
            if (flattened.equals(item) || shortFlattened.equals(item)) return true;
        }
        return false;
    }

    private void openListenerSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            startActivity(intent);
            Toast.makeText(this, "开启通知使用权", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "无法打开设置", Toast.LENGTH_SHORT).show();
        }
    }

    private java.util.List<String> customPackages() {
        java.util.List<String> list = new java.util.ArrayList<String>();
        String saved = getSharedPreferences("listen_bar", Context.MODE_PRIVATE)
                .getString("custom_packages", "");
        if (saved != null) {
            for (String item : saved.split("\n")) {
                String value = item.trim();
                if (!value.isEmpty() && !list.contains(value)) list.add(value);
            }
        }
        return list;
    }

    private void saveCustomPackages(java.util.List<String> list) {
        StringBuilder builder = new StringBuilder();
        for (String item : list) {
            if (builder.length() > 0) builder.append('\n');
            builder.append(item);
        }
        getSharedPreferences("listen_bar", Context.MODE_PRIVATE)
                .edit().putString("custom_packages", builder.toString()).apply();
    }

    private void addPackage() {
        String value = packageInput.getText().toString().trim();
        if (!value.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) {
            Toast.makeText(this, "包名格式错误", Toast.LENGTH_SHORT).show();
            return;
        }
        if (ListenService.FANQIE_PACKAGE.equals(value)
                || ListenService.HONGGUO_PACKAGE.equals(value)) {
            Toast.makeText(this, "已内置", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.List<String> list = customPackages();
        if (list.contains(value)) {
            Toast.makeText(this, "已添加", Toast.LENGTH_SHORT).show();
            return;
        }
        list.add(value);
        saveCustomPackages(list);
        packageInput.setText("");
        refreshUi();
        Toast.makeText(this, "添加成功", Toast.LENGTH_SHORT).show();
    }

    private void refreshPackageList() {
        if (packageList == null) return;
        packageList.removeAllViews();
        for (final String pkg : customPackages()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(8), dp(8), dp(8));
            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(Color.parseColor("#151B24"));
            rowBg.setCornerRadius(dp(14));
            row.setBackground(rowBg);

            TextView label = text(pkg, 14, "#FFFFFF", false);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            Button delete = new Button(this);
            delete.setText("删除");
            delete.setTextSize(13);
            delete.setTextColor(Color.parseColor("#FCA5A5"));
            delete.setAllCaps(false);
            delete.setBackgroundColor(Color.TRANSPARENT);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    java.util.List<String> list = customPackages();
                    list.remove(pkg);
                    saveCustomPackages(list);
                    refreshUi();
                    Toast.makeText(MainActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                }
            });
            row.addView(delete, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)));

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(8);
            packageList.addView(row, rowParams);
        }
    }

    private void togglePref(String key, String label) {
        SharedPreferences prefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        boolean on = !prefs.getBoolean(key, true);
        prefs.edit().putBoolean(key, on).apply();
        refreshUi();
        Toast.makeText(this, label + (on ? "已开" : "已关"), Toast.LENGTH_SHORT).show();
    }

    private void toggleOverlay() {
        SharedPreferences prefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        boolean on = !prefs.getBoolean("overlay_enabled", false);
        prefs.edit().putBoolean("overlay_enabled", on).apply();
        refreshUi();
        if (on && !Settings.canDrawOverlays(this)) {
            try {
                Intent intent = new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(intent);
                Toast.makeText(this, "把「允许显示在其他应用上层」打开", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "打不开悬浮权限设置页", Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, on ? "悬浮窗已开，听书时会出现" : "悬浮窗已关",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 996);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        refreshUi();
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "发通知已开启", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView text(String value, int size, String color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(Color.parseColor(color));
        if (bold) view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        return view;
    }

    private TextView cardText() {
        TextView view = text("", 16, "#FFFFFF", false);
        view.setLineSpacing(0, 1.35f);
        view.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.parseColor("#151B24"));
        background.setCornerRadius(dp(18));
        view.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(16);
        view.setLayoutParams(params);
        return view;
    }

    private Button button(String label, String color) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(16);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.parseColor(color));
        background.setCornerRadius(dp(16));
        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(Color.parseColor("#66FFFFFF")),
                background,
                null);
        button.setBackground(ripple);
        return button;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        params.bottomMargin = dp(12);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
