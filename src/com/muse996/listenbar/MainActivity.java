package com.muse996.listenbar;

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
import android.view.MotionEvent;
import android.graphics.RectF;
import android.graphics.Paint;
import android.graphics.Canvas;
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
import android.widget.SeekBar;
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
    private Button stickButton;
    private Button splitPositionButton;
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

        TextView title = text("通知栏播放键特别版", 30, "#FFFFFF", true);
        root.addView(title);

        TextView version = text("v0.49", 14, "#9CA3AF", false);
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

        overlayButton = button("悬浮窗：关", "#1F2937");
        overlayButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleOverlay();
            }
        });
        overlayButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showSizeDialog();
                return true;
            }
        });
        root.addView(overlayButton, buttonParams());

        fadeButton = button("自动变淡：开", "#1F2937");
        fadeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePref("overlay_fade", "自动变淡");
            }
        });
        fadeButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showFadeAlphaDialog();
                return true;
            }
        });
        root.addView(fadeButton, buttonParams());



        doubleTapButton = button("双击开关：开", "#1F2937");
        doubleTapButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePref("overlay_double_tap", "双击开关");
            }
        });
        root.addView(doubleTapButton, buttonParams());

        stickButton = button("贴边常驻：关", "#1F2937");
        stickButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePref("overlay_stick_side", "贴边常驻");
            }
        });
        stickButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View view) {
                showStickSideDialog();
                return true;
            }
        });
        root.addView(stickButton, buttonParams());

        splitPositionButton = button("横竖位置分开：开", "#1F2937");
        splitPositionButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                togglePref("overlay_split_position", "横竖位置分开");
            }
        });
        root.addView(splitPositionButton, buttonParams());


        TextView packageTitle = text("自己加包名", 17, "#FFFFFF", true);
        packageTitle.setPadding(0, dp(14), 0, dp(4));
        root.addView(packageTitle);

        TextView packageHint = text(
                "番茄 Play 版和红果已经内置。别的听书软件，把它的包名填进来点添加，就会一起接管。",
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
        final boolean overlayOn = getSharedPreferences("listen_bar", Context.MODE_PRIVATE)
                .getBoolean("overlay_enabled", false);
        final boolean overlayAllowed = Settings.canDrawOverlays(this);
        final boolean overlayMissing = overlayOn && !overlayAllowed;
        if (listenerOn && notificationOn && !overlayMissing) return;
        StringBuilder message = new StringBuilder();
        if (!listenerOn) message.append("通知使用权未开启\n");
        if (!notificationOn) message.append("发通知未开启\n");
        if (overlayMissing) message.append("悬浮窗权限未开启\n");
        new AlertDialog.Builder(this)
                .setTitle("权限未开启")
                .setMessage(message.toString().trim())
                .setPositiveButton("去设置", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (!listenerOn) {
                            openListenerSettings();
                        } else if (!notificationOn) {
                            requestNotificationPermission();
                        } else {
                            try {
                                startActivity(new Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:" + getPackageName())));
                            } catch (Exception ignored) {
                            }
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
                return new String[]{"还没检测到番茄或红果听书", seen.toString()};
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
            detected = "正在重新检测，稍等几秒再打开这一页";
            seen = "";
        }

        statusView.setText(
                "通知使用权：" + (listenerOn ? "开" : "关") + "\n"
                        + "发通知：" + (notificationOn ? "开" : "关") + "\n"
                        + "现在：" + detected);

        listenerButton.setText("打开通知使用权设置");
        listenerButton.setVisibility(listenerOn ? View.GONE : View.VISIBLE);
        boolean overlayOn = getSharedPreferences("listen_bar", Context.MODE_PRIVATE)
                .getBoolean("overlay_enabled", false);
        boolean overlayAllowed = Settings.canDrawOverlays(this);
        overlayButton.setText("悬浮窗：" + (overlayOn ? "开" : "关")
                + (overlayOn && !overlayAllowed ? "（还没给悬浮权限）" : ""));
        SharedPreferences overlayPrefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        fadeButton.setText("自动变淡：" + (overlayPrefs.getBoolean("overlay_fade", true) ? "开" : "关")
                + " · " + overlayPrefs.getInt("overlay_fade_seconds", 4) + "秒"
                + " · " + overlayPrefs.getInt("overlay_fade_alpha", 35) + "%");
        doubleTapButton.setText("双击开关：" + (overlayPrefs.getBoolean("overlay_double_tap", true) ? "开" : "关"));
        stickButton.setText("贴边常驻：" + (overlayPrefs.getBoolean("overlay_stick_side", false) ? "开" : "关")
                + " · 竖" + (overlayPrefs.getBoolean("overlay_stick_left_portrait",
                        overlayPrefs.getBoolean("overlay_stick_left", false)) ? "左" : "右")
                + " 横" + (overlayPrefs.getBoolean("overlay_stick_left_landscape",
                        overlayPrefs.getBoolean("overlay_stick_left", false)) ? "左" : "右"));
        splitPositionButton.setText("横竖位置分开：" + (overlayPrefs.getBoolean("overlay_split_position", true) ? "开" : "关"));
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
            Toast.makeText(this, "找到「通知栏播放键特别版」，把开关打开", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "打不开这个设置页", Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, "包名格式不对，应该是 com.xxx.xxx 这种", Toast.LENGTH_SHORT).show();
            return;
        }
        if (ListenService.FANQIE_PACKAGE.equals(value)
                || ListenService.HONGGUO_PACKAGE.equals(value)) {
            Toast.makeText(this, "这个已经内置了，不用加", Toast.LENGTH_SHORT).show();
            return;
        }
        java.util.List<String> list = customPackages();
        if (list.contains(value)) {
            Toast.makeText(this, "已经加过了", Toast.LENGTH_SHORT).show();
            return;
        }
        list.add(value);
        saveCustomPackages(list);
        packageInput.setText("");
        refreshUi();
        Toast.makeText(this, "已添加，去那个软件听书试试", Toast.LENGTH_SHORT).show();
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

    private void showFadeAlphaDialog() {
        final SharedPreferences prefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        final TextView value = new TextView(this);
        value.setTextColor(Color.WHITE);
        value.setTextSize(16);
        value.setGravity(Gravity.CENTER);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(100);
        seek.setProgress(prefs.getInt("overlay_fade_alpha", 35));
        value.setText(seek.getProgress() + "%");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                value.setText("透明度 " + progress + "%");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        final TextView secondsValue = new TextView(this);
        secondsValue.setTextColor(Color.WHITE);
        secondsValue.setTextSize(16);
        secondsValue.setGravity(Gravity.CENTER);
        final SeekBar secondsSeek = new SeekBar(this);
        secondsSeek.setMax(29);
        secondsSeek.setProgress(Math.max(0, prefs.getInt("overlay_fade_seconds", 4) - 1));
        secondsValue.setText("淡化时间 " + (secondsSeek.getProgress() + 1) + "秒");
        secondsSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                secondsValue.setText("淡化时间 " + (progress + 1) + "秒");
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        value.setText("透明度 " + seek.getProgress() + "%");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(16), dp(24), dp(8));
        box.addView(secondsValue);
        box.addView(secondsSeek);
        box.addView(value);
        box.addView(seek);
        new AlertDialog.Builder(this)
                .setTitle("自动变淡")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putInt("overlay_fade_alpha", seek.getProgress())
                                .putInt("overlay_fade_seconds", secondsSeek.getProgress() + 1).apply();
                        refreshUi();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private SeekBar addSlider(LinearLayout box, final String label,
                              final int min, int max, int value) {
        final TextView text = new TextView(this);
        text.setTextColor(Color.WHITE);
        text.setTextSize(16);
        text.setGravity(Gravity.CENTER);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(Math.max(0, Math.min(max - min, value - min)));
        text.setText(label + " " + (seek.getProgress() + min));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                text.setText(label + " " + (progress + min));
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        box.addView(text);
        box.addView(seek);
        seek.setTag(text);
        return seek;
    }

    private void showStickSideDialog() {
        final SharedPreferences prefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        final boolean[] portraitLeft = {prefs.getBoolean("overlay_stick_left_portrait",
                prefs.getBoolean("overlay_stick_left", false))};
        final boolean[] landscapeLeft = {prefs.getBoolean("overlay_stick_left_landscape",
                prefs.getBoolean("overlay_stick_left", false))};
        final Button portraitButton = button("", "#1F2937");
        final Button landscapeButton = button("", "#1F2937");
        Runnable updateText = new Runnable() {
            @Override
            public void run() {
                portraitButton.setText("竖屏：" + (portraitLeft[0] ? "左边" : "右边"));
                landscapeButton.setText("横屏：" + (landscapeLeft[0] ? "左边" : "右边"));
            }
        };
        portraitButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                portraitLeft[0] = !portraitLeft[0];
                updateText.run();
            }
        });
        landscapeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                landscapeLeft[0] = !landscapeLeft[0];
                updateText.run();
            }
        });
        updateText.run();
        box.addView(portraitButton, buttonParams());
        box.addView(landscapeButton, buttonParams());
        new AlertDialog.Builder(this)
                .setTitle("贴边位置")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.edit()
                                .putBoolean("overlay_stick_left_portrait", portraitLeft[0])
                                .putBoolean("overlay_stick_left_landscape", landscapeLeft[0])
                                .apply();
                        refreshUi();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void showSizeDialog() {
        final SharedPreferences prefs = getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
        final int oldWidth = prefs.getInt("overlay_full_width", 76);
        final int oldHeight = prefs.getInt("overlay_full_height", 40);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        final TextView value = new TextView(this);
        value.setTextColor(Color.WHITE);
        value.setTextSize(16);
        value.setGravity(Gravity.CENTER);
        value.setText("左右 " + oldWidth + " · 上下 " + oldHeight);
        final ResizeFrameView frame = new ResizeFrameView(oldWidth, oldHeight,
                new OnSizeChanged() {
                    @Override
                    public void onSizeChanged(int width, int height) {
                        value.setText("左右 " + width + " · 上下 " + height);
                        prefs.edit().putInt("overlay_full_width", width)
                                .putInt("overlay_full_height", height).apply();
                    }
                });
        box.addView(value);
        box.addView(frame, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(230)));
        new AlertDialog.Builder(this)
                .setTitle("拖动边框调大小")
                .setView(box)
                .setPositiveButton("确定", null)
                .setNegativeButton("取消", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.edit().putInt("overlay_full_width", oldWidth)
                                .putInt("overlay_full_height", oldHeight).apply();
                    }
                })
                .show();
    }

    private interface OnSizeChanged {
        void onSizeChanged(int width, int height);
    }

    private class ResizeFrameView extends View {

        private final OnSizeChanged listener;
        private final RectF rect = new RectF();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int sizeWidth;
        private int sizeHeight;
        private int activeHandle = -1;
        private boolean laidOut;

        ResizeFrameView(int width, int height, OnSizeChanged listener) {
            super(MainActivity.this);
            this.sizeWidth = width;
            this.sizeHeight = height;
            this.listener = listener;
            fill.setColor(Color.parseColor("#2F3B4C"));
            border.setColor(Color.parseColor("#F97316"));
            border.setStyle(Paint.Style.STROKE);
            border.setStrokeWidth(dp(2));
            handle.setColor(Color.WHITE);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (!laidOut) {
                laidOut = true;
                float cx = w / 2f;
                float cy = h / 2f;
                rect.set(cx - dp(sizeWidth) / 2f, cy - dp(sizeHeight) / 2f,
                        cx + dp(sizeWidth) / 2f, cy + dp(sizeHeight) / 2f);
            }
        }

        private float[][] handlePoints() {
            float cx = (rect.left + rect.right) / 2f;
            float cy = (rect.top + rect.bottom) / 2f;
            return new float[][]{
                    {rect.left, rect.top}, {cx, rect.top}, {rect.right, rect.top},
                    {rect.left, cy}, {rect.right, cy},
                    {rect.left, rect.bottom}, {cx, rect.bottom}, {rect.right, rect.bottom}};
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float radius = Math.min(dp(18), rect.height() / 2f);
            canvas.drawRoundRect(rect, radius, radius, fill);
            canvas.drawRoundRect(rect, radius, radius, border);
            Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.WHITE);
            text.setTextSize(dp(14));
            text.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("播放", rect.centerX(),
                    rect.centerY() - (text.descent() + text.ascent()) / 2f, text);
            for (float[] point : handlePoints()) {
                canvas.drawCircle(point[0], point[1], dp(9), handle);
                canvas.drawCircle(point[0], point[1], dp(9), border);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float x = event.getX();
            float y = event.getY();
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    activeHandle = -1;
                    float best = dp(34);
                    float[][] points = handlePoints();
                    for (int i = 0; i < points.length; i++) {
                        float distance = (float) Math.hypot(x - points[i][0], y - points[i][1]);
                        if (distance < best) {
                            best = distance;
                            activeHandle = i;
                        }
                    }
                    return activeHandle >= 0;
                case MotionEvent.ACTION_MOVE:
                    if (activeHandle < 0) return false;
                    boolean left = activeHandle == 0 || activeHandle == 3 || activeHandle == 5;
                    boolean right = activeHandle == 2 || activeHandle == 4 || activeHandle == 7;
                    boolean top = activeHandle <= 2;
                    boolean bottom = activeHandle >= 5;
                    if (left) rect.left = Math.min(x, rect.right - dp(40));
                    if (right) rect.right = Math.max(x, rect.left + dp(40));
                    if (top) rect.top = Math.min(y, rect.bottom - dp(20));
                    if (bottom) rect.bottom = Math.max(y, rect.top + dp(20));
                    rect.left = Math.max(dp(10), Math.min(rect.left, getWidth() - dp(10)));
                    rect.right = Math.max(dp(10), Math.min(rect.right, getWidth() - dp(10)));
                    rect.top = Math.max(dp(10), Math.min(rect.top, getHeight() - dp(10)));
                    rect.bottom = Math.max(dp(10), Math.min(rect.bottom, getHeight() - dp(10)));
                    sizeWidth = Math.round((rect.right - rect.left) / getResources()
                            .getDisplayMetrics().density);
                    sizeHeight = Math.round((rect.bottom - rect.top) / getResources()
                            .getDisplayMetrics().density);
                    sizeWidth = Math.max(40, Math.min(260, sizeWidth));
                    sizeHeight = Math.max(20, Math.min(160, sizeHeight));
                    listener.onSizeChanged(sizeWidth, sizeHeight);
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    activeHandle = -1;
                    return true;
                default:
                    return false;
            }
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
            Toast.makeText(this, "通知已允许", Toast.LENGTH_SHORT).show();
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
