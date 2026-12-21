package com.muse996.listenbar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RemoteViews;
import android.widget.TextView;

import java.util.List;

public class Engine {
    private static Engine instance;
    private final Context context;
    private boolean started;
    public Runnable onNoSession;

    public static synchronized Engine get(Context context) {
        if (instance == null) {
            instance = new Engine(context.getApplicationContext());
        }
        return instance;
    }

    private Engine(Context context) {
        this.context = context;
    }

    public static final String FANQIE_PACKAGE = "com.dragon.read.oversea.gp";
    public static final String HONGGUO_PACKAGE = "com.kylin.read";

    public boolean isTarget(String pkg) {
        if (pkg == null) return false;
        if (FANQIE_PACKAGE.equals(pkg) || HONGGUO_PACKAGE.equals(pkg)) return true;
        String custom = prefs().getString("custom_packages", "");
        if (custom == null || custom.isEmpty()) return false;
        for (String item : custom.split("\n")) {
            if (pkg.equals(item.trim())) return true;
        }
        return false;
    }

    private String sourceLabel(String pkg) {
        if (HONGGUO_PACKAGE.equals(pkg)) return "红果听书";
        if (FANQIE_PACKAGE.equals(pkg)) return "番茄听书";
        try {
            CharSequence label = context.getPackageManager()
                    .getApplicationLabel(context.getPackageManager().getApplicationInfo(pkg, 0));
            if (label != null && label.length() > 0) return label.toString();
        } catch (Exception ignored) {
        }
        return "听书";
    }
    public static final String ACTION_PREV = "com.muse996.listenbar.PREV";
    public static final String ACTION_TOGGLE = "com.muse996.listenbar.TOGGLE";
    public static final String ACTION_NEXT = "com.muse996.listenbar.NEXT";
    private static final String CHANNEL_ID = "listen_bar_v2";
    private static final int NOTIFICATION_ID = 9961;

    private static MediaController currentController;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable periodicRefresh = new Runnable() {
        @Override
        public void run() {
            refresh(null);
            handler.postDelayed(this, 2000);
        }
    };

    private WindowManager windowManager;
    private LinearLayout overlayView;
    private WindowManager.LayoutParams overlayParams;
    private Button overlayToggle;
    private boolean overlayPlaying;
    private Boolean lastLandscape;
    private String lastNotificationKey;
    private int edgeHidden; // 0 完整键，-1 左边横条，1 右边横条
    private final Runnable fadeRunnable = new Runnable() {
        @Override
        public void run() {
            if (overlayView != null && prefs().getBoolean("overlay_fade", true)) {
                overlayView.animate().alpha(prefs().getInt("overlay_fade_alpha", 35) / 100f).setDuration(400).start();
            }
        }
    };

    private final Runnable autoEdgeRunnable = new Runnable() {
        @Override
        public void run() {
            if (overlayView == null || overlayParams == null || edgeHidden != 0) return;
            if (!prefs().getBoolean("overlay_sidebar", true)) return;
            int width = overlayView.getWidth() > 0 ? overlayView.getWidth() : dp(prefs().getInt("overlay_full_width", 76) + 4);
            int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
            edgeHidden = overlayParams.x + width / 2 < screenWidth / 2 ? -1 : 1;
            applyEdgeStrip();
            scheduleFade();
        }
    };

    private void scheduleAutoEdge() {
        handler.removeCallbacks(autoEdgeRunnable);
    }

    private void scheduleFade() {
        handler.removeCallbacks(fadeRunnable);
        if (prefs().getBoolean("overlay_fade", true)) {
            handler.postDelayed(fadeRunnable, prefs().getInt("overlay_fade_seconds", 4) * 1000L);
        } else if (overlayView != null) {
            overlayView.animate().cancel();
            overlayView.setAlpha(1f);
        }
    }

    private void wakeOverlay() {
        handler.removeCallbacks(fadeRunnable);
        if (overlayView != null) {
            overlayView.animate().cancel();
            overlayView.setAlpha(1f);
        }
    }

