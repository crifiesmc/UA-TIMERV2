package com.uatimer.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Surface;
import android.view.TextureView;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public class MainActivity extends Activity {
    private static final String PREFS = "ua_timer_preferences";
    private static final int INSPECTING = 0, READY = 1, RUNNING = 2, STOPPED = 3, WAITING = 4;
    private static final int C_BG = Color.rgb(8, 13, 22);
    private static final int C_PANEL = Color.rgb(17, 25, 38);
    private static final int C_PANEL_2 = Color.rgb(23, 34, 50);
    private static final int C_TEXT = Color.rgb(239, 245, 250);
    private static final int C_MUTED = Color.rgb(151, 166, 184);
    private static final int C_ACCENT = Color.rgb(75, 224, 193);
    private static final int C_RED = Color.rgb(255, 75, 87);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private FrameLayout root;
    private ImageView wallpaper;
    private TextureView videoWallpaper;
    private Surface videoSurface;
    private boolean videoPrepared = false;
    private View wallpaperDimmer;
    private int wallpaperDim = 42;
    private int wallpaperBlurPercent = 0;
    private FrameLayout customizationOverlay;
    private String selectedCustomizationId = "";
    private boolean notationVisible = false;
    private MediaPlayer activeVideoPlayer;
    private ToneGenerator toneGenerator;
    private float timerSoundVolume = 0.65f;
    private float videoVolume = 0.0f;
    private boolean soundEnabled = true;
    private LinearLayout base;
    private TextView timerText, stateText, inspectionText;
    private TriggerPadView triggerPad;
    private CubeView cubeView;
    private ArrayList<Solve> solves = new ArrayList<>();
    private ArrayList<Algorithm> algorithms = new ArrayList<>();
    private Set<String> favorites = new HashSet<>();
    private String scramble = "";
    private String currentSession = "Session 1";
    private String selectedPuzzle = "3x3x3 Cube";
    private String selectedCube = "Unbranded";
    private int timerState = WAITING;
    private int inspectionSeconds = 15;
    private long inspectionStart, solveStart;
    private String pendingPenalty = "NONE";
    private boolean flashOn = true;
    private int accent = C_ACCENT;
    private int selectedBackground = 0;
    private int algorithmTab = 0;
    private String expandedAlgorithmKey = "";
    private String searchQuery = "";
    private int lastScreen = 0;
    private boolean replaying = false;
    private final Random random = new Random();
    private final HashMap<String, View> customizableViews = new HashMap<>();
    private final HashMap<String, String> customizableTitles = new HashMap<>();
    private boolean uiMoveMode = false;
    private JSONObject uiLayout = new JSONObject();

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshClock();
            handler.postDelayed(this, 24);
        }
    };

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        inspectionSeconds = prefs.getInt("inspection", 15);
        selectedPuzzle = prefs.getString("selected_puzzle", "3x3x3 Cube");
        selectedCube = prefs.getString("selected_cube", "Unbranded");
        if ("Unbranded / Other".equals(selectedCube)) selectedCube = "Unbranded";
        currentSession = prefs.getString("session", "Session 1");
        selectedBackground = prefs.getInt("background", 0);
        loadSolves();
        loadFavorites();
        loadAlgorithms();
        root = new FrameLayout(this);
        videoWallpaper = new TextureView(this);
        videoWallpaper.setOpaque(false);
        videoWallpaper.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) { startVideoWallpaper(surface); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) { if (activeVideoPlayer != null) applyVideoTransform(activeVideoPlayer.getVideoWidth(), activeVideoPlayer.getVideoHeight()); }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { releaseVideoPlayer(); return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {}
        });
        root.addView(videoWallpaper, new FrameLayout.LayoutParams(-1, -1));
        wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));
        wallpaperDim = prefs.getInt("wallpaper_dim", 42);
        wallpaperDimmer = new View(this);
        wallpaperDimmer.setBackgroundColor(Color.argb(wallpaperDim, 0, 0, 0));
        root.addView(wallpaperDimmer, new FrameLayout.LayoutParams(-1, -1));
        timerSoundVolume = prefs.getFloat("timer_sound_volume", 0.65f);
        videoVolume = prefs.getFloat("video_volume", 0f);
        wallpaperBlurPercent = prefs.getInt("video_blur_percent", 0);
        soundEnabled = prefs.getBoolean("sound_enabled", true);
        try { toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, (int)(timerSoundVolume * 100)); } catch (Exception ignored) {}
        base = new LinearLayout(this);
        base.setOrientation(LinearLayout.VERTICAL);
        base.setBackgroundColor(Color.TRANSPARENT);
        root.addView(base, new FrameLayout.LayoutParams(-1, -1));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        applyOrientation();
        applyWallpaper();
        applyVideoBlur();
        newScramble(false);
        showTimer();
        handler.post(ticker);
    }

    private boolean spaceKeyHeld = false;

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_SPACE) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (!spaceKeyHeld && event.getRepeatCount() == 0) {
                    spaceKeyHeld = true;
                    onTriggerArmed();
                }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                if (spaceKeyHeld) {
                    spaceKeyHeld = false;
                    onTriggerReleased();
                }
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override protected void onPause() {
        spaceKeyHeld = false;
        super.onPause();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(ticker);
        handler.removeCallbacksAndMessages(null);
        releaseVideoPlayer();
        if (toneGenerator != null) { toneGenerator.release(); toneGenerator = null; }
        super.onDestroy();
    }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private TextView label(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        return d;
    }

    private Button button(String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(C_TEXT); b.setTextSize(13);
        b.setAllCaps(false); b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(rounded(C_PANEL_2, 14));
        b.setMinHeight(dp(44));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void addGap(LinearLayout parent, int height) {
        View v = new View(this); parent.addView(v, new LinearLayout.LayoutParams(1, dp(height)));
    }

    private LinearLayout panel() {
        LinearLayout p = column();
        p.setPadding(dp(16), dp(15), dp(16), dp(15));
        p.setBackground(rounded(C_PANEL, 18));
        return p;
    }

    private void rebuildShell(String title, int selected) {
        base.removeAllViews();
        LinearLayout top = row();
        top.setPadding(dp(16), dp(10), dp(16), dp(8));
        TextView brand = label("UA", 21, accent, true);
        top.addView(brand, new LinearLayout.LayoutParams(dp(34), dp(44)));
        TextView heading = label(title, 19, C_TEXT, true);
        top.addView(heading, new LinearLayout.LayoutParams(0, dp(44), 1));
        TextView session = label(currentSession, 11, C_MUTED, false);
        session.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        top.addView(session);
        base.addView(top);
        View divider = new View(this); divider.setBackgroundColor(0x223A4A60);
        base.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
    }

    private void navBar(int selected) {
        LinearLayout nav = row();
        nav.setPadding(dp(5), dp(6), dp(5), dp(7));
        nav.setBackgroundColor(0xF20A111D);
        String[] names = {"Timer", "Stats", "Algorithms", "Sessions", "Settings"};
        for (int i = 0; i < names.length; i++) {
            final int ix = i;
            TextView item = label(names[i], 11, i == selected ? accent : C_MUTED, i == selected);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2), dp(8), dp(2), dp(8));
            item.setBackground(i == selected ? rounded(0x332DE0BC, 12) : rounded(Color.TRANSPARENT, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(43), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            nav.addView(item, lp);
            if (selected == 0) registerUiPart("nav_" + i, names[i] + " navigation button", item);
            item.setOnClickListener(v -> {
                if (ix == 0) showTimer();
                else if (ix == 1) showStats();
                else if (ix == 2) showAlgorithms();
                else if (ix == 3) showSessions();
                else showSettings();
            });
        }
        base.addView(nav);
    }

    private ScrollView scrollArea() {
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        s.setClipToPadding(false);
        s.setPadding(dp(14), dp(10), dp(14), dp(14));
        base.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        return s;
    }

    private String solveBadge(long millis) {
        double seconds = millis / 1000.0;
        if (seconds < 5.0) return "Yiheng Wang? 😭";
        if (seconds < 10.0) return "Elite";
        if (seconds < 15.0) return "Pro";
        if (seconds < 30.0) return "Advanced";
        if (seconds < 60.0) return "Moderate";
        return "Beginner";
    }

    private String solveBadgeDetail(long millis) {
        return String.format(Locale.US, "%.2fs · %s", millis / 1000.0, solveBadge(millis));
    }

    private void notationButtonText(Button b, boolean visible) { if (b != null) b.setText(visible ? "Scramble ▴" : "Scramble ▾"); }

    private void showTimer() {
        customizableViews.clear(); customizableTitles.clear();
        lastScreen = 0;
        rebuildShell("Timer", 0);
        boolean landscape = true;
        ScrollView sc = scrollArea();
        LinearLayout body = landscape ? row() : column();
        body.setGravity(Gravity.TOP);
        LinearLayout landscapePage = landscape ? column() : null;
        if (landscape) {
            sc.addView(landscapePage);
            landscapePage.addView(body, new LinearLayout.LayoutParams(-1, -2));
        } else {
            sc.addView(body);
        }
        LinearLayout left = column();
        LinearLayout right = landscape ? column() : body;
        if (landscape) {
            left.setPadding(dp(4), 0, dp(4), 0);
            right.setPadding(dp(4), 0, dp(4), 0);
            body.addView(left, new LinearLayout.LayoutParams(0, -2, 1));
            body.addView(right, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            left = body;
        }

        LinearLayout scramblePanel = panel();
        LinearLayout head = row();
        head.addView(label("CURRENT SCRAMBLE · " + selectedPuzzle, 11, C_MUTED, true), new LinearLayout.LayoutParams(0, dp(24), 1));
        Button copyScrambleButton = button("Copy", () -> copyText(scramble));
        head.addView(copyScrambleButton, new LinearLayout.LayoutParams(-2, dp(38)));
        registerUiPart("copy_scramble", "Copy scramble button", copyScrambleButton);
        scramblePanel.addView(head);
        registerUiPart("scramble_panel", "Scramble panel", scramblePanel);
        TextView scrambleView = label(scramble, 16, C_TEXT, true);
        scrambleView.setGravity(Gravity.CENTER);
        scrambleView.setPadding(dp(5), dp(9), dp(5), dp(9));
        scrambleView.setTextIsSelectable(true);
        scramblePanel.addView(scrambleView);
        registerUiPart("scramble_text", "Scramble text", scrambleView);
        LinearLayout scrambleCubeRow = landscape ? row() : null;
        if (landscape) {
            scrambleCubeRow.addView(scramblePanel, new LinearLayout.LayoutParams(0, -2, 1.35f));
            left.addView(scrambleCubeRow);
        } else {
            left.addView(scramblePanel);
        }
        addGap(left, 8);

        LinearLayout cubePanel = panel();
        LinearLayout cubeHeader = row();
        cubeHeader.addView(label("LIVE 3D CUBE", 11, C_MUTED, true), new LinearLayout.LayoutParams(0, dp(24), 1));
        Button replayButton = button("Replay", () -> replayScramble());
        cubeHeader.addView(replayButton, new LinearLayout.LayoutParams(-2, dp(38)));
        registerUiPart("replay_scramble", "Replay scramble button", replayButton);
        cubePanel.addView(cubeHeader);
        cubeView = new CubeView(this);
        cubeView.setContentDescription("Interactive three-dimensional Rubik's Cube. Drag to rotate.");
        cubeView.setMoves(scramble);
        cubePanel.addView(cubeView, new LinearLayout.LayoutParams(-1, dp(landscape ? 112 : 190)));
        registerUiPart("cube_panel", "3D cube panel", cubePanel);
        registerUiPart("cube_model", "3D cube model", cubeView);
        if (!landscape) cubePanel.addView(label("Drag to rotate · Pinch to zoom", 10, C_MUTED, false));
        if (landscape) scrambleCubeRow.addView(cubePanel, new LinearLayout.LayoutParams(0, -2, 0.65f));
        else left.addView(cubePanel);
        addGap(right, 4);

        LinearLayout timerPanel = panel();
        stateText = label("READY", 11, C_MUTED, true);
        stateText.setGravity(Gravity.CENTER);
        timerPanel.addView(stateText);
        registerUiPart("timer_state", "Timer status", stateText);
        registerUiPart("timer_panel", "Timer status panel", timerPanel);
        inspectionText = label("Inspection starts with this scramble", 12, C_MUTED, false);
        inspectionText.setGravity(Gravity.CENTER);
        timerPanel.addView(inspectionText);
        registerUiPart("inspection_text", "Inspection text", inspectionText);
        right.addView(timerPanel);
        addGap(right, 10);

        TextView instructions = label("TWO-FINGER TRIGGER · Press both pads together; no hold required", 11, C_MUTED, true);
        instructions.setGravity(Gravity.CENTER);
        triggerPad = new TriggerPadView(this);
        triggerPad.setCallbacks(() -> onTriggerArmed(), () -> onTriggerReleased());
        FrameLayout triggerStage = new FrameLayout(this);
        triggerStage.setClipChildren(false);
        triggerStage.addView(triggerPad, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout centerClock = column();
        centerClock.setGravity(Gravity.CENTER);
        timerText = label("0.000", 35, C_TEXT, true);
        timerText.setGravity(Gravity.CENTER);
        timerText.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        centerClock.addView(timerText, new LinearLayout.LayoutParams(-1, dp(52)));
        registerUiPart("timer_count", "Timer clock", timerText);
        TextView notationText = label(scramble, 9, C_TEXT, true);
        notationText.setGravity(Gravity.CENTER); notationText.setMaxLines(2);
        notationText.setVisibility(View.GONE);
        final Button[] notationButtonHolder = new Button[1];
        Button notationButton = button("Scramble ▾", () -> {
            notationVisible = !notationVisible;
            notationText.setVisibility(notationVisible ? View.VISIBLE : View.GONE);
            notationButtonText(notationButtonHolder[0], notationVisible);
        });
        notationButtonHolder[0] = notationButton;
        notationButton.setTextSize(10);
        centerClock.addView(notationButton, new LinearLayout.LayoutParams(-1, dp(27)));
        registerUiPart("notation_button", "Scramble notation toggle", notationButton);
        Button startSolveButton = button("Start Solve?", () -> beginInspection());
        startSolveButton.setTextSize(11);
        centerClock.addView(startSolveButton, new LinearLayout.LayoutParams(-1, dp(30)));
        registerUiPart("start_solve", "Start Solve button", startSolveButton);
        centerClock.addView(notationText, new LinearLayout.LayoutParams(-1, dp(28)));
        registerUiPart("notation_text", "Scramble notation text", notationText);
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(dp(210), -2, Gravity.CENTER);
        triggerStage.addView(centerClock, clockLp);
        registerUiPart("trigger_stage", "Dual trigger stage", triggerStage);
        registerUiPart("trigger_instructions", "Trigger instructions", instructions);
        landscapePage.addView(instructions, new LinearLayout.LayoutParams(-1, dp(24)));
        landscapePage.addView(triggerStage, new LinearLayout.LayoutParams(-1, dp(150)));
        LinearLayout actions = row();
        Button newScrambleButton = button("＋ New scramble", () -> { if (timerState == RUNNING) toast("Stop the current solve first"); else newScramble(false); });
        actions.addView(newScrambleButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        registerUiPart("new_scramble", "New scramble button", newScrambleButton);
        Button reapplyButton = button("Reapply scramble", () -> { if (cubeView != null) cubeView.setMoves(scramble); });
        actions.addView(reapplyButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        registerUiPart("reapply_scramble", "Reapply scramble button", reapplyButton);
        right.addView(actions);
        addGap(right, 8);

        if (timerState == STOPPED && !solves.isEmpty()) {
            addPenaltyControls(right, solves.get(0));
            right.addView(label("🏅 " + solveBadgeDetail(solves.get(0).millis), 15, accent, true));
            right.addView(button("Reset / discard last result", () -> {
                if (!solves.isEmpty()) solves.remove(0);
                pendingPenalty = "NONE"; timerState = WAITING; saveSolves(); showTimer();
                toast("Last timer result discarded");
            }));
        }
        addGap(right, 8);
        right.addView(label("UA Timer stores solves on this device. Keep the screen awake while timing.", 10, C_MUTED, false));
        Button customizeButton = button("Customize UI", () -> showUiCustomizationDialog());
        right.addView(customizeButton, new LinearLayout.LayoutParams(-1, dp(44)));
        navBar(0);
        applySavedUiLayout();
    }


    private void registerUiPart(String id, String title, View view) {
        customizableViews.put(id, view);
        customizableTitles.put(id, title);
        view.post(() -> restoreUiPart(id, view));
    }

    private void restoreUiPart(String id, View view) {
        JSONObject item = uiLayout.optJSONObject(id);
        if (item == null) {
            try { uiLayout = new JSONObject(prefs.getString("ui_custom_layout", "{}")); item = uiLayout.optJSONObject(id); }
            catch (Exception ignored) {}
        }
        if (item != null) {
            float tx = (float)item.optDouble("x", 0), ty = (float)item.optDouble("y", 0);
            float scale = (float)item.optDouble("scale", 1);
            if (isUiPlacementValid(view, tx, ty, scale, scale)) {
                view.setTranslationX(tx); view.setTranslationY(ty);
                view.setScaleX(scale); view.setScaleY(scale);
            }
        }
    }

    private void applySavedUiLayout() {
        try { uiLayout = new JSONObject(prefs.getString("ui_custom_layout", "{}")); }
        catch (Exception ignored) { uiLayout = new JSONObject(); }
        for (String id : customizableViews.keySet()) {
            View v = customizableViews.get(id);
            if (v != null) restoreUiPart(id, v);
        }
    }

    private void saveUiLayout() {
        try {
            JSONObject out = new JSONObject();
            for (String id : customizableViews.keySet()) {
                View v = customizableViews.get(id);
                if (v == null) continue;
                JSONObject item = new JSONObject();
                item.put("x", v.getTranslationX()); item.put("y", v.getTranslationY());
                item.put("scale", v.getScaleX()); out.put(id, item);
            }
            uiLayout = out;
            prefs.edit().putString("ui_custom_layout", out.toString()).apply();
        } catch (Exception ignored) {}
    }

    private boolean isViewAncestor(View possibleAncestor, View child) {
        ViewParent parent = child.getParent();
        while (parent instanceof View) { if (parent == possibleAncestor) return true; parent = parent.getParent(); }
        return false;
    }

    private boolean isUiPlacementValid(View candidate, float tx, float ty, float sx, float sy) {
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return true;
        int[] loc = new int[2], rootLoc = new int[2];
        candidate.getLocationOnScreen(loc); root.getLocationOnScreen(rootLoc);
        float width = candidate.getWidth() * sx, height = candidate.getHeight() * sy;
        float left = loc[0] - rootLoc[0] + tx - candidate.getTranslationX();
        float top = loc[1] - rootLoc[1] + ty - candidate.getTranslationY();
        float right = left + width, bottom = top + height;
        if (left < 0 || top < 0 || right > root.getWidth() || bottom > root.getHeight()) return false;
        for (View other : customizableViews.values()) {
            if (other == null || other == candidate || other.getVisibility() != View.VISIBLE || other.getWidth() <= 0) continue;
            if (isViewAncestor(candidate, other) || isViewAncestor(other, candidate)) continue;
            int[] ol = new int[2]; other.getLocationOnScreen(ol);
            float l = ol[0] - rootLoc[0], t = ol[1] - rootLoc[1];
            float r = l + other.getWidth() * other.getScaleX(), b = t + other.getHeight() * other.getScaleY();
            boolean intersects = left < r && right > l && top < b && bottom > t;
            if (intersects) return false;
        }
        return true;
    }

    private void showUiCustomizationDialog() {
        if (customizationOverlay != null) {
            root.removeView(customizationOverlay); customizationOverlay = null; saveUiLayout(); return;
        }
        customizationOverlay = new FrameLayout(this);
        customizationOverlay.setBackgroundColor(0xF20A111D);
        LinearLayout editor = column(); editor.setPadding(dp(12), dp(8), dp(12), dp(8));
        editor.addView(label("UI CUSTOMIZATION · UA-2.0.3", 13, accent, true));
        ScrollView choices = new ScrollView(this); LinearLayout list = column();
        for (String id : customizableViews.keySet()) {
            list.addView(button(customizableTitles.get(id), () -> {
                selectedCustomizationId = id; showUiEditorControls(editor);
            }), new LinearLayout.LayoutParams(-1, dp(34)));
        }
        choices.addView(list); editor.addView(choices, new LinearLayout.LayoutParams(-1, dp(75)));
        showUiEditorControls(editor);
        LinearLayout footer = row();
        footer.addView(button("Reset layout", () -> {
            for (View v : customizableViews.values()) if (v != null) {
                v.setTranslationX(0); v.setTranslationY(0); v.setScaleX(1f); v.setScaleY(1f);
            }
            prefs.edit().remove("ui_custom_layout").apply(); uiLayout = new JSONObject();
            saveUiLayout(); toast("Default layout restored");
        }), new LinearLayout.LayoutParams(0, dp(40), 1));
        footer.addView(button("Save / Close", () -> showUiCustomizationDialog()), new LinearLayout.LayoutParams(0, dp(40), 1));
        editor.addView(footer);
        customizationOverlay.addView(editor);
        root.addView(customizationOverlay, new FrameLayout.LayoutParams(-1, dp(350), Gravity.BOTTOM));
    }

    private void showUiEditorControls(LinearLayout editor) {
        View old = editor.findViewWithTag("ui_editor_controls");
        if (old != null) editor.removeView(old);
        View target = customizableViews.get(selectedCustomizationId);
        if (target == null) return;
        LinearLayout controls = column(); controls.setTag("ui_editor_controls");
        controls.addView(label("Selected: " + customizableTitles.get(selectedCustomizationId), 10, C_TEXT, true));
        SeekBar x = new SeekBar(this); x.setMax(200);
        x.setProgress(Math.max(0, Math.min(200, Math.round(target.getTranslationX() * 400f / Math.max(1, root.getWidth()) + 100))));
        SeekBar y = new SeekBar(this); y.setMax(200);
        y.setProgress(Math.max(0, Math.min(200, Math.round(target.getTranslationY() * 400f / Math.max(1, root.getHeight()) + 100))));
        SeekBar size = new SeekBar(this); size.setMax(300);
        size.setProgress(Math.max(0, Math.min(300, Math.round((target.getScaleX() - .5f) * 200))));
        controls.addView(label("Horizontal position", 9, C_MUTED, false)); controls.addView(x);
        controls.addView(label("Vertical position", 9, C_MUTED, false)); controls.addView(y);
        controls.addView(label("Size · 50% to 200%", 9, C_MUTED, false)); controls.addView(size);
        float[] accepted = {target.getTranslationX(), target.getTranslationY(), target.getScaleX()};
        boolean[] ready = {false};
        x.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b,int p,boolean u) {
                if(!ready[0])return; float tx=(p-100)*root.getWidth()/400f;
                if(isUiPlacementValid(target,tx,target.getTranslationY(),target.getScaleX(),target.getScaleY())){target.setTranslationX(tx);accepted[0]=tx;}
                else b.setProgress(Math.max(0,Math.min(200,Math.round(accepted[0]*400f/Math.max(1,root.getWidth())+100))));
            }
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){saveUiLayout();}
        });
        y.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean u){
                if(!ready[0])return;float ty=(p-100)*root.getHeight()/400f;
                if(isUiPlacementValid(target,target.getTranslationX(),ty,target.getScaleX(),target.getScaleY())){target.setTranslationY(ty);accepted[1]=ty;}
                else b.setProgress(Math.max(0,Math.min(200,Math.round(accepted[1]*400f/Math.max(1,root.getHeight())+100))));
            }
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){saveUiLayout();}
        });
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean u){
                if(!ready[0])return;float z=.5f+p/200f;
                if(isUiPlacementValid(target,target.getTranslationX(),target.getTranslationY(),z,z)){target.setScaleX(z);target.setScaleY(z);accepted[2]=z;}
                else b.setProgress(Math.max(0,Math.min(300,Math.round((accepted[2]-.5f)*200))));
            }
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){saveUiLayout();}
        });
        ready[0]=true;
        editor.addView(controls,Math.max(1,editor.getChildCount()-1));
    }

    private void showUiResizePicker() {
        ArrayList<String> ids = new ArrayList<>(customizableViews.keySet());
        String[] names = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) names[i] = customizableTitles.get(ids.get(i));
        new android.app.AlertDialog.Builder(this).setTitle("Choose element to resize")
                .setItems(names, (d, which) -> showUiResizeDialog(ids.get(which))).setNegativeButton("Cancel", null).show();
    }

    private void showUiResizeDialog(String id) {
        View target = customizableViews.get(id);
        if (target == null) return;
        LinearLayout box = column(); box.setPadding(dp(20), dp(12), dp(20), dp(8));
        TextView value = label("Size: " + Math.round(target.getScaleX() * 100) + "%", 14, C_TEXT, true);
        SeekBar size = new SeekBar(this); size.setMax(300);
        size.setProgress(Math.max(0, Math.min(300, Math.round((target.getScaleX() - 0.5f) * 200))));
        box.addView(value); box.addView(size);
        final float[] accepted = {target.getScaleX()};
        size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                float scale = 0.5f + progress / 200f;
                value.setText("Size: " + Math.round(scale * 100) + "%");
                if (isUiPlacementValid(target, target.getTranslationX(), target.getTranslationY(), scale, scale)) {
                    target.setScaleX(scale); target.setScaleY(scale); accepted[0] = scale;
                } else {
                    bar.setProgress(Math.max(0, Math.min(300, Math.round((accepted[0] - 0.5f) * 200))));
                    toast("Resize stopped: screen edge or nearby UI element detected");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) { saveUiLayout(); }
        });
        new android.app.AlertDialog.Builder(this).setTitle(customizableTitles.get(id)).setView(box)
                .setPositiveButton("Save", (d,w) -> saveUiLayout()).setNegativeButton("Cancel", (d,w) -> {
                    target.setScaleX(accepted[0]); target.setScaleY(accepted[0]); saveUiLayout();
                }).show();
    }

    private void addPenaltyControls(LinearLayout parent, Solve solve) {
        LinearLayout p = panel();
        p.addView(label("SOLVE RESULT · " + solve.display(), 13, C_TEXT, true));
        addGap(p, 6);
        LinearLayout r = row();
        r.addView(button("+2", () -> setPenalty(solve, "PLUS2")), new LinearLayout.LayoutParams(0, dp(42), 1));
        r.addView(button("DNF", () -> setPenalty(solve, "DNF")), new LinearLayout.LayoutParams(0, dp(42), 1));
        r.addView(button("DQ", () -> setPenalty(solve, "DQ")), new LinearLayout.LayoutParams(0, dp(42), 1));
        r.addView(button("Clear", () -> setPenalty(solve, "NONE")), new LinearLayout.LayoutParams(0, dp(42), 1));
        p.addView(r);
        parent.addView(p);
    }

    private void setPenalty(Solve solve, String penalty) {
        solve.penalty = penalty;
        saveSolves();
        showTimer();
    }

    private void onTriggerArmed() {
        if (timerState == RUNNING) {
            stopSolve();
        } else if (timerState == INSPECTING) {
            timerState = READY;
            refreshClock();
        }
    }

    private void onTriggerReleased() {
        if (timerState == READY) startSolve();
    }

    private void startSolve() {
        long now = SystemClock.elapsedRealtime();
        if (timerState == INSPECTING || timerState == READY) {
            long inspected = Math.max(0, now - inspectionStart);
            pendingPenalty = "NONE";
            if (inspectionSeconds > 0) {
                if (inspected > inspectionSeconds * 1000L + 2000L) pendingPenalty = "DNF";
                else if (inspected > inspectionSeconds * 1000L) pendingPenalty = "PLUS2";
            }
        }
        solveStart = SystemClock.elapsedRealtimeNanos();
        timerState = RUNNING;
        playTimerTone(ToneGenerator.TONE_PROP_BEEP);
        refreshClock();
    }

    private void stopSolve() {
        if (timerState != RUNNING) return;
        long elapsed = Math.max(0, (SystemClock.elapsedRealtimeNanos() - solveStart) / 1_000_000L);
        Solve s = new Solve();
        s.millis = elapsed; s.penalty = pendingPenalty; s.scramble = scramble;
        s.session = currentSession; s.when = System.currentTimeMillis();
        solves.add(0, s);
        if (solves.size() > 5000) solves.remove(solves.size() - 1);
        timerState = STOPPED;
        playTimerTone(ToneGenerator.TONE_PROP_ACK);
        triggerPadReset();
        saveSolves();
        showTimer();
        if (pendingPenalty.equals("DNF")) toast("Inspection exceeded the limit: DNF applied");
        else if (pendingPenalty.equals("PLUS2")) toast("Inspection exceeded the limit: +2 applied");
        else toast("🏅 " + solveBadgeDetail(elapsed));
    }

    private void triggerPadReset() { if (triggerPad != null) triggerPad.resetGesture(); }

    private void newScramble(boolean ignoredBeginInspection) {
        scramble = generateScramble();
        pendingPenalty = "NONE";
        timerState = WAITING;
        inspectionStart = 0L;
        if (cubeView != null) cubeView.setMoves(scramble);
        if (lastScreen == 0) showTimer();
    }

    private void beginInspection() {
        if (timerState == RUNNING) { toast("Stop the current solve first"); return; }
        if (timerState == INSPECTING || timerState == READY) return;
        pendingPenalty = "NONE";
        inspectionStart = SystemClock.elapsedRealtime();
        if (inspectionSeconds > 0) {
            timerState = INSPECTING;
            if (inspectionText != null) inspectionText.setText("Inspection started · press both pads together when ready");
        } else {
            timerState = READY;
            if (inspectionText != null) inspectionText.setText("Inspection disabled · press both pads together when ready");
        }
        refreshClock();
    }

    private String generateScramble() {
        String[] faces = {"R", "L", "U", "D", "F", "B"};
        String[] suffix = {"", "'", "2"};
        StringBuilder out = new StringBuilder();
        String previousFace = "", previousAxis = "", twoBackAxis = "";
        for (int i = 0; i < 20; i++) {
            String face, axis;
            int guard = 0;
            do {
                face = faces[random.nextInt(faces.length)];
                axis = "RL".contains(face) ? "X" : ("UD".contains(face) ? "Y" : "Z");
                guard++;
            } while (guard < 30 && (face.equals(previousFace) || (axis.equals(previousAxis) && axis.equals(twoBackAxis))));
            out.append(face).append(suffix[random.nextInt(suffix.length)]);
            if (i != 19) out.append(' ');
            twoBackAxis = previousAxis; previousAxis = axis; previousFace = face;
        }
        return out.toString();
    }

    private void replayScramble() {
        if (cubeView != null) cubeView.replay(scramble);
    }

    private void refreshClock() {
        if (timerText == null || isFinishing()) return;
        long now = SystemClock.elapsedRealtime();
        if (timerState == INSPECTING || timerState == READY) {
            long elapsed = Math.max(0, now - inspectionStart);
            long remaining = inspectionSeconds * 1000L - elapsed;
            if (inspectionSeconds <= 0) {
                timerText.setText("0.000");
                stateText.setText("READY · DUAL TRIGGER");
                inspectionText.setText("Press both pads together, then release to start");
            } else {
                long showMs = remaining >= 0 ? remaining : elapsed;
                timerText.setText(String.format(Locale.US, "%d.%d", showMs / 1000L, (showMs % 1000L) / 100L));
                if (timerState == READY) {
                    stateText.setText("ARMED · RELEASE BOTH TO START");
                } else {
                    stateText.setText("INSPECTION");
                }
                if (remaining <= 0) inspectionText.setText("Inspection overrun · +2 after " + inspectionSeconds + "s · DNF after " + (inspectionSeconds + 2) + "s");
                else inspectionText.setText("Press both pads together, then release to start");
                if (remaining < 10_000L) {
                    flashOn = ((now / 300L) % 2L) == 0;
                    timerText.setTextColor(flashOn ? C_RED : C_TEXT);
                    stateText.setTextColor(C_RED);
                } else {
                    timerText.setTextColor(C_TEXT); stateText.setTextColor(C_MUTED);
                }
            }
        } else if (timerState == RUNNING) {
            long ms = Math.max(0, (SystemClock.elapsedRealtimeNanos() - solveStart) / 1_000_000L);
            timerText.setText(formatTime(ms));
            timerText.setTextColor(C_TEXT);
            stateText.setText("SOLVING · PRESS BOTH TO STOP"); stateText.setTextColor(accent);
            inspectionText.setText("The timer uses Android's monotonic clock");
        } else if (timerState == STOPPED && !solves.isEmpty()) {
            timerText.setText(solves.get(0).display());
            timerText.setTextColor(solves.get(0).penalty.equals("DNF") || solves.get(0).penalty.equals("DQ") ? C_RED : C_TEXT);
            stateText.setText("STOPPED · " + solves.get(0).penaltyLabel()); stateText.setTextColor(C_MUTED);
            inspectionText.setText("Generate the next scramble when you're ready");
        } else {
            timerText.setText("0.000"); timerText.setTextColor(C_TEXT);
            stateText.setText(timerState == WAITING ? "WAITING · NOT INSPECTING" : "READY · DUAL TRIGGER"); stateText.setTextColor(C_MUTED);
            inspectionText.setText(timerState == WAITING ? "Tap Start Solve? when your cube is scrambled and you're ready" : "Press both pads together, then release to start");
        }
    }

    private String formatTime(long ms) {
        if (ms >= 60_000L) return String.format(Locale.US, "%d:%02d.%03d", ms / 60_000L, (ms / 1000L) % 60L, ms % 1000L);
        return String.format(Locale.US, "%.3f", ms / 1000.0);
    }

    private void showStats() {
        lastScreen = 1;
        rebuildShell("Statistics", 1);
        ScrollView sc = scrollArea(); LinearLayout content = column(); sc.addView(content);
        ArrayList<Solve> valid = validSolves(solves);
        long pb = Long.MAX_VALUE;
        for (Solve s : valid) pb = Math.min(pb, s.millis + (s.penalty.equals("PLUS2") ? 2000L : 0L));
        LinearLayout hero = panel();
        hero.addView(label("PERSONAL BEST · SINGLE", 11, C_MUTED, true));
        TextView pbv = label(pb == Long.MAX_VALUE ? "—" : formatTime(pb), 36, C_ACCENT, true);
        hero.addView(pbv);
        hero.addView(label(solves.size() + " total recorded solves · " + currentSession, 11, C_MUTED, false));
        content.addView(hero); addGap(content, 10);

        LinearLayout rankPanel = panel();
        rankPanel.addView(label("UA PRACTICE LEVEL · SINGLE PB", 11, C_MUTED, true));
        long rankTime = pb == Long.MAX_VALUE ? -1 : pb;
        String rank = practiceLevel(rankTime);
        rankPanel.addView(label(rank, 25, C_ACCENT, true));
        rankPanel.addView(label("A motivational UA Timer label based on your personal best. It is not an official WCA rank or percentile. Official WCA rankings are event- and results-based.", 10, C_MUTED, false));
        rankPanel.addView(button("Open official WCA rankings", () -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.worldcubeassociation.org/results/rankings/333/single"))); }
            catch (Exception e) { toast("No browser available"); }
        }));
        content.addView(rankPanel); addGap(content, 10);

        LinearLayout grid = column();
        String[][] metrics = {
                {"Ao5", average(solves, 5)}, {"Ao12", average(solves, 12)},
                {"Ao50", average(solves, 50)}, {"Ao100", average(solves, 100)}
        };
        for (int i = 0; i < metrics.length; i += 2) {
            LinearLayout r = row();
            for (int j = i; j < Math.min(i + 2, metrics.length); j++) {
                LinearLayout p = panel(); p.addView(label(metrics[j][0], 12, C_MUTED, true));
                p.addView(label(metrics[j][1], 23, C_TEXT, true));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(82), 1);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3)); r.addView(p, lp);
            }
            grid.addView(r);
        }
        content.addView(grid); addGap(content, 10);
        LinearLayout graphPanel = panel();
        graphPanel.addView(label("SOLVE PROGRESSION", 11, C_MUTED, true));
        graphPanel.addView(new SolveGraphView(this), new LinearLayout.LayoutParams(-1, dp(210)));
        graphPanel.addView(label("Most recent 30 numeric solves · penalties are marked separately", 10, C_MUTED, false));
        content.addView(graphPanel); addGap(content, 10);
        LinearLayout details = panel();
        details.addView(label("SESSION SUMMARY", 11, C_MUTED, true));
        details.addView(label("Current session: " + currentSession, 14, C_TEXT, true));
        details.addView(label("Valid single times: " + valid.size(), 12, C_MUTED, false));
        details.addView(label("DNF: " + countPenalty("DNF") + "   DQ: " + countPenalty("DQ") + "   +2: " + countPenalty("PLUS2"), 12, C_MUTED, false));
        content.addView(details);
        navBar(1);
    }

    private String practiceLevel(long ms) {
        if (ms < 0) return "Set your first solve";
        double sec = ms / 1000.0;
        if (sec >= 60) return "Beginner";
        if (sec >= 30) return "Moderate";
        if (sec >= 15) return "Advanced";
        if (sec >= 10) return "Pro";
        if (sec >= 5) return "Elite";
        return "Yiheng Wang? 😭";
    }

    private void showAlgorithms() {
        lastScreen = 2;
        rebuildShell("CFOP Algorithms", 2);
        ScrollView sc = scrollArea(); LinearLayout content = column(); sc.addView(content);
        LinearLayout selector = row();
        selector.addView(button("F2L · 41", () -> { algorithmTab = 0; showAlgorithms(); }), new LinearLayout.LayoutParams(0, dp(46), 1));
        selector.addView(button("OLL · 57", () -> { algorithmTab = 1; showAlgorithms(); }), new LinearLayout.LayoutParams(0, dp(46), 1));
        selector.addView(button("PLL · 21", () -> { algorithmTab = 2; showAlgorithms(); }), new LinearLayout.LayoutParams(0, dp(46), 1));
        content.addView(selector); addGap(content, 8);
        LinearLayout learning = row();
        learning.addView(button("F2L guide", () -> showLearningDialog("F2L · First Two Layers",
                "F2L solves four corner-edge pairs to complete the first two layers. Keep the cross on D and solve one pair at a time.\n\nCASE A · Pair already connected above its slot\nUse a U turn to align the pair with its slot, then insert with R U R' (right slot) or L' U' L (left slot), adjusting the setup for the slot.\n\nCASE B · Corner and edge separated in U layer\nMove the corner above its target slot, use a short trigger such as R U R' to bring the edge and corner together, then align and insert.\n\nCASE C · Corner twisted in its slot\nExtract it with a safe trigger (for example R U R'), pair it with its edge in U, then insert correctly.\n\nCASE D · Edge in the slot incorrectly\nExtract the edge with a suitable front/right trigger, pair it in U, then reinsert.\n\nUseful triggers to learn: R U R', R U' R', L' U' L, L' U L, and U R U' R'. These are building blocks, not a complete 41-case algorithm chart: exact setup moves depend on piece positions and colors. Always match the corner and edge by their side colors and preserve the solved cross.")), new LinearLayout.LayoutParams(0, dp(44), 1));
        learning.addView(button("Notation quiz", () -> startNotationQuiz()), new LinearLayout.LayoutParams(0, dp(44), 1));
        content.addView(learning); addGap(content, 8);
        LinearLayout learning2 = row();
        learning2.addView(button("Notation guide", () -> showLearningDialog("Cube notation",
                "R / L / U / D / F / B = turn Right / Left / Up / Down / Front / Back face clockwise, as viewed directly at that face.\n\nA prime (') means counter-clockwise: R'. A 2 means a half-turn: U2.\n\nx, y, z rotate the entire cube like R, U, F respectively. Lowercase r, l, u, d, f, b usually mean wide turns (two layers).\n\nThe direction is always defined from the viewpoint of the face being turned.")), new LinearLayout.LayoutParams(0, dp(44), 1));
        content.addView(learning2); addGap(content, 8);
        EditText search = new EditText(this);
        search.setSingleLine(true); search.setTextSize(14); search.setTextColor(C_TEXT);
        search.setHintTextColor(C_MUTED); search.setHint("Search case or move notation");
        search.setHintTextColor(C_MUTED); search.setPadding(dp(12), dp(8), dp(12), dp(8));
        search.setBackground(rounded(C_PANEL_2, 14)); search.setText(searchQuery);
        content.addView(search, new LinearLayout.LayoutParams(-1, dp(48))); addGap(content, 8);
        LinearLayout list = column(); content.addView(list);
        Runnable refill = () -> {
            list.removeAllViews();
            String q = searchQuery.toLowerCase(Locale.ROOT);
            int count = 0;
            for (Algorithm a : algorithms) {
                if ((algorithmTab == 0 && !a.type.equals("F2L")) || (algorithmTab == 1 && !a.type.equals("OLL")) || (algorithmTab == 2 && !a.type.equals("PLL"))) continue;
                if (!q.isEmpty() && !(a.name.toLowerCase(Locale.ROOT).contains(q) || a.main.toLowerCase(Locale.ROOT).contains(q) || a.id.toLowerCase(Locale.ROOT).contains(q))) continue;
                LinearLayout card = panel();
                LinearLayout hd = row();
                hd.addView(label(a.type + " " + a.id + " · " + a.name, 14, C_TEXT, true), new LinearLayout.LayoutParams(0, dp(30), 1));
                String key = a.type + a.id;
                hd.addView(label(favorites.contains(key) ? "★" : "☆", 20, favorites.contains(key) ? accent : C_MUTED, true));
                card.addView(hd);
                TextView alg = label(a.main, 14, accent, true); alg.setPadding(0, dp(5), 0, dp(3));
                card.addView(alg);
                if (!a.alt.isEmpty() && !a.alt.equals(a.main)) card.addView(label("Alternative: " + a.alt, 11, C_MUTED, false));
                boolean expanded = expandedAlgorithmKey.equals(key);
                card.addView(button(expanded ? "Hide 3D walkthrough ▲" : "Show 3D walkthrough ▼", () -> {
                    expandedAlgorithmKey = expandedAlgorithmKey.equals(key) ? "" : key;
                    showAlgorithms();
                }));
                if (expanded) addInlineAlgorithmPlayback(card, a);
                card.addView(label("Tap card header to favorite · Long-press to copy", 9, C_MUTED, false));
                card.setOnClickListener(v -> {
                    if (favorites.contains(key)) favorites.remove(key); else favorites.add(key);
                    saveFavorites(); showAlgorithms();
                });
                card.setOnLongClickListener(v -> { copyText(a.main); return true; });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(11));
                list.addView(card, lp); count++;
            }
            if (count == 0) list.addView(label("No matching cases.", 13, C_MUTED, false));
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { searchQuery = s.toString(); refill.run(); }
            @Override public void afterTextChanged(Editable e) {}
        });
        refill.run();
        navBar(2);
    }

    private void addInlineAlgorithmPlayback(LinearLayout card, Algorithm a) {
        boolean landscape = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout demo = landscape ? row() : column();
        LinearLayout visual = column();
        LinearLayout controls = column();
        CubeView demoCube = new CubeView(this);
        demoCube.setAlgorithmType(a.type, a.id);
        demoCube.setMoves("");
        visual.addView(demoCube, new LinearLayout.LayoutParams(-1, dp(landscape ? 210 : 230)));
        visual.addView(label(a.type.equals("F2L")
                ? "F2L · One target corner-edge pair stays colored (Blue, Red, White/Yellow); other stickers are black."
                : a.type + " · Fully colored, assembled cube.", 10, C_MUTED, false));
        controls.addView(label("Move sequence · " + a.main, 12, C_ACCENT, true));
        TextView speedLabel = label("Playback speed · 1×", 10, C_MUTED, false);
        controls.addView(speedLabel);
        SeekBar speed = new SeekBar(this);
        speed.setMax(4); speed.setProgress(2); controls.addView(speed);
        LinearLayout actions = row();
        actions.addView(button("▶ Play / replay", () -> demoCube.replayAlgorithm(a.main)),
                new LinearLayout.LayoutParams(0, dp(42), 1));
        actions.addView(button("Ⅱ Pause / resume", () -> demoCube.togglePause()),
                new LinearLayout.LayoutParams(0, dp(42), 1));
        actions.addView(button("↺ Reset", () -> demoCube.setMoves("")),
                new LinearLayout.LayoutParams(0, dp(42), 1));
        controls.addView(actions);
        speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) {
                String[] names = {"0.5×", "0.75×", "1×", "1.5×", "2×"};
                speedLabel.setText("Playback speed · " + names[value]);
                demoCube.setPlaybackSpeed(value);
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        if (landscape) {
            demo.addView(visual, new LinearLayout.LayoutParams(0, -2, 1.15f));
            demo.addView(controls, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            demo.addView(visual);
            demo.addView(controls);
        }
        card.addView(demo);
    }

    private void showLearningDialog(String title, String message) {
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("Got it", null).show();
    }

    private void showSessions() {
        lastScreen = 3;
        rebuildShell("Sessions", 3);
        ScrollView sc = scrollArea(); LinearLayout content = column(); sc.addView(content);
        LinearLayout active = panel();
        active.addView(label("ACTIVE SESSION", 11, C_MUTED, true));
        active.addView(label(currentSession, 21, C_TEXT, true));
        long sessionCount = 0;
        for (Solve s : solves) if (currentSession.equals(s.session)) sessionCount++;
        active.addView(label(sessionCount + " solves in this session", 11, C_MUTED, false));
        active.addView(button("＋ Start new session", () -> {
            int n = prefs.getInt("session_number", 1) + 1;
            prefs.edit().putInt("session_number", n).putString("session", "Session " + n).apply();
            currentSession = "Session " + n; showSessions();
        }));
        content.addView(active); addGap(content, 10);
        content.addView(label("RECENT SOLVES", 11, C_MUTED, true)); addGap(content, 6);
        int shown = 0;
        for (Solve s : solves) {
            if (shown >= 80) break;
            LinearLayout p = panel(); LinearLayout r = row();
            TextView left = label(s.display(), 18, s.penalty.equals("DNF") || s.penalty.equals("DQ") ? C_RED : C_TEXT, true);
            r.addView(left, new LinearLayout.LayoutParams(0, dp(30), 1));
            r.addView(label(s.penaltyLabel(), 10, C_MUTED, true)); p.addView(r);
            p.addView(label(s.session + " · " + new java.text.SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(new java.util.Date(s.when)), 10, C_MUTED, false));
            p.addView(label(s.scramble, 10, C_MUTED, false));
            p.addView(button("Delete solve", () -> { solves.remove(s); saveSolves(); showSessions(); }));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 0, 0, dp(11));
            content.addView(p, lp); shown++;
        }
        if (shown == 0) content.addView(label("Your solves will appear here after the first timed attempt.", 13, C_MUTED, false));
        LinearLayout export = panel();
        export.addView(label("DATA", 11, C_MUTED, true));
        export.addView(button("Export CSV", () -> exportCsv()));
        content.addView(export);
        navBar(3);
    }

    private void showSettings() {
        lastScreen = 4;
        rebuildShell("Settings", 4);
        ScrollView sc = scrollArea(); LinearLayout content = column(); sc.addView(content);
        LinearLayout inspect = panel();
        inspect.addView(label("INSPECTION TIME", 11, C_MUTED, true));
        TextView value = label(inspectionSeconds + " seconds", 23, C_TEXT, true);
        inspect.addView(value);
        SeekBar seek = new SeekBar(this); seek.setMax(30); seek.setProgress(inspectionSeconds);
        inspect.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int p, boolean user) { inspectionSeconds = p; value.setText(p + " seconds"); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { prefs.edit().putInt("inspection", inspectionSeconds).apply(); }
        });
        inspect.addView(label("0 disables inspection. 15 seconds matches standard WCA inspection; over 15s adds +2 and over 17s is DNF.", 10, C_MUTED, false));
        content.addView(inspect); addGap(content, 10);

        LinearLayout cubeChoice = panel();
        cubeChoice.addView(label("WHAT'S YOUR CUBE?", 11, C_MUTED, true));
        cubeChoice.addView(label("Puzzle: " + selectedPuzzle, 16, C_TEXT, true));
        cubeChoice.addView(button("Choose puzzle / WCA event", () -> choosePuzzle()));
        cubeChoice.addView(label("Cube: " + selectedCube, 14, C_TEXT, true));
        cubeChoice.addView(button("Choose cube brand / model", () -> chooseCube()));
        cubeChoice.addView(label("WCA events are official competition categories. Brand and model names are community product examples, not WCA approvals. Scramble generation currently remains 3×3-specific.", 10, C_MUTED, false));
        content.addView(cubeChoice); addGap(content, 10);

        LinearLayout orientation = panel(); orientation.addView(label("LANDSCAPE-ONLY TIMER", 11, C_MUTED, true));
        orientation.addView(label("Portrait mode has been removed. UA Timer stays in landscape.", 12, C_TEXT, false));
        content.addView(orientation); addGap(content, 10);

        LinearLayout wallpaperPanel = panel(); wallpaperPanel.addView(label("WALLPAPER & BACKGROUND", 11, C_MUTED, true));
        LinearLayout colors = row();
        int[] colorsArgb = {C_BG, Color.rgb(16, 22, 42), Color.rgb(20, 28, 31), Color.rgb(38, 22, 35)};
        String[] colorNames = {"Midnight", "Indigo", "Forest", "Plum"};
        for (int i = 0; i < colorsArgb.length; i++) {
            final int ix = i;
            Button b = button(colorNames[i], () -> { selectedBackground = ix; prefs.edit().putInt("background", ix).apply(); applyWallpaper(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1); lp.setMargins(dp(2), 0, dp(2), 0); colors.addView(b, lp);
        }
        wallpaperPanel.addView(colors);
        wallpaperPanel.addView(button("Choose image wallpaper", () -> pickWallpaper()));
        wallpaperPanel.addView(button("Choose looping video wallpaper (MP4)", () -> pickVideoWallpaper()));
        wallpaperPanel.addView(button("Clear custom wallpaper", () -> { prefs.edit().remove("wallpaper_uri").remove("video_uri").apply(); applyWallpaper(); }));
        wallpaperPanel.addView(label("Background dim overlay", 11, C_MUTED, true));
        SeekBar dimSeek = new SeekBar(this); dimSeek.setMax(190); dimSeek.setProgress(wallpaperDim); wallpaperPanel.addView(dimSeek);
        dimSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) { wallpaperDim = value; if (wallpaperDimmer != null) wallpaperDimmer.setBackgroundColor(Color.argb(wallpaperDim, 0, 0, 0)); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { prefs.edit().putInt("wallpaper_dim", wallpaperDim).apply(); }
        });
        wallpaperPanel.addView(label("Video background blur · 0% to 50%", 11, C_MUTED, true));
        SeekBar blurSeek = new SeekBar(this); blurSeek.setMax(50); blurSeek.setProgress(wallpaperBlurPercent); wallpaperPanel.addView(blurSeek);
        blurSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) { wallpaperBlurPercent = value; applyVideoBlur(); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { prefs.edit().putInt("video_blur_percent", wallpaperBlurPercent).apply(); }
        });
        wallpaperPanel.addView(label("Video audio volume", 11, C_MUTED, true));
        SeekBar videoSeek = new SeekBar(this); videoSeek.setMax(100); videoSeek.setProgress((int)(videoVolume * 100)); wallpaperPanel.addView(videoSeek);
        videoSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) { videoVolume = value / 100f; if (activeVideoPlayer != null) activeVideoPlayer.setVolume(videoVolume, videoVolume); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { prefs.edit().putFloat("video_volume", videoVolume).apply(); }
        });
        content.addView(wallpaperPanel); addGap(content, 10);

        LinearLayout soundPanel = panel(); soundPanel.addView(label("SOUND EFFECTS", 11, C_MUTED, true));
        soundPanel.addView(button(soundEnabled ? "Disable timer sounds" : "Enable timer sounds", () -> { soundEnabled = !soundEnabled; prefs.edit().putBoolean("sound_enabled", soundEnabled).apply(); showSettings(); }));
        soundPanel.addView(label("Timer sound volume", 11, C_MUTED, true));
        SeekBar soundSeek = new SeekBar(this); soundSeek.setMax(100); soundSeek.setProgress((int)(timerSoundVolume * 100)); soundPanel.addView(soundSeek);
        soundSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean user) { timerSoundVolume = value / 100f; }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) { prefs.edit().putFloat("timer_sound_volume", timerSoundVolume).apply(); if (toneGenerator != null) { toneGenerator.release(); toneGenerator = null; } try { toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, (int)(timerSoundVolume * 100)); } catch (Exception ignored) {} }
        });
        content.addView(soundPanel); addGap(content, 10);

        LinearLayout feedback = panel(); feedback.addView(label("TIMER BEHAVIOR", 11, C_MUTED, true));
        feedback.addView(label("Dual trigger uses two fingers. Press both pads together and release to start; press both together again to stop immediately.", 12, C_TEXT, false));
        feedback.addView(label("Time is measured with Android's monotonic elapsed realtime clock. Solves remain stored locally.", 10, C_MUTED, false));
        content.addView(feedback); addGap(content, 10);
        content.addView(button("Reset all solves", () -> {
            new android.app.AlertDialog.Builder(this).setTitle("Clear solve history?")
                    .setMessage("This permanently removes the solves stored on this device.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Clear", (dialog, which) -> { solves.clear(); saveSolves(); toast("Solve history cleared"); showSettings(); }).show();
        }));
        navBar(4);
    }

    private void choosePuzzle() {
        final String[] events = {
            "2x2x2 Cube", "3x3x3 Cube", "4x4x4 Cube", "5x5x5 Cube", "6x6x6 Cube", "7x7x7 Cube",
            "3x3x3 Blindfolded", "4x4x4 Blindfolded", "5x5x5 Blindfolded", "3x3x3 Fewest Moves",
            "3x3x3 One-Handed", "3x3x3 Multi-Blind", "Clock", "Megaminx", "Pyraminx", "Skewb", "Square-1"
        };
        new android.app.AlertDialog.Builder(this).setTitle("What's your puzzle?")
            .setSingleChoiceItems(events, Math.max(0, java.util.Arrays.asList(events).indexOf(selectedPuzzle)), (d, which) -> {
                selectedPuzzle = events[which];
                prefs.edit().putString("selected_puzzle", selectedPuzzle).apply();
                d.dismiss(); showSettings();
            }).setNegativeButton("Cancel", null).show();
    }

    private void chooseCube() {
        final String[] cubes = {
            "Unbranded", "Other",
            "MoYu · RS3M V5", "MoYu · WeiLong WRM V10", "MoYu · Super RS3M", "MoYu · AoSu", "MoYu · AoChuang",
            "GAN · 12 UI", "GAN · 13 Maglev", "GAN · 14 Maglev", "GAN · 15 Maglev", "GAN · 356 i Carry",
            "QiYi · Tornado V3", "QiYi · Tornado V4", "QiYi · X-Man V3", "QiYi · M Pro", "QiYi · Valk",
            "YJ / MGC · MGC Elite", "YJ / MGC · MGC Evo", "YJ · YuLong", "YJ · ZhiLong",
            "Moretry · Tianma X3", "Moretry · Super AoLong", "DaYan · GuHong Pro", "DaYan · TengYun",
            "MGC · 3x3", "MGC · 4x4",
            "DianSheng · Solar", "DianSheng · Galaxy", "ShengShou · Mr. M", "YuXin · Little Magic",
            "Cyclone Boys · FeiTian", "ZCube", "SaoCube", "Rubik's", "Other branded"
        };
        new android.app.AlertDialog.Builder(this).setTitle("What's your cube?")
            .setItems(cubes, (d, which) -> {
                selectedCube = cubes[which];
                prefs.edit().putString("selected_cube", selectedCube).apply();
                showSettings();
            }).setNegativeButton("Cancel", null).show();
    }

    private void applyOrientation() { setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE); }

    private void startVideoWallpaper(SurfaceTexture texture) {
        String uri = prefs.getString("video_uri", "");
        if (uri.isEmpty() || texture == null) return;
        releaseVideoPlayer();
        try {
            videoSurface = new Surface(texture);
            MediaPlayer player = new MediaPlayer();
            activeVideoPlayer = player;
            player.setDataSource(this, Uri.parse(uri));
            player.setSurface(videoSurface);
            player.setLooping(true);
            player.setVolume(videoVolume, videoVolume);
            player.setOnPreparedListener(mp -> {
                videoPrepared = true;
                applyVideoTransform(mp.getVideoWidth(), mp.getVideoHeight());
                applyVideoBlur();
                if (!isFinishing()) mp.start();
            });
            player.setOnErrorListener((mp, what, extra) -> {
                toast("Video wallpaper could not be played");
                releaseVideoPlayer();
                return true;
            });
            player.prepareAsync();
        } catch (Exception e) {
            releaseVideoPlayer();
            toast("Unable to load video wallpaper");
        }
    }

    private void releaseVideoPlayer() {
        videoPrepared = false;
        if (activeVideoPlayer != null) {
            try { activeVideoPlayer.setOnPreparedListener(null); activeVideoPlayer.setOnErrorListener(null); activeVideoPlayer.release(); } catch (Exception ignored) {}
            activeVideoPlayer = null;
        }
        if (videoSurface != null) { try { videoSurface.release(); } catch (Exception ignored) {} videoSurface = null; }
    }

    private void applyVideoTransform(int videoWidth, int videoHeight) {
        if (videoWallpaper == null || videoWidth <= 0 || videoHeight <= 0) return;
        int viewWidth = videoWallpaper.getWidth(), viewHeight = videoWallpaper.getHeight();
        if (viewWidth <= 0 || viewHeight <= 0) return;
        float scale = Math.max(viewWidth / (float)videoWidth, viewHeight / (float)videoHeight);
        float dx = (viewWidth - videoWidth * scale) * 0.5f;
        float dy = (viewHeight - videoHeight * scale) * 0.5f;
        Matrix matrix = new Matrix();
        matrix.setScale(scale, scale);
        matrix.postTranslate(dx, dy);
        videoWallpaper.setTransform(matrix);
    }

    private void applyVideoBlur() {
        if (videoWallpaper == null || android.os.Build.VERSION.SDK_INT < 31) return;
        if (wallpaperBlurPercent <= 0) videoWallpaper.setRenderEffect(null);
        else { float radius = dp(wallpaperBlurPercent * 0.32f); videoWallpaper.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)); }
    }

    private void applyWallpaper() {
        if (wallpaper == null) return;
        int[] colors = {C_BG, Color.rgb(16, 22, 42), Color.rgb(20, 28, 31), Color.rgb(38, 22, 35)};
        wallpaper.setBackgroundColor(colors[Math.max(0, Math.min(colors.length - 1, selectedBackground))]);
        String videoUri = prefs.getString("video_uri", "");
        if (!videoUri.isEmpty()) {
            wallpaper.setImageDrawable(null); wallpaper.setBackgroundColor(Color.TRANSPARENT);
            videoWallpaper.setVisibility(View.VISIBLE);
            if (videoWallpaper.isAvailable()) startVideoWallpaper(videoWallpaper.getSurfaceTexture());
        } else {
            releaseVideoPlayer();
            videoWallpaper.setVisibility(View.GONE);
            wallpaper.setBackgroundColor(colors[Math.max(0, Math.min(colors.length - 1, selectedBackground))]);
            String uri = prefs.getString("wallpaper_uri", "");
            if (uri.isEmpty()) wallpaper.setImageDrawable(null);
            else { try { wallpaper.setImageURI(Uri.parse(uri)); } catch (Exception e) { wallpaper.setImageDrawable(null); } }
        }
    }

    private void pickVideoWallpaper() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("video/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, 45);
    }

    private void playTimerTone(int tone) {
        if (!soundEnabled || timerSoundVolume <= 0f) return;
        try { if (toneGenerator == null) toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, (int)(timerSoundVolume * 100)); toneGenerator.startTone(tone, 90); } catch (Exception ignored) {}
    }

    private void startNotationQuiz() {
        final String[][] quiz = {
                {"What does R mean?", "Right face clockwise", "Right face counter-clockwise", "Rotate the whole cube", "0"},
                {"What does U' mean?", "Up face clockwise", "Up face counter-clockwise", "Half-turn the Up face", "1"},
                {"What does F2 mean?", "Front face half-turn", "Front face clockwise", "Rotate cube forward", "0"},
                {"What does x mean?", "Turn the Right face", "Rotate the whole cube like an R turn", "Turn two layers", "1"},
                {"What does r usually mean?", "Right wide turn (two layers)", "Right face half-turn", "Reverse the R move", "0"}
        };
        final int[] index = {0}, score = {0};
        showQuizQuestion(quiz, index, score);
    }

    private void showQuizQuestion(String[][] quiz, int[] index, int[] score) {
        lastScreen=2; rebuildShell("Notation quiz",2);
        ScrollView sc=scrollArea(); LinearLayout content=column(); sc.addView(content);
        LinearLayout card=panel();
        if(index[0]>=quiz.length){
            card.addView(label("QUIZ COMPLETE",12,accent,true));
            card.addView(label("Score: "+score[0]+"/"+quiz.length,30,C_TEXT,true));
            card.addView(button("Try again",()->startNotationQuiz()));
            card.addView(button("Back to algorithms",()->showAlgorithms()));
        }else{
            String[] q=quiz[index[0]];
            card.addView(label("QUESTION "+(index[0]+1)+" / "+quiz.length,11,C_MUTED,true));
            card.addView(label(q[0],20,C_TEXT,true));
            String[] choices={q[1],q[2],q[3]};
            for(int i=0;i<choices.length;i++){final int answer=i;card.addView(button(choices[i],()->{
                if(answer==Integer.parseInt(q[4]))score[0]++;
                index[0]++;showQuizQuestion(quiz,index,score);
            }));}
            card.addView(label("Correct so far: "+score[0],11,C_MUTED,false));
            card.addView(button("Cancel quiz",()->showAlgorithms()));
        }
        content.addView(card); navBar(2);
    }

    @Override protected void onPause() { if (activeVideoPlayer != null && videoPrepared && activeVideoPlayer.isPlaying()) activeVideoPlayer.pause(); super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (!prefs.getString("video_uri", "").isEmpty()) { if (activeVideoPlayer != null && videoPrepared) activeVideoPlayer.start(); else if (videoWallpaper != null && videoWallpaper.isAvailable()) startVideoWallpaper(videoWallpaper.getSurfaceTexture()); } }

    private void pickWallpaper() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, 44);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 44 || requestCode == 45) && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            if (requestCode == 44) prefs.edit().putString("wallpaper_uri", uri.toString()).remove("video_uri").apply();
            else prefs.edit().putString("video_uri", uri.toString()).remove("wallpaper_uri").apply();
            applyWallpaper();
        }
    }

    private void copyText(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("UA Timer", text));
        toast("Copied");
    }

    private void toast(String msg) { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); }

    private int countPenalty(String p) {
        int n = 0; for (Solve s : solves) if (p.equals(s.penalty)) n++; return n;
    }

    private ArrayList<Solve> validSolves(ArrayList<Solve> input) {
        ArrayList<Solve> out = new ArrayList<>();
        for (Solve s : input) if (!s.penalty.equals("DNF") && !s.penalty.equals("DQ")) out.add(s);
        return out;
    }

    private String average(ArrayList<Solve> input, int n) {
        if (input.size() < n) return "—";
        ArrayList<Long> values = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Solve s = input.get(i);
            values.add((s.penalty.equals("DNF") || s.penalty.equals("DQ")) ? Long.MAX_VALUE : s.millis + (s.penalty.equals("PLUS2") ? 2000L : 0L));
        }
        Collections.sort(values);
        int trim = n == 5 || n == 12 ? 1 : (n == 50 ? 2 : (n == 100 ? 5 : (int) Math.ceil(n * 0.05)));
        int from = trim, to = n - trim;
        if (from >= to) { from = 0; to = n; }
        long sum = 0; int count = 0;
        for (int i = from; i < to; i++) {
            long v = values.get(i);
            if (v == Long.MAX_VALUE) return "DNF";
            sum += v; count++;
        }
        return count == 0 ? "—" : formatTime(sum / count);
    }

    private void exportCsv() {
        StringBuilder csv = new StringBuilder("session,timestamp,raw_ms,penalty,display,scramble\n");
        for (Solve s : solves) {
            csv.append(csvEscape(s.session)).append(',').append(s.when).append(',').append(s.millis).append(',')
                    .append(s.penalty).append(',').append(csvEscape(s.display())).append(',').append(csvEscape(s.scramble)).append('\n');
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain"); send.putExtra(Intent.EXTRA_SUBJECT, "UA Timer solves.csv");
        send.putExtra(Intent.EXTRA_TEXT, csv.toString());
        startActivity(Intent.createChooser(send, "Export solve data"));
    }

    private String csvEscape(String v) { return "\"" + (v == null ? "" : v.replace("\"", "\"\"")) + "\""; }

    private void loadSolves() {
        solves.clear();
        String raw = prefs.getString("solves", "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Solve s = new Solve(); s.millis = o.optLong("millis", 0); s.penalty = o.optString("penalty", "NONE");
                s.scramble = o.optString("scramble", ""); s.session = o.optString("session", "Session 1"); s.when = o.optLong("when", 0);
                solves.add(s);
            }
        } catch (Exception ignored) {}
    }

    private void saveSolves() {
        JSONArray arr = new JSONArray();
        try {
            for (Solve s : solves) {
                JSONObject o = new JSONObject(); o.put("millis", s.millis); o.put("penalty", s.penalty);
                o.put("scramble", s.scramble); o.put("session", s.session); o.put("when", s.when); arr.put(o);
            }
            prefs.edit().putString("solves", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadFavorites() {
        favorites.clear(); favorites.addAll(prefs.getStringSet("favorites", new HashSet<>()));
    }

    private void saveFavorites() { prefs.edit().putStringSet("favorites", new HashSet<>(favorites)).apply(); }

    private void loadAlgorithms() {
        algorithms.clear();
        try (InputStream is = getAssets().open("algorithms.csv");
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                if (p.length >= 5) algorithms.add(new Algorithm(p[0], p[1], p[2], p[3], p[4]));
            }
        } catch (Exception e) { toast("Could not load the algorithm library"); }
    }

    private static final class Algorithm {
        final String type, id, name, main, alt;
        Algorithm(String type, String id, String name, String main, String alt) {
            this.type = type; this.id = id; this.name = name; this.main = main; this.alt = alt;
        }
    }

    private static final class Solve {
        long millis, when; String penalty = "NONE", scramble = "", session = "Session 1";
        String penaltyLabel() {
            if (penalty.equals("PLUS2")) return "+2";
            if (penalty.equals("DNF")) return "DNF";
            if (penalty.equals("DQ")) return "DQ";
            return "OK";
        }
        String display() {
            if (penalty.equals("DNF")) return "DNF";
            if (penalty.equals("DQ")) return "DQ";
            return MainActivityTime.format(millis + (penalty.equals("PLUS2") ? 2000L : 0L));
        }
    }

    private static final class MainActivityTime {
        static String format(long ms) {
            if (ms >= 60_000L) return String.format(Locale.US, "%d:%02d.%03d", ms / 60_000L, (ms / 1000L) % 60L, ms % 1000L);
            return String.format(Locale.US, "%.3f", ms / 1000.0);
        }
    }

    private static class TriggerPadView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Handler h = new Handler(Looper.getMainLooper());
        private Runnable armedCallback, releasedCallback;
        private boolean bothDown, armed, gestureActive;
        private float split;
        TriggerPadView(Context c) { super(c); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setCallbacks(Runnable onArm, Runnable onRelease) { armedCallback = onArm; releasedCallback = onRelease; }
        void resetGesture() { h.removeCallbacksAndMessages(null); bothDown = false; armed = false; gestureActive = false; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), mid = w / 2f, hh = getHeight(); split = mid;
            float padWidth = w * 0.31f;
            float gap = dpStatic(getContext(), 8);
            float leftRight = padWidth;
            float rightLeft = w - padWidth;
            paint.setColor(0xFF182438);
            c.drawRoundRect(0, 0, leftRight - gap / 2f, hh, 18, 18, paint);
            c.drawRoundRect(rightLeft + gap / 2f, 0, w, hh, 18, 18, paint);
            if (armed || bothDown) {
                paint.setColor(0xFF145C54);
                c.drawRoundRect(0, 0, leftRight - gap / 2f, hh, 18, 18, paint);
                c.drawRoundRect(rightLeft + gap / 2f, 0, w, hh, 18, 18, paint);
            }
            paint.setColor(C_TEXT); paint.setTextAlign(Paint.Align.CENTER); paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD)); paint.setTextSize(dpStatic(getContext(), 14));
            c.drawText("LEFT PAD", leftRight * 0.5f, hh * 0.48f, paint);
            c.drawText("RIGHT PAD", rightLeft + (w - rightLeft) * 0.5f, hh * 0.48f, paint);
            paint.setColor(C_MUTED); paint.setTextSize(dpStatic(getContext(), 9)); paint.setTypeface(Typeface.DEFAULT);
            c.drawText("2 FINGERS", leftRight * 0.5f, hh * 0.70f, paint);
            c.drawText("2 FINGERS", rightLeft + (w - rightLeft) * 0.5f, hh * 0.70f, paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                bothDown = false; gestureActive = false; armed = false;
                invalidate(); return true;
            }
            int action = event.getActionMasked();
            boolean left = false, right = false;
            int remainingPointers = event.getPointerCount();
            for (int i = 0; i < event.getPointerCount(); i++) {
                if ((action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP) && i == event.getActionIndex()) {
                    remainingPointers--; continue;
                }
                float x = event.getX(i);
                float padWidth = getWidth() * 0.31f;
                if (x <= padWidth) left = true;
                else if (x >= getWidth() - padWidth) right = true;
            }
            boolean nowBoth = left && right;
            if (nowBoth && !bothDown) {
                gestureActive = true;
                armed = true;
                if (armedCallback != null) armedCallback.run();
            }
            bothDown = nowBoth;
            if (gestureActive && remainingPointers <= 0) {
                if (armed && releasedCallback != null) releasedCallback.run();
                armed = false; gestureActive = false; bothDown = false;
            }
            invalidate();
            return true;
        }

        @Override protected void onDetachedFromWindow() {
            h.removeCallbacksAndMessages(null);
            armed = false; bothDown = false; gestureActive = false;
            super.onDetachedFromWindow();
        }

        private static int dpStatic(Context c, float v) { return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f); }
    }

    private final class CubeView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final CubeModel model = new CubeModel();
        private float yaw = -0.65f, pitch = 0.55f, zoom = 1f;
        private float downX, downY, pinchStart;
        private boolean dragging;
        private String[] moves = new String[0];
        private int replayIndex;
        private final Handler animation = new Handler(Looper.getMainLooper());
        private boolean replayPaused;
        private int playbackSpeed = 2;
        private long moveDuration = 240L, frameStart, pausedElapsed;
        private float activeAngle;
        private int activeAxis, activeLayer, activeSign, activeTurns;
        private boolean activeWide, activeAll;
        private boolean f2lVisualization;
        private int f2lTopColor = Color.rgb(245, 245, 239);
        private Runnable frameTask;

        CubeView(Context c) { super(c); setLayerType(View.LAYER_TYPE_SOFTWARE, null); }

        void setAlgorithmType(String type, String id) {
            f2lVisualization = "F2L".equals(type);
            if (f2lVisualization) {
                int caseNumber = 1;
                try { caseNumber = Integer.parseInt(id); } catch (Exception ignored) {}
                f2lTopColor = (caseNumber % 2 == 0) ? Color.rgb(245, 245, 239) : Color.rgb(255, 210, 45);
            }
            invalidate();
        }

        void setMoves(String notation) {
            animation.removeCallbacksAndMessages(null);
            frameTask = null; activeAngle = 0; replayPaused = false;
            moves = normalizeMoves(notation);
            model.reset();
            for (String m : moves) model.applyMove(m);
            invalidate();
        }

        void replayAlgorithm(String notation) {
            animation.removeCallbacksAndMessages(null);
            frameTask = null; activeAngle = 0; replayPaused = false;
            moves = normalizeMoves(notation);
            model.reset();
            for (int i = moves.length - 1; i >= 0; i--) model.applyMove(inverseMove(moves[i]));
            replayIndex = 0; invalidate(); startNextAnimatedMove();
        }

        private String[] normalizeMoves(String notation) {
            if (notation == null || notation.trim().isEmpty()) return new String[0];
            String[] raw = notation.trim().split("\\s+");
            ArrayList<String> normalized = new ArrayList<>();
            for (String token : raw) {
                token = token.replace("’", "'");
                // A half turn is its own inverse; tolerate common R2' / r2' notation.
                if (token.endsWith("2'")) token = token.substring(0, token.length() - 1);
                if (token.length() >= 2 && token.charAt(1) == 'w') {
                    token = Character.toLowerCase(token.charAt(0)) + token.substring(2);
                }
                normalized.add(token);
            }
            return normalized.toArray(new String[0]);
        }

        private String inverseMove(String token) {
            if (token.endsWith("2")) return token;
            return token.endsWith("'") ? token.substring(0, token.length() - 1) : token + "'";
        }

        void setPlaybackSpeed(int value) { playbackSpeed = Math.max(0, Math.min(4, value)); }

        void togglePause() {
            if (frameTask == null) return;
            if (!replayPaused) {
                pausedElapsed = Math.max(0, SystemClock.elapsedRealtime() - frameStart);
                replayPaused = true; animation.removeCallbacks(frameTask);
            } else {
                replayPaused = false; frameStart = SystemClock.elapsedRealtime() - pausedElapsed;
                animation.post(frameTask);
            }
        }

        void replay(String notation) {
            animation.removeCallbacksAndMessages(null);
            moves = normalizeMoves(notation);
            model.reset(); replayIndex = 0; replayPaused = false; activeAngle = 0; invalidate();
            startNextAnimatedMove();
        }

        private void startNextAnimatedMove() {
            if (replayIndex >= moves.length) { frameTask = null; activeAngle = 0; invalidate(); return; }
            String token = moves[replayIndex]; char raw = token.charAt(0), face = Character.toUpperCase(raw);
            activeWide = Character.isLowerCase(raw); activeAll = false;
            switch (face) {
                case 'R': activeAxis=0; activeLayer=1; activeSign=-1; break;
                case 'L': activeAxis=0; activeLayer=-1; activeSign=1; break;
                case 'U': activeAxis=1; activeLayer=1; activeSign=1; break;
                case 'D': activeAxis=1; activeLayer=-1; activeSign=-1; break;
                case 'F': activeAxis=2; activeLayer=1; activeSign=-1; break;
                case 'B': activeAxis=2; activeLayer=-1; activeSign=1; break;
                case 'X': activeAxis=0; activeSign=-1; activeAll=true; break;
                case 'Y': activeAxis=1; activeSign=1; activeAll=true; break;
                case 'Z': activeAxis=2; activeSign=-1; activeAll=true; break;
                case 'M': activeAxis=0; activeLayer=0; activeSign=1; break;
                case 'E': activeAxis=1; activeLayer=0; activeSign=-1; break;
                case 'S': activeAxis=2; activeLayer=0; activeSign=-1; break;
                default: model.applyMove(token); replayIndex++; startNextAnimatedMove(); return;
            }
            if (token.contains("'")) activeSign *= -1;
            activeTurns = token.endsWith("2") ? 2 : 1;
            long[] durations = {480, 320, 240, 160, 120};
            long duration = durations[playbackSpeed] * activeTurns;
            frameStart = SystemClock.elapsedRealtime(); pausedElapsed = 0;
            frameTask = new Runnable() {
                @Override public void run() {
                    if (replayPaused) return;
                    long elapsed = SystemClock.elapsedRealtime() - frameStart;
                    float fraction = Math.min(1f, elapsed / (float) duration);
                    activeAngle = activeSign * (float)(Math.PI / 2.0) * activeTurns * fraction;
                    invalidate();
                    if (fraction >= 1f) {
                        model.applyMove(token); replayIndex++; activeAngle = 0;
                        startNextAnimatedMove();
                    } else animation.postDelayed(this, 16);
                }
            };
            animation.post(frameTask);
        }

        @Override protected void onDetachedFromWindow() {
            animation.removeCallbacksAndMessages(null); frameTask = null;
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            canvas.drawColor(Color.TRANSPARENT);
            paint.setStyle(Paint.Style.FILL); paint.setColor(0x33202E42);
            canvas.drawOval(w * 0.22f, h * 0.78f, w * 0.78f, h * 0.88f, paint);
            ArrayList<FacePoly> faces = new ArrayList<>();
            int[][] normals = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};
            // Build occupancy once so touching internal faces are not painted over the
            // visible outside of the cube. During a layer turn, expose only the faces
            // between a moving cubie and a stationary cubie.
            Set<String> occupied = new HashSet<>();
            for (Cubie c : model.cubies) occupied.add(c.x + "," + c.y + "," + c.z);
            for (Cubie cubie : model.cubies) {
                boolean turning = isCubieTurning(cubie);
                for (int[] normal : normals) {
                    String neighborKey = (cubie.x + normal[0]) + "," + (cubie.y + normal[1]) + "," + (cubie.z + normal[2]);
                    boolean neighborExists = occupied.contains(neighborKey);
                    boolean neighborMoves = false;
                    if (neighborExists) {
                        int nx = cubie.x + normal[0], ny = cubie.y + normal[1], nz = cubie.z + normal[2];
                        int neighborLayer = activeAxis == 0 ? nx : (activeAxis == 1 ? ny : nz);
                        neighborMoves = frameTask != null && (activeAll || neighborLayer == activeLayer || (activeWide && neighborLayer == 0)) && Math.abs(activeAngle) > 0.0001f;
                    }
                    if (neighborExists && (!turning || neighborMoves)) continue;
                    float[] bodyCenter = {cubie.x + normal[0] * 0.500f, cubie.y + normal[1] * 0.500f, cubie.z + normal[2] * 0.500f};
                    float[][] bodyCorners = faceCorners(bodyCenter,
                            normal[0] != 0 ? new float[]{0,1,0} : new float[]{1,0,0},
                            normal[2] != 0 ? new float[]{0,1,0} : new float[]{0,0,1}, 0.500f);
                    if (normal[1] != 0) bodyCorners = faceCorners(bodyCenter, new float[]{1,0,0}, new float[]{0,0,1}, 0.500f);
                    if (turning) for (int k = 0; k < 4; k++) bodyCorners[k] = rotateAnimated(bodyCorners[k], activeAxis, activeAngle);
                    addFacePoly(faces, bodyCorners, 0xFF080B10, turning, w, h);
                    Sticker sticker = null;
                    for (Sticker candidate : cubie.stickers) {
                        if (candidate.nx == normal[0] && candidate.ny == normal[1] && candidate.nz == normal[2]) { sticker = candidate; break; }
                    }
                    if (sticker != null) {
                        float[] stickerCenter = {cubie.x + normal[0] * 0.507f, cubie.y + normal[1] * 0.507f, cubie.z + normal[2] * 0.507f};
                        float[][] stickerCorners = faceCorners(stickerCenter,
                                normal[0] != 0 ? new float[]{0,1,0} : new float[]{1,0,0},
                                normal[2] != 0 ? new float[]{0,1,0} : new float[]{0,0,1}, 0.445f);
                        if (normal[1] != 0) stickerCorners = faceCorners(stickerCenter, new float[]{1,0,0}, new float[]{0,0,1}, 0.445f);
                        if (turning) for (int k = 0; k < 4; k++) stickerCorners[k] = rotateAnimated(stickerCorners[k], activeAxis, activeAngle);
                        int stickerColor = (!f2lVisualization || isF2LTargetCubie(cubie)) ? sticker.color : 0xFF080B10;
                        addFacePoly(faces, stickerCorners, stickerColor, turning, w, h);
                    }
                }
            }

            // Painter's algorithm: farther polygons first, nearer polygons last.
            // project() stores camera distance, so larger values are farther away.
            Collections.sort(faces, (a, b) -> Float.compare(b.depth, a.depth));
            paint.setStrokeJoin(Paint.Join.ROUND);
            for (FacePoly f : faces) {
                Path path = new Path();
                path.moveTo(f.points[0][0], f.points[0][1]);
                for (int i = 1; i < 4; i++) path.lineTo(f.points[i][0], f.points[i][1]);
                path.close();
                paint.setStyle(Paint.Style.FILL); paint.setColor(f.color); canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(f.active ? 3.5f : 2.3f)); paint.setColor(f.active ? accent : 0xFF101820); canvas.drawPath(path, paint);
            }
        }

        private boolean isCubieTurning(Cubie cubie) {
            int coordinate = activeAxis == 0 ? cubie.x : (activeAxis == 1 ? cubie.y : cubie.z);
            return frameTask != null && (activeAll || coordinate == activeLayer || (activeWide && coordinate == 0))
                    && Math.abs(activeAngle) > 0.0001f;
        }

        private float[][] faceCorners(float[] center, float[] u, float[] v, float half) {
            int[][] signs = {{-1,-1},{1,-1},{1,1},{-1,1}};
            float[][] corners = new float[4][3];
            for (int k = 0; k < 4; k++) {
                corners[k][0] = center[0] + (u[0] * signs[k][0] + v[0] * signs[k][1]) * half;
                corners[k][1] = center[1] + (u[1] * signs[k][0] + v[1] * signs[k][1]) * half;
                corners[k][2] = center[2] + (u[2] * signs[k][0] + v[2] * signs[k][1]) * half;
            }
            return corners;
        }

        private void addFacePoly(ArrayList<FacePoly> faces, float[][] corners, int color, boolean turning, float w, float h) {
            FacePoly face = new FacePoly();
            face.color = color; face.active = turning; face.points = new float[4][2];
            float zsum = 0;
            for (int k = 0; k < 4; k++) {
                float[] p = project(corners[k][0], corners[k][1], corners[k][2], w, h);
                face.points[k] = new float[]{p[0], p[1]};
                zsum += p[2];
            }
            face.depth = zsum / 4f;
            faces.add(face);
        }

        private boolean isF2LTargetCubie(Cubie cubie) {
            boolean hasBlue = false, hasRed = false, hasSelectedTop = false;
            for (Sticker sticker : cubie.stickers) {
                if (sticker.color == Color.rgb(45, 105, 210)) hasBlue = true;
                if (sticker.color == Color.rgb(210, 46, 56)) hasRed = true;
                if (sticker.color == f2lTopColor) hasSelectedTop = true;
            }
            // Highlight one selected corner and its matching Blue/Red edge only.
            if (cubie.stickers.size() == 3) return hasBlue && hasRed && hasSelectedTop;
            return cubie.stickers.size() == 2 && hasBlue && hasRed;
        }

        private float[] rotateAnimated(float[] p, int axis, float angle) {
            float c = (float)Math.cos(angle), s = (float)Math.sin(angle);
            if (axis == 0) return new float[]{p[0], p[1]*c - p[2]*s, p[1]*s + p[2]*c};
            if (axis == 1) return new float[]{p[0]*c + p[2]*s, p[1], -p[0]*s + p[2]*c};
            return new float[]{p[0]*c - p[1]*s, p[0]*s + p[1]*c, p[2]};
        }

        private float[] project(float x, float y, float z, float w, float h) {
            float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
            float x1 = x * cy + z * sy;
            float z1 = -x * sy + z * cy;
            float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
            float y2 = y * cp - z1 * sp;
            float z2 = y * sp + z1 * cp;
            float distance = Math.max(1.2f, 4.6f - z2);
            float scale = Math.min(w, h) * 0.94f * zoom;
            return new float[]{w * 0.5f + x1 * scale / distance, h * 0.51f - y2 * scale / distance, distance};
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = e.getX(); downY = e.getY(); dragging = true; return true;
            }
            if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() >= 2) {
                pinchStart = distance(e); return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (e.getPointerCount() >= 2) {
                    float d = distance(e);
                    if (pinchStart > 0) zoom = Math.max(0.72f, Math.min(1.55f, zoom * (d / pinchStart)));
                    pinchStart = d;
                } else if (dragging) {
                    float x = e.getX(), y = e.getY();
                    yaw += (x - downX) * 0.012f;
                    pitch += (y - downY) * 0.010f;
                    pitch = Math.max(-1.15f, Math.min(1.15f, pitch));
                    downX = x; downY = y;
                }
                invalidate(); return true;
            }
            if (action == MotionEvent.ACTION_POINTER_UP) { pinchStart = 0; return true; }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) { dragging = false; pinchStart = 0; performClick(); return true; }
            return true;
        }

        private float distance(MotionEvent e) {
            float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
            return (float) Math.sqrt(dx * dx + dy * dy);
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }

    private static final class FacePoly {
        int color; float depth; float[][] points; boolean active;
    }

    private static final class Sticker {
        int nx, ny, nz, color;
        Sticker(int nx, int ny, int nz, int color) { this.nx = nx; this.ny = ny; this.nz = nz; this.color = color; }
    }

    private static final class Cubie {
        int x, y, z;
        final ArrayList<Sticker> stickers = new ArrayList<>();
        Cubie(int x, int y, int z) {
            this.x = x; this.y = y; this.z = z;
            if (x == 1) stickers.add(new Sticker(1, 0, 0, Color.rgb(210, 46, 56)));
            if (x == -1) stickers.add(new Sticker(-1, 0, 0, Color.rgb(255, 125, 43)));
            if (y == 1) stickers.add(new Sticker(0, 1, 0, Color.rgb(245, 245, 239)));
            if (y == -1) stickers.add(new Sticker(0, -1, 0, Color.rgb(255, 210, 45)));
            if (z == 1) stickers.add(new Sticker(0, 0, 1, Color.rgb(45, 105, 210)));
            if (z == -1) stickers.add(new Sticker(0, 0, -1, Color.rgb(40, 180, 105)));
        }
    }

    private static final class CubeModel {
        final ArrayList<Cubie> cubies = new ArrayList<>();
        CubeModel() { reset(); }
        void reset() {
            cubies.clear();
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) cubies.add(new Cubie(x, y, z));
        }
        void applyMove(String token) {
            if (token == null || token.isEmpty()) return;
            char raw = token.charAt(0), face = Character.toUpperCase(raw);
            boolean wide = Character.isLowerCase(raw), whole = face == 'X' || face == 'Y' || face == 'Z';
            int axis, layer = 0, base;
            switch (face) {
                case 'R': axis=0; layer=1; base=-1; break;
                case 'L': axis=0; layer=-1; base=1; break;
                case 'U': axis=1; layer=1; base=1; break;
                case 'D': axis=1; layer=-1; base=-1; break;
                case 'F': axis=2; layer=1; base=-1; break;
                case 'B': axis=2; layer=-1; base=1; break;
                case 'X': axis=0; base=-1; break;
                case 'Y': axis=1; base=1; break;
                case 'Z': axis=2; base=-1; break;
                case 'M': axis=0; base=1; break;
                case 'E': axis=1; base=-1; break;
                case 'S': axis=2; base=-1; break;
                default: return;
            }
            if (token.contains("'")) base *= -1;
            int amount = token.endsWith("2") ? 2 : 1;
            for (int n = 0; n < amount; n++) {
                if (whole) { rotate(axis, -1, base); rotate(axis, 0, base); rotate(axis, 1, base); }
                else if (wide) { rotate(axis, layer, base); rotate(axis, 0, base); }
                else rotate(axis, (face == 'M' || face == 'E' || face == 'S') ? 0 : layer, base);
            }
        }
        private void rotate(int axis, int layer, int sign) {
            for (Cubie c : cubies) {
                int coordinate = axis == 0 ? c.x : (axis == 1 ? c.y : c.z);
                if (coordinate != layer) continue;
                int[] p = rotateVector(c.x, c.y, c.z, axis, sign);
                c.x = p[0]; c.y = p[1]; c.z = p[2];
                for (Sticker s : c.stickers) {
                    int[] n = rotateVector(s.nx, s.ny, s.nz, axis, sign);
                    s.nx = n[0]; s.ny = n[1]; s.nz = n[2];
                }
            }
        }
        private int[] rotateVector(int x, int y, int z, int axis, int sign) {
            if (axis == 0) return sign > 0 ? new int[]{x, -z, y} : new int[]{x, z, -y};
            if (axis == 1) return sign > 0 ? new int[]{z, y, -x} : new int[]{-z, y, x};
            return sign > 0 ? new int[]{-y, x, z} : new int[]{y, -x, z};
        }
    }

    private final class SolveGraphView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        SolveGraphView(Context c) { super(c); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float left = dp(28), right = getWidth() - dp(12), top = dp(15), bottom = getHeight() - dp(28);
            p.setStrokeWidth(dp(1)); p.setColor(0x335E7187);
            for (int i = 0; i <= 4; i++) {
                float y = top + (bottom - top) * i / 4f; canvas.drawLine(left, y, right, y, p);
            }
            ArrayList<Long> values = new ArrayList<>();
            for (int i = Math.min(29, solves.size() - 1); i >= 0; i--) {
                Solve s = solves.get(i);
                if (s.penalty.equals("DNF") || s.penalty.equals("DQ")) continue;
                values.add(s.millis + (s.penalty.equals("PLUS2") ? 2000L : 0L));
            }
            if (values.size() < 2) {
                p.setColor(C_MUTED); p.setTextSize(dp(12)); p.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Complete a few solves to see your trend", getWidth() / 2f, getHeight() / 2f, p); return;
            }
            long min = Collections.min(values), max = Collections.max(values);
            if (min == max) max = min + 1000;
            p.setColor(C_ACCENT); p.setStrokeWidth(dp(2.5f)); p.setStyle(Paint.Style.STROKE);
            Path path = new Path();
            for (int i = 0; i < values.size(); i++) {
                float x = left + (right - left) * i / (values.size() - 1f);
                float y = bottom - (values.get(i) - min) * (bottom - top) / (max - min);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            canvas.drawPath(path, p); p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < values.size(); i++) {
                float x = left + (right - left) * i / (values.size() - 1f);
                float y = bottom - (values.get(i) - min) * (bottom - top) / (max - min);
                p.setColor(C_ACCENT); canvas.drawCircle(x, y, dp(3.5f), p);
            }
            p.setColor(C_MUTED); p.setTextSize(dp(9)); p.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(formatTime(max), left, dp(11), p);
            canvas.drawText(formatTime(min), left, getHeight() - dp(5), p);
        }
    }
}