    private MediaSessionManager sessionManager;
    private ComponentName componentName;
    private MediaController registeredController;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            new MediaSessionManager.OnActiveSessionsChangedListener() {
                @Override
                public void onActiveSessionsChanged(List<MediaController> controllers) {
                    refresh(controllers);
                }
            };

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            refresh(null);
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            refresh(null);
        }

        @Override
        public void onSessionDestroyed() {
            refresh(null);
        }
    };

    public static void handleAction(String action) {
        MediaController controller = currentController;
        if (controller == null) return;
        try {
            MediaController.TransportControls controls = controller.getTransportControls();
            if (ACTION_PREV.equals(action)) {
                controls.skipToPrevious();
            } else if (ACTION_NEXT.equals(action)) {
                controls.skipToNext();
            } else if (ACTION_TOGGLE.equals(action)) {
                if (isPlaying(controller.getPlaybackState())) {
                    controls.pause();
                } else {
                    controls.play();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isPlaying(PlaybackState state) {
        if (state == null) return false;
        int value = state.getState();
        return value == PlaybackState.STATE_PLAYING
                || value == PlaybackState.STATE_BUFFERING
                || value == PlaybackState.STATE_FAST_FORWARDING
                || value == PlaybackState.STATE_REWINDING;
    }

    public synchronized void start() {
        if (started) {
            refresh(null);
            return;
        }
        started = true;
        componentName = new ComponentName(context, ListenService.class);
        sessionManager = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        createChannel();
        try {
            sessionManager.addOnActiveSessionsChangedListener(
                    sessionsListener, componentName, new Handler(Looper.getMainLooper()));
        } catch (Exception ignored) {
        }
        refresh(null);
        handler.removeCallbacks(periodicRefresh);
        handler.postDelayed(periodicRefresh, 2000);
    }

    public synchronized void stop() {
        started = false;
        handler.removeCallbacks(periodicRefresh);
        try {
            if (sessionManager != null) {
                sessionManager.removeOnActiveSessionsChangedListener(sessionsListener);
            }
        } catch (Exception ignored) {
        }
        unregisterCallback();
        currentController = null;
        cancelNotification();
        hideOverlay();
    }

    private void refresh(List<MediaController> supplied) {
        List<MediaController> controllers = supplied;
        if (controllers == null) {
            try {
                if (sessionManager == null) {
                    sessionManager = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
                }
                if (componentName == null) {
                    componentName = new ComponentName(context, ListenService.class);
                }
                controllers = sessionManager.getActiveSessions(componentName);
            } catch (Exception e) {
                controllers = null;
            }
        }

        saveSeenPackages(controllers);

        MediaController chosen = null;
        if (controllers != null) {
            for (MediaController controller : controllers) {
                if (!isTarget(controller.getPackageName())) continue;
                if (chosen == null || isPlaying(controller.getPlaybackState())) {
                    chosen = controller;
                }
                if (isPlaying(controller.getPlaybackState())) break;
            }
        }

        if (chosen == null) {
            unregisterCallback();
            currentController = null;
            cancelNotification();
            hideOverlay();
            saveStatus("还没检测到番茄或红果听书");
            if (onNoSession != null) onNoSession.run();
            return;
        }

        if (registeredController != chosen) {
            unregisterCallback();
            registeredController = chosen;
            try {
                chosen.registerCallback(controllerCallback, new Handler(Looper.getMainLooper()));
            } catch (Exception ignored) {
            }
        }
        currentController = chosen;
        showNotification(chosen);
        updateOverlay(isPlaying(chosen.getPlaybackState()));
    }

    private void updateOverlay(boolean playing) {
        overlayPlaying = playing;
        boolean enabled = prefs().getBoolean("overlay_enabled", false);
        if (!enabled || !Settings.canDrawOverlays(context)) {
            hideOverlay();
            return;
        }
        if (overlayView == null) {
            showOverlay();
        }
        if (!prefs().getBoolean("overlay_fade", true) && overlayView != null
                && overlayView.getAlpha() < 1f) {
            wakeOverlay();
        }
        if (!prefs().getBoolean("overlay_sidebar", true) && edgeHidden != 0
                && overlayParams != null && overlayView != null) {
            popOutFromEdge();
        }
        {
            int sw = context.getResources().getDisplayMetrics().widthPixels;
            int sh = context.getResources().getDisplayMetrics().heightPixels;
            boolean landscape = sw > sh;
            if (lastLandscape == null) {
                lastLandscape = landscape;
            } else if (lastLandscape != landscape) {
                if (prefs().getBoolean("overlay_split_position", true)
                        && overlayParams != null && overlayView != null) {
                    String oldSuffix = lastLandscape ? "_landscape" : "_portrait";
                    String newSuffix = landscape ? "_landscape" : "_portrait";
                    prefs().edit()
                            .putInt("overlay_x" + oldSuffix, overlayParams.x)
                            .putInt("overlay_y" + oldSuffix, overlayParams.y)
                            .apply();
                    overlayParams.x = prefs().getInt("overlay_x" + newSuffix, overlayParams.x);
                    overlayParams.y = prefs().getInt("overlay_y" + newSuffix, overlayParams.y);
                    try {
                        windowManager.updateViewLayout(overlayView, overlayParams);
                    } catch (Exception ignored) {
                    }
                }
                lastLandscape = landscape;
            }
        }
        if (prefs().getBoolean("overlay_stick_side", false)
                && overlayParams != null && overlayView != null) {
            int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
            int width = overlayView.getWidth() > 0 ? overlayView.getWidth()
                    : dp(prefs().getInt("overlay_full_width", 76) + 4);
            int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
            boolean stickLeft = screenWidth > screenHeight
                    ? prefs().getBoolean("overlay_stick_left_landscape",
                            prefs().getBoolean("overlay_stick_left", false))
                    : prefs().getBoolean("overlay_stick_left_portrait",
                            prefs().getBoolean("overlay_stick_left", false));
            int targetX = stickLeft ? 0 : screenWidth - width;
            int height = overlayView.getHeight() > 0 ? overlayView.getHeight()
                    : dp(prefs().getInt("overlay_full_height", 40) + 4);
            int targetY = Math.max(0, Math.min(screenHeight - height, overlayParams.y));
            if (overlayParams.x != targetX || overlayParams.y != targetY) {
                overlayParams.x = targetX;
                overlayParams.y = targetY;
                try {
                    windowManager.updateViewLayout(overlayView, overlayParams);
                } catch (Exception ignored) {
                }
            }
        }
        if (overlayParams != null && overlayView != null) {
            int screenHeight2 = context.getResources().getDisplayMetrics().heightPixels;
            int screenWidth2 = context.getResources().getDisplayMetrics().widthPixels;
            int height2 = overlayView.getHeight() > 0 ? overlayView.getHeight()
                    : dp(prefs().getInt("overlay_full_height", 40) + 4);
            int width2 = overlayView.getWidth() > 0 ? overlayView.getWidth()
                    : dp(prefs().getInt("overlay_full_width", 76) + 4);
            int clampedX = Math.max(0, Math.min(screenWidth2 - width2, overlayParams.x));
            int clampedY = Math.max(0, Math.min(screenHeight2 - height2, overlayParams.y));
            if (clampedX != overlayParams.x || clampedY != overlayParams.y) {
                overlayParams.x = clampedX;
                overlayParams.y = clampedY;
                try {
                    windowManager.updateViewLayout(overlayView, overlayParams);
                } catch (Exception ignored) {
                }
            }
        }
        applyOverlaySize();
        refreshOverlayLabel();
    }

    private void applyOverlaySize() {
        if (overlayToggle == null || overlayView == null || overlayParams == null) return;
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams)
                overlayToggle.getLayoutParams();
        if (edgeHidden != 0) {
            params.width = dp(prefs().getInt("overlay_strip_width", 52));
            params.height = dp(prefs().getInt("overlay_strip_height", 24));
            params.leftMargin = 0;
            params.rightMargin = 0;
        } else {
            params.width = dp(prefs().getInt("overlay_full_width", 76));
            params.height = dp(prefs().getInt("overlay_full_height", 40));
            params.leftMargin = dp(2);
            params.rightMargin = dp(2);
        }
        overlayToggle.setLayoutParams(params);
        try {
            windowManager.updateViewLayout(overlayView, overlayParams);
        } catch (Exception ignored) {
        }
    }

    private void refreshOverlayLabel() {
        if (overlayToggle == null) return;
        // 横条状态下不许写字，免得横条上冒出「播放」两个字
        overlayToggle.setText(overlayPlaying ? "暂停" : "播放");
    }

    private void applyEdgeStrip() {
        if (overlayToggle == null || overlayParams == null || overlayView == null) return;
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams)
                overlayToggle.getLayoutParams();
        params.width = dp(prefs().getInt("overlay_strip_width", 52));
        params.height = dp(prefs().getInt("overlay_strip_height", 24));
        params.leftMargin = 0;
        params.rightMargin = 0;
        overlayToggle.setLayoutParams(params);
        overlayToggle.setText("");
        overlayParams.x = edgeHidden < 0 ? 0 : screenWidth - dp(prefs().getInt("overlay_strip_width", 52));
        try {
            windowManager.updateViewLayout(overlayView, overlayParams);
        } catch (Exception ignored) {
        }
        prefs().edit().putInt("overlay_x", overlayParams.x)
                .putInt("overlay_edge_side", edgeHidden).apply();
    }

    private void popOutFromEdge() {
        if (overlayParams == null || overlayView == null) return;
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        if (overlayToggle != null) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams)
                    overlayToggle.getLayoutParams();
            params.width = dp(prefs().getInt("overlay_full_width", 76));
            params.height = dp(prefs().getInt("overlay_full_height", 40));
            params.leftMargin = dp(2);
            params.rightMargin = dp(2);
            overlayToggle.setLayoutParams(params);
        }
        if (overlayParams.x < dp(prefs().getInt("overlay_edge_distance", 56))) {
            overlayParams.x = 0;
        } else if (overlayParams.x > screenWidth - dp(prefs().getInt("overlay_strip_width", 52)) - dp(prefs().getInt("overlay_edge_distance", 56))) {
            overlayParams.x = screenWidth - dp(prefs().getInt("overlay_full_width", 76) + 4);
        } else {
            overlayParams.x = Math.max(0, Math.min(screenWidth - dp(prefs().getInt("overlay_full_width", 76) + 4), overlayParams.x));
        }
        edgeHidden = 0;
        refreshOverlayLabel();
        prefs().edit().putInt("overlay_edge_side", 0).apply();
        scheduleAutoEdge();
        try {
            windowManager.updateViewLayout(overlayView, overlayParams);
        } catch (Exception ignored) {
        }
        prefs().edit().putInt("overlay_x", overlayParams.x).apply();
    }

    private View.OnTouchListener overlayDragListener() {
        return new View.OnTouchListener() {
            private int startX;
            private int startY;
            private float downX;
            private float downY;
            private boolean moved;
            private long lastTap;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                if (overlayParams == null || overlayView == null) return false;
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        view.setPressed(true);
                        wakeOverlay();
                        handler.removeCallbacks(autoEdgeRunnable);
                        startX = overlayParams.x;
                        startY = overlayParams.y;
                        downX = event.getRawX();
                        downY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(event.getRawX() - downX);
                        int dy = Math.round(event.getRawY() - downY);
                        if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) moved = true;
                        if (moved && edgeHidden != 0) {
                            // 横条状态下可自由拖到任何位置，拖动中保持横条不唤醒
                            int screenWidth = context.getResources()
                                    .getDisplayMetrics().widthPixels;
                            int screenHeight = context.getResources()
                                    .getDisplayMetrics().heightPixels;
                            overlayParams.x = Math.max(0, Math.min(
                                    screenWidth - dp(prefs().getInt("overlay_strip_width", 52)), startX + dx));
                            overlayParams.y = Math.max(0, Math.min(
                                    screenHeight - dp(48), startY + dy));
                            try {
                                windowManager.updateViewLayout(overlayView, overlayParams);
                            } catch (Exception ignored) {
                            }
                        } else if (moved) {
                            int width = overlayView.getWidth() > 0
                                    ? overlayView.getWidth() : dp(prefs().getInt("overlay_full_width", 76) + 4);
                            int screenWidth = context.getResources()
                                    .getDisplayMetrics().widthPixels;
                            int minX = 0;
                            int maxX = screenWidth - width;
                            overlayParams.x = prefs().getBoolean("overlay_stick_side", false)
                                    ? startX
                                    : Math.max(minX, Math.min(maxX, startX + dx));
                            int screenHeight = context.getResources()
                                    .getDisplayMetrics().heightPixels;
                            overlayParams.y = Math.max(0, Math.min(
                                    screenHeight - dp(48), startY + dy));
                            try {
                                windowManager.updateViewLayout(overlayView, overlayParams);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        view.setPressed(false);
                        if (!moved && edgeHidden != 0) {
                            popOutFromEdge();
                            lastTap = 0;
                        } else if (!moved) {
                            if (!prefs().getBoolean("overlay_double_tap", true)) {
                                handleAction(ACTION_TOGGLE);
                            } else {
                                long now = System.currentTimeMillis();
                                if (now - lastTap < 400) {
                                    lastTap = 0;
                                    handleAction(ACTION_TOGGLE);
                                } else {
                                    lastTap = now;
                                }
                            }
                        } else if (moved && edgeHidden != 0) {
                            int screenWidth = context.getResources()
                                    .getDisplayMetrics().widthPixels;
                            if (overlayParams.x < dp(prefs().getInt("overlay_edge_distance", 56))) {
                                edgeHidden = -1;
                                applyEdgeStrip();
                            } else if (overlayParams.x > screenWidth - dp(prefs().getInt("overlay_strip_width", 52)) - dp(prefs().getInt("overlay_edge_distance", 56))) {
                                edgeHidden = 1;
                                applyEdgeStrip();
                            }
                            // 拖到中间松手仍是横条，点一下才变播放键
                        } else if (moved && edgeHidden == 0
                                && prefs().getBoolean("overlay_sidebar", true)) {
                            int width = overlayView.getWidth() > 0
                                    ? overlayView.getWidth() : dp(prefs().getInt("overlay_full_width", 76) + 4);
                            int screenWidth = context.getResources()
                                    .getDisplayMetrics().widthPixels;
                            if (overlayParams.x < dp(prefs().getInt("overlay_edge_distance", 56))) {
                                edgeHidden = -1;
                                applyEdgeStrip();
                            } else if (overlayParams.x > screenWidth - width - dp(prefs().getInt("overlay_edge_distance", 56))) {
                                edgeHidden = 1;
                                applyEdgeStrip();
                            }
                        }
                        scheduleFade();
                        scheduleAutoEdge();
                        boolean landscapeNow = context.getResources().getDisplayMetrics().widthPixels
                                > context.getResources().getDisplayMetrics().heightPixels;
                        String suffix = landscapeNow ? "_landscape" : "_portrait";
                        prefs().edit()
                                .putInt("overlay_x", overlayParams.x)
                                .putInt("overlay_y", overlayParams.y)
                                .putInt("overlay_x" + suffix, overlayParams.x)
                                .putInt("overlay_y" + suffix, overlayParams.y)
                                .apply();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        view.setPressed(false);
                        return true;
                    default:
                        return false;
                }
            }
        };
    }

    private void showOverlay() {
        try {
            windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER_VERTICAL);

                overlayToggle = overlayButton("暂停", true, ACTION_TOGGLE);
                root.addView(overlayToggle);

            overlayParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            overlayParams.gravity = Gravity.TOP | Gravity.START;
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                overlayParams.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
            int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
            int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
            String suffix = screenWidth > screenHeight ? "_landscape" : "_portrait";
            lastLandscape = screenWidth > screenHeight;
            overlayParams.x = prefs().getInt("overlay_x" + suffix,
                    prefs().getInt("overlay_x", Math.max(0, screenWidth - dp(210))));
            overlayParams.y = prefs().getInt("overlay_y" + suffix,
                    prefs().getInt("overlay_y", screenHeight / 3));

            overlayView = root;
            windowManager.addView(root, overlayParams);
            if (!prefs().getBoolean("overlay_sidebar", true)) {
                overlayParams.x = Math.max(0, Math.min(screenWidth - dp(prefs().getInt("overlay_full_width", 76) + 4), overlayParams.x));
                edgeHidden = 0;
                try {
                    windowManager.updateViewLayout(overlayView, overlayParams);
                } catch (Exception ignored) {
                }
            } else {
                edgeHidden = 0;
                if (edgeHidden != 0) {
                    int savedX = overlayParams.x;
                    applyEdgeStrip();
                    if (savedX > dp(prefs().getInt("overlay_edge_distance", 56)) && savedX < screenWidth - dp(prefs().getInt("overlay_strip_width", 52)) - dp(prefs().getInt("overlay_edge_distance", 56))) {
                        overlayParams.x = savedX;
                        try {
                            windowManager.updateViewLayout(overlayView, overlayParams);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            refreshOverlayLabel();
            scheduleFade();
            scheduleAutoEdge();
        } catch (Exception e) {
            overlayView = null;
            overlayToggle = null;
        }
    }

    private Button overlayButton(String label, boolean accent, final String action) {
        Button button = new Button(context);
        button.setText(label);
        button.setTextSize(14);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setPadding(0, 0, 0, 0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setBackgroundResource(R.drawable.button_bg_dark);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                dp(accent ? prefs().getInt("overlay_full_width", 76) : 54), dp(prefs().getInt("overlay_full_height", 40)));
        params.leftMargin = dp(2);
        params.rightMargin = dp(2);
        button.setLayoutParams(params);
        button.setOnTouchListener(overlayDragListener());
        return button;
    }

    private void hideOverlay() {
        handler.removeCallbacks(fadeRunnable);
        handler.removeCallbacks(autoEdgeRunnable);
        if (overlayView != null && windowManager != null) {
            try {
                windowManager.removeView(overlayView);
            } catch (Exception ignored) {
            }
        }
        overlayView = null;
        overlayToggle = null;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void unregisterCallback() {
        if (registeredController != null) {
            try {
                registeredController.unregisterCallback(controllerCallback);
            } catch (Exception ignored) {
            }
            registeredController = null;
        }
    }

    public Notification foregroundNotification() {
        createChannel();
        return new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("通知栏播放键")
                .setContentText("正在检测听书")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .build();
    }

    public static final int FOREGROUND_ID = NOTIFICATION_ID;

    private void showNotification(MediaController controller) {
        createChannel();
        MediaMetadata metadata = null;
        try {
            metadata = controller.getMetadata();
        } catch (Exception ignored) {
        }

        String title = text(metadata, MediaMetadata.METADATA_KEY_TITLE);
        if (title == null) title = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        String source = sourceLabel(controller.getPackageName());
        if (title == null || title.trim().isEmpty()) title = source;

        String artist = text(metadata, MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null) artist = text(metadata, MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        if (artist == null) artist = text(metadata, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);

        boolean playing = isPlaying(controller.getPlaybackState());
        String notificationKey = controller.getPackageName() + "|" + playing + "|" + title;
        if (notificationKey.equals(lastNotificationKey)) {
            return;
        }
        lastNotificationKey = notificationKey;
        String body = artist != null && !artist.trim().isEmpty()
                ? artist
                : (playing ? "正在播放" : "已暂停");

        Bitmap art = null;
        if (metadata != null) {
            try {
                art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (art == null) art = metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
            } catch (Exception ignored) {
            }
        }

        RemoteViews contentView = remoteViews(title, body, playing);
        RemoteViews bigContentView = remoteViews(title, body, playing);

        Notification.Builder builder = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(body)
                .setSubText(source)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setPriority(Notification.PRIORITY_HIGH)
                .setStyle(new Notification.DecoratedCustomViewStyle())
                .setCustomContentView(contentView)
                .setCustomBigContentView(bigContentView);


        Intent launch = context.getPackageManager().getLaunchIntentForPackage(controller.getPackageName());
        if (launch != null) {
            PendingIntent contentIntent = PendingIntent.getActivity(
                    context, 10, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.setContentIntent(contentIntent);
        }

        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, builder.build());
        }
        saveStatus(source + (playing ? "正在播放：" : "已暂停：") + title);
    }

    private RemoteViews remoteViews(String title, String body, boolean playing) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.notification_listen);
        views.setTextViewText(R.id.btn_toggle, playing ? "暂停" : "播放");
        views.setOnClickPendingIntent(R.id.btn_toggle, pendingIntent(ACTION_TOGGLE, 2));
        return views;
    }

    private PendingIntent pendingIntent(String action, int requestCode) {
        Intent intent = new Intent(context, ControlReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private String text(MediaMetadata metadata, String key) {
        if (metadata == null) return null;
        try {
            CharSequence value = metadata.getText(key);
            return value == null ? null : value.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private void createChannel() {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "听书控件", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("番茄、红果听书的播放暂停");
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    private void cancelNotification() {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        lastNotificationKey = null;
        if (manager != null) manager.cancel(NOTIFICATION_ID);
    }

    private void saveSeenPackages(List<MediaController> controllers) {
        StringBuilder builder = new StringBuilder();
        if (controllers != null) {
            for (MediaController controller : controllers) {
                String pkg = controller.getPackageName();
                if (pkg == null) continue;
                if (builder.indexOf(pkg) >= 0) continue;
                if (builder.length() > 0) builder.append('\n');
                builder.append(pkg);
            }
        }
        prefs().edit().putString("seen_packages", builder.toString()).apply();
    }

    private void saveStatus(String status) {
        prefs().edit().putString("status", status).apply();
    }

    private SharedPreferences prefs() {
        return context.getSharedPreferences("listen_bar", Context.MODE_PRIVATE);
    }
}
