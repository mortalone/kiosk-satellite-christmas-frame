// SPDX-License-Identifier: MIT
package me.jxl.kiosk.plugins.christmasframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Calendar;
import java.util.Random;

/**
 * Photorealistic winter & Christmas frame overlay using bundled photographic transparent PNG assets:
 * - Real studio-photographed top snow drift & bottom snow corners
 * - 6 unique real crystal-glass icicle sprites that attach seamlessly to the snow drift edge,
 *   grow over time, crack off when fully grown & heavy, tumble with gravity, shatter, and regrow
 * - 9 real macro-photographed snow tufts, ice crystals, and cinema bokeh orbs in 4 depth layers
 *   with an organic weather cycle (calm pauses, light snow, medium snow, gentle wind flurries).
 */
public final class ChristmasFrameView extends View {
    public interface TelemetryListener {
        void onStateChanged(String phase, int activeFlakes, int brokenCount, String assetSummary);
    }

    private static final int MAX_FLAKES_CAP = 180;
    private static final int MAX_SHARDS = 48;
    private static final int ICICLE_COUNT = 18;
    private static final int ICICLE_SPRITE_COUNT = 6;
    private static final int FLAKE_SPRITE_COUNT = 9; // 0-2 powdery tufts, 3-5 ice crystals, 6-8 bokeh orbs
    private static final int SPARKLE_COUNT = 22;

    private static final int PHASE_PAUSE = 0;
    private static final int PHASE_LIGHT = 1;
    private static final int PHASE_MEDIUM = 2;
    private static final int PHASE_FLURRY = 3;

    private static final int ICICLE_GROWING = 0;
    private static final int ICICLE_FULL = 1;
    private static final int ICICLE_SHAKING = 2;
    private static final int ICICLE_FALLING = 3;

    private final Random rng = new Random();
    private final TelemetryListener telemetryListener;
    private final String packagePath;

    // Configuration
    private String themeMode = "Automatisk";
    private String snowMode = "Naturlig (med pauser)";
    private int maxSnowflakes = 75;
    private boolean showSnowEdges = true;
    private String edgeSize = "Medium";
    private boolean showIcicles = true;
    private boolean iciclesBreak = true;
    private int icicleBreakIntervalSec = 35;
    private int targetFps = 30;
    private boolean running = false;
    private boolean showCalendarCandle = true;
    private String candlePosition = "Nederst højre";
    private String candleSize = "Medium";
    private int candleOffsetX = 20;
    private int candleOffsetY = 24;
    private final CelebrationRenderer celebration = new CelebrationRenderer();
    private int lastActiveTheme = CelebrationRenderer.THEME_CHRISTMAS;

    // Bundled photographic PNG/WebP assets
    private Bitmap topSnowBitmap;
    private Bitmap bottomSnowBitmap;
    private Bitmap candleTopBitmap;
    private Bitmap candleShaftBitmap;
    private Bitmap candleBaseBitmap;
    private Bitmap candleFlameBitmap;
    private Bitmap nyBordbombeBitmap;
    private Bitmap nyGarlandTopBitmap;
    private Bitmap nyClockBitmap;
    private Bitmap nyChampagneBitmap;
    private final Bitmap[] icicleSprites = new Bitmap[ICICLE_SPRITE_COUNT];
    private final Bitmap[] flakeSprites = new Bitmap[FLAKE_SPRITE_COUNT];
    private int loadedIcicleSprites = 0;
    private int loadedFlakeSprites = 0;
    private String assetSummary = "assets=none";

    // Top snow contour profile normalized (0..1 of topSnowBitmap height) scanned from top_snow.png alpha
    private final float[] topSnowEdgeFrac = new float[64];

    // Icicles state
    private final float[] icicleXFrac = new float[ICICLE_COUNT];
    private final int[] icicleSpriteIdx = new int[ICICLE_COUNT];
    private final float[] icicleTargetLenDp = new float[ICICLE_COUNT];
    private final float[] icicleGrowth = new float[ICICLE_COUNT];       // 0.10 .. 1.00
    private final float[] icicleGrowRate = new float[ICICLE_COUNT];     // growth per second
    private final boolean[] icicleFlipX = new boolean[ICICLE_COUNT];
    private final int[] icicleState = new int[ICICLE_COUNT];
    private final float[] icicleFallY = new float[ICICLE_COUNT];
    private final float[] icicleFallVy = new float[ICICLE_COUNT];
    private final float[] icicleRot = new float[ICICLE_COUNT];
    private final float[] icicleRotVel = new float[ICICLE_COUNT];
    private final float[] icicleStateTimer = new float[ICICLE_COUNT];

    // Subtle glinting sparkles on real snow
    private final float[] sparkleXFrac = new float[SPARKLE_COUNT];
    private final float[] sparkleYFrac = new float[SPARKLE_COUNT];
    private final boolean[] sparkleTop = new boolean[SPARKLE_COUNT];
    private final float[] sparklePhase = new float[SPARKLE_COUNT];
    private final float[] sparkleSpeed = new float[SPARKLE_COUNT];

    // Snowflakes (flat arrays, zero allocations per frame)
    private final boolean[] flakeActive = new boolean[MAX_FLAKES_CAP];
    private final float[] flakeX = new float[MAX_FLAKES_CAP];
    private final float[] flakeY = new float[MAX_FLAKES_CAP];
    private final float[] flakeScale = new float[MAX_FLAKES_CAP];
    private final float[] flakeSpeedY = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftAmp = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftPhase = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftFreq = new float[MAX_FLAKES_CAP];
    private final float[] flakeRot = new float[MAX_FLAKES_CAP];
    private final float[] flakeRotVel = new float[MAX_FLAKES_CAP];
    private final int[] flakeAlpha = new int[MAX_FLAKES_CAP];
    private final int[] flakeLayer = new int[MAX_FLAKES_CAP];
    private final int[] flakeSpriteIdx = new int[MAX_FLAKES_CAP];

    // Angular crystal ice shards when icicles crack & shatter
    private final boolean[] shardActive = new boolean[MAX_SHARDS];
    private final float[] shardX = new float[MAX_SHARDS];
    private final float[] shardY = new float[MAX_SHARDS];
    private final float[] shardVx = new float[MAX_SHARDS];
    private final float[] shardVy = new float[MAX_SHARDS];
    private final float[] shardSize = new float[MAX_SHARDS];
    private final float[] shardRot = new float[MAX_SHARDS];
    private final float[] shardRotVel = new float[MAX_SHARDS];
    private final float[] shardLife = new float[MAX_SHARDS];

    // Organic weather state machine
    private int weatherPhase = PHASE_LIGHT;
    private float phaseRemainingSec = 40f;
    private float currentDensity = 0.35f;
    private float targetDensity = 0.42f;
    private float currentWind = 6f;
    private float targetWind = 9f;
    private float nextIcicleBreakSec = 22f;
    private float spawnAccumulator = 0f;
    private int brokenIciclesTotal = 0;

    private long lastFrameMs = 0L;
    private long lastTelemetryMs = 0L;
    private float elapsedSec = 0f;

    // Reusable drawing helpers
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint candleNumPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint candleTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint candleGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shardPath = new Path();
    private final Matrix drawMatrix = new Matrix();
    private final RectF destRect = new RectF();

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            invalidate();
            long delay = Math.max(16L, 1000L / Math.max(15, targetFps));
            postDelayed(this, delay);
        }
    };

    public ChristmasFrameView(Context context, String packagePath, TelemetryListener listener) {
        super(context);
        this.packagePath = packagePath != null ? packagePath : "";
        this.telemetryListener = listener;
        setWillNotDraw(false);
        setBackgroundColor(Color.TRANSPARENT);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);

        sparklePaint.setStyle(Paint.Style.STROKE);
        sparklePaint.setStrokeCap(Paint.Cap.ROUND);
        sparklePaint.setColor(Color.WHITE);

        shardPaint.setStyle(Paint.Style.FILL);
        shardPaint.setColor(0xDCECF8FF);
        shardEdgePaint.setStyle(Paint.Style.STROKE);
        shardEdgePaint.setColor(0xF0FFFFFF);
        shardEdgePaint.setStrokeWidth(1.2f);

        candleNumPaint.setTextAlign(Paint.Align.CENTER);
        candleNumPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
        candleNumPaint.setColor(0xD88B1A16);
        candleTickPaint.setStyle(Paint.Style.STROKE);
        candleTickPaint.setStrokeCap(Paint.Cap.ROUND);
        candleTickPaint.setColor(0x88993B28);

        loadBundledAssets();
        initIcicles();
        initSparkles();
        scheduleNextIcicleBreak();
    }

    public void configure(String themeMode, String countdownRaw,
                          String snowMode, int maxSnowflakes, boolean showSnowEdges, String edgeSize,
                          boolean showIcicles, boolean iciclesBreak, int icicleBreakIntervalSec,
                          int opacityPercent, int targetFps,
                          boolean showCalendarCandle, String candlePosition, String candleSize,
                          int candleOffsetX, int candleOffsetY) {
        this.themeMode = themeMode != null ? themeMode : "Automatisk";
        this.celebration.setCountdownRaw(countdownRaw);
        this.snowMode = snowMode != null ? snowMode : "Naturlig (med pauser)";
        this.maxSnowflakes = Math.max(15, Math.min(MAX_FLAKES_CAP, maxSnowflakes));
        this.showSnowEdges = showSnowEdges;
        this.edgeSize = edgeSize != null ? edgeSize : "Medium";
        this.showIcicles = showIcicles;
        this.iciclesBreak = iciclesBreak;
        this.icicleBreakIntervalSec = Math.max(10, Math.min(180, icicleBreakIntervalSec));
        this.targetFps = Math.max(15, Math.min(60, targetFps));
        this.showCalendarCandle = showCalendarCandle;
        this.candlePosition = candlePosition != null ? candlePosition : "Nederst højre";
        this.candleSize = candleSize != null ? candleSize : "Medium";
        this.candleOffsetX = Math.max(0, Math.min(260, candleOffsetX));
        this.candleOffsetY = Math.max(0, Math.min(260, candleOffsetY));
        setAlpha(Math.max(0.20f, Math.min(1.0f, opacityPercent / 100.0f)));
        applySnowModeImmediateTargets();
    }

    public void startAnimation() {
        if (running) return;
        running = true;
        lastFrameMs = SystemClock.uptimeMillis();
        removeCallbacks(frameRunnable);
        post(frameRunnable);
    }

    public void stopAnimation() {
        running = false;
        removeCallbacks(frameRunnable);
    }

    public void destroyBitmaps() {
        stopAnimation();
        recycleQuietly(topSnowBitmap); topSnowBitmap = null;
        recycleQuietly(bottomSnowBitmap); bottomSnowBitmap = null;
        recycleQuietly(candleTopBitmap); candleTopBitmap = null;
        recycleQuietly(candleShaftBitmap); candleShaftBitmap = null;
        celebration.setAssets(null, null, null, null);
        recycleQuietly(candleBaseBitmap); candleBaseBitmap = null;
        recycleQuietly(candleFlameBitmap); candleFlameBitmap = null;
        recycleQuietly(nyBordbombeBitmap); nyBordbombeBitmap = null;
        recycleQuietly(nyGarlandTopBitmap); nyGarlandTopBitmap = null;
        recycleQuietly(nyClockBitmap); nyClockBitmap = null;
        recycleQuietly(nyChampagneBitmap); nyChampagneBitmap = null;
        for (int i = 0; i < ICICLE_SPRITE_COUNT; i++) {
            recycleQuietly(icicleSprites[i]);
            icicleSprites[i] = null;
        }
        for (int i = 0; i < FLAKE_SPRITE_COUNT; i++) {
            recycleQuietly(flakeSprites[i]);
            flakeSprites[i] = null;
        }
    }

    private static void recycleQuietly(Bitmap b) {
        if (b != null && !b.isRecycled()) {
            try { b.recycle(); } catch (Throwable ignored) {}
        }
    }

    public void triggerIcicleBreakNow() {
        pickAndBreakIcicle(true);
    }

    public void triggerSnowFlurryNow() {
        weatherPhase = PHASE_FLURRY;
        phaseRemainingSec = 24f;
        targetDensity = 1.0f;
        targetWind = (rng.nextBoolean() ? 1f : -1f) * (24f + rng.nextFloat() * 14f);
        notifyTelemetry(true);
    }

    public void triggerFireworkNow() {
        celebration.triggerFireworkNow(getWidth(), getHeight());
        notifyTelemetry(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float edgeScale() {
        if ("Lille".equals(edgeSize)) return 0.68f;
        if ("Stor".equals(edgeSize)) return 1.24f;
        return 0.94f;
    }

    // --- Asset Loading from Plugin ZIP or Extracted Directory ---

    private void loadBundledAssets() {
        for (int i = 0; i < topSnowEdgeFrac.length; i++) topSnowEdgeFrac[i] = 0.55f;

        try {
            topSnowBitmap = BakedWinterAssets.decode("top_snow");
            bottomSnowBitmap = BakedWinterAssets.decode("bottom_snow");
            candleTopBitmap = BakedWinterAssets.decode("candle_top");
            candleShaftBitmap = BakedWinterAssets.decode("candle_shaft");
            candleBaseBitmap = BakedWinterAssets.decode("candle_base");
            candleFlameBitmap = BakedWinterAssets.decode("candle_flame");
            nyBordbombeBitmap = BakedCelebrationAssets.decode("ny_bordbombe");
            nyGarlandTopBitmap = BakedCelebrationAssets.decode("ny_garland_top");
            nyClockBitmap = BakedCelebrationAssets.decode("ny_antique_clock");
            nyChampagneBitmap = BakedCelebrationAssets.decode("ny_champagne");
            celebration.setAssets(nyBordbombeBitmap, nyGarlandTopBitmap, nyClockBitmap, nyChampagneBitmap);

            loadedIcicleSprites = 0;
            for (int i = 0; i < ICICLE_SPRITE_COUNT; i++) {
                icicleSprites[i] = BakedWinterAssets.decode("icicle_" + i);
                if (icicleSprites[i] != null) loadedIcicleSprites++;
            }

            loadedFlakeSprites = 0;
            for (int i = 0; i < FLAKE_SPRITE_COUNT; i++) {
                flakeSprites[i] = BakedWinterAssets.decode("flake_" + i);
                if (flakeSprites[i] != null) loadedFlakeSprites++;
            }

            if (topSnowBitmap != null) {
                scanTopSnowAlphaContour(topSnowBitmap);
            }

            boolean candleReady = candleTopBitmap != null && candleShaftBitmap != null
                    && candleBaseBitmap != null && candleFlameBitmap != null;
            boolean nyReady = nyBordbombeBitmap != null && nyGarlandTopBitmap != null
                    && nyClockBitmap != null && nyChampagneBitmap != null;
            assetSummary = "webp="
                    + (topSnowBitmap != null ? "top+" : "")
                    + (bottomSnowBitmap != null ? "bot+" : "")
                    + loadedIcicleSprites + "ic+"
                    + loadedFlakeSprites + "fl"
                    + (candleReady ? "+candle" : "")
                    + (nyReady ? "+ny4" : "");
        } catch (Throwable t) {
            assetSummary = "webp_err=" + t.getClass().getSimpleName();
        }
    }

    /**
     * Scans the alpha channel of top_snow.png so every icicle attaches physically
     * to the exact underside of the photographed snow drift with zero floating gap.
     */
    private void scanTopSnowAlphaContour(Bitmap bmp) {
        int bw = bmp.getWidth();
        int bh = bmp.getHeight();
        int bins = topSnowEdgeFrac.length;
        for (int b = 0; b < bins; b++) {
            int x = Math.min(bw - 1, Math.max(0, Math.round(((b + 0.5f) / bins) * bw)));
            int lowestOpaqueY = Math.round(bh * 0.25f);
            for (int y = bh - 1; y >= 0; y--) {
                int alpha = Color.alpha(bmp.getPixel(x, y));
                if (alpha > 150) {
                    lowestOpaqueY = y;
                    break;
                }
            }
            // Embed icicle top ~14% inside the snow edge so it emerges naturally from the snow
            topSnowEdgeFrac[b] = Math.max(0.10f, (lowestOpaqueY / (float) bh) * 0.84f);
        }
    }

    private float sampleTopSnowAttachY(float xFrac, float drawnTopSnowHeight) {
        if (!showSnowEdges || topSnowBitmap == null) return 0f;
        int idx = Math.max(0, Math.min(topSnowEdgeFrac.length - 1, Math.round(xFrac * (topSnowEdgeFrac.length - 1))));
        return topSnowEdgeFrac[idx] * drawnTopSnowHeight;
    }

    private void initIcicles() {
        for (int i = 0; i < ICICLE_COUNT; i++) {
            float jitter = (rng.nextFloat() - 0.5f) * 0.58f;
            float xFrac = (i + 0.5f + jitter) / ICICLE_COUNT;
            icicleXFrac[i] = Math.max(0.03f, Math.min(0.97f, xFrac));
            icicleSpriteIdx[i] = i % ICICLE_SPRITE_COUNT;
            icicleFlipX[i] = rng.nextBoolean();

            float edgeBias = (float) Math.pow(Math.abs(icicleXFrac[i] - 0.5f) * 2.0f, 1.15);
            boolean hero = (i % 3 == 0) || (edgeBias > 0.72f);
            float baseLen = hero ? (62f + rng.nextFloat() * 58f) : (30f + rng.nextFloat() * 34f);
            icicleTargetLenDp[i] = baseLen * (0.76f + 0.45f * edgeBias);

            // Start staggered: some already full-grown (ready to break), others still growing!
            if (rng.nextFloat() < 0.45f) {
                icicleGrowth[i] = 1.0f;
                icicleState[i] = ICICLE_FULL;
            } else {
                icicleGrowth[i] = 0.42f + rng.nextFloat() * 0.52f;
                icicleState[i] = ICICLE_GROWING;
            }
            // Slow organic growth over ~55-110 seconds from stub to full heavy icicle
            icicleGrowRate[i] = 1.0f / (55f + rng.nextFloat() * 55f);
        }
    }

    private void initSparkles() {
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            sparkleTop[i] = i < SPARKLE_COUNT - 6;
            sparkleXFrac[i] = 0.03f + rng.nextFloat() * 0.94f;
            sparkleYFrac[i] = 0.18f + rng.nextFloat() * 0.52f;
            sparklePhase[i] = rng.nextFloat() * 6.28f;
            sparkleSpeed[i] = 0.45f + rng.nextFloat() * 0.85f;
        }
    }

    // --- Organic Weather & Physics ---

    private void applySnowModeImmediateTargets() {
        if ("Ingen sne".equals(snowMode)) {
            weatherPhase = PHASE_PAUSE;
            targetDensity = 0f;
            targetWind = 0f;
        } else if ("Altid let sne".equals(snowMode)) {
            weatherPhase = PHASE_LIGHT;
            targetDensity = 0.38f;
            targetWind = 6f;
        } else if ("Altid tæt sne".equals(snowMode)) {
            weatherPhase = PHASE_MEDIUM;
            targetDensity = 0.85f;
            targetWind = 14f;
        }
    }

    private void advanceWeatherCycle(float dt) {
        if (!"Naturlig (med pauser)".equals(snowMode)) {
            applySnowModeImmediateTargets();
        } else {
            phaseRemainingSec -= dt;
            if (phaseRemainingSec <= 0f) {
                pickNextWeatherPhase();
            }
        }
        currentDensity += (targetDensity - currentDensity) * Math.min(1f, dt * 0.16f);
        currentWind += (targetWind - currentWind) * Math.min(1f, dt * 0.24f);
    }

    private void pickNextWeatherPhase() {
        float roll = rng.nextFloat();
        if (weatherPhase == PHASE_PAUSE) {
            weatherPhase = PHASE_LIGHT;
            phaseRemainingSec = 35f + rng.nextFloat() * 50f;
            targetDensity = 0.28f + rng.nextFloat() * 0.20f;
            targetWind = (rng.nextFloat() - 0.5f) * 14f;
        } else if (weatherPhase == PHASE_LIGHT) {
            if (roll < 0.38f) {
                weatherPhase = PHASE_PAUSE;
                phaseRemainingSec = 25f + rng.nextFloat() * 45f;
                targetDensity = 0.0f;
                targetWind = 0f;
            } else if (roll < 0.82f) {
                weatherPhase = PHASE_MEDIUM;
                phaseRemainingSec = 25f + rng.nextFloat() * 40f;
                targetDensity = 0.58f + rng.nextFloat() * 0.24f;
                targetWind = (rng.nextFloat() - 0.5f) * 26f;
            } else {
                weatherPhase = PHASE_FLURRY;
                phaseRemainingSec = 14f + rng.nextFloat() * 14f;
                targetDensity = 0.92f + rng.nextFloat() * 0.08f;
                targetWind = (rng.nextBoolean() ? 1f : -1f) * (20f + rng.nextFloat() * 18f);
            }
        } else if (weatherPhase == PHASE_MEDIUM) {
            if (roll < 0.45f) {
                weatherPhase = PHASE_LIGHT;
                phaseRemainingSec = 30f + rng.nextFloat() * 40f;
                targetDensity = 0.30f + rng.nextFloat() * 0.18f;
                targetWind = (rng.nextFloat() - 0.5f) * 14f;
            } else if (roll < 0.78f) {
                weatherPhase = PHASE_PAUSE;
                phaseRemainingSec = 28f + rng.nextFloat() * 45f;
                targetDensity = 0.0f;
                targetWind = 0f;
            } else {
                weatherPhase = PHASE_FLURRY;
                phaseRemainingSec = 12f + rng.nextFloat() * 14f;
                targetDensity = 1.0f;
                targetWind = (rng.nextBoolean() ? 1f : -1f) * (24f + rng.nextFloat() * 16f);
            }
        } else {
            if (roll < 0.55f) {
                weatherPhase = PHASE_LIGHT;
                phaseRemainingSec = 30f + rng.nextFloat() * 35f;
                targetDensity = 0.25f + rng.nextFloat() * 0.15f;
                targetWind = (rng.nextFloat() - 0.5f) * 12f;
            } else {
                weatherPhase = PHASE_PAUSE;
                phaseRemainingSec = 30f + rng.nextFloat() * 50f;
                targetDensity = 0.0f;
                targetWind = 0f;
            }
        }
        notifyTelemetry(true);
    }

    private void updateSnowflakes(float dt, int w, int h) {
        if (loadedFlakeSprites == 0) return;
        int desiredActive = Math.round(maxSnowflakes * currentDensity);
        int activeCount = 0;

        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (!flakeActive[i]) continue;
            activeCount++;
            float layerWindScale = flakeLayer[i] == 0 ? 0.50f : (flakeLayer[i] == 1 ? 0.85f : (flakeLayer[i] == 2 ? 1.05f : 1.35f));
            float sway = (float) Math.sin(elapsedSec * flakeDriftFreq[i] + flakeDriftPhase[i]) * flakeDriftAmp[i];
            flakeX[i] += (currentWind * layerWindScale + sway) * dt;
            flakeY[i] += flakeSpeedY[i] * dt;
            flakeRot[i] += flakeRotVel[i] * dt;

            if (flakeX[i] < -dp(44)) flakeX[i] = w + dp(36);
            else if (flakeX[i] > w + dp(44)) flakeX[i] = -dp(36);

            if (flakeY[i] > h + dp(44)) {
                flakeActive[i] = false;
                activeCount--;
            }
        }

        if (activeCount < desiredActive && currentDensity > 0.02f) {
            float spawnRate = Math.max(1.8f, desiredActive * 0.17f);
            spawnAccumulator += spawnRate * dt;
            while (spawnAccumulator >= 1.0f && activeCount < desiredActive) {
                spawnAccumulator -= 1.0f;
                if (spawnOneFlake(w)) activeCount++;
                else break;
            }
        }
    }

    private boolean spawnOneFlake(int w) {
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (flakeActive[i]) continue;
            flakeActive[i] = true;
            flakeX[i] = rng.nextFloat() * w;
            flakeY[i] = -dp(12f + rng.nextFloat() * 28f);
            flakeRot[i] = rng.nextFloat() * 360f;

            // Weighted photographic distribution: mostly real powdery tufts + soft depth-of-field bokeh,
            // with occasional delicate real macro ice crystals
            float roll = rng.nextFloat();
            if (roll < 0.36f) {
                // Layer 0: Distant tiny out-of-focus snow particles (bokeh sprites 6..8 scaled small)
                flakeLayer[i] = 0;
                flakeSpriteIdx[i] = 6 + rng.nextInt(3);
                flakeScale[i] = dp(5f + rng.nextFloat() * 4.5f) / 96f;
                flakeSpeedY[i] = dp(18f + rng.nextFloat() * 14f);
                flakeAlpha[i] = 100 + rng.nextInt(70);
                flakeRotVel[i] = 0f;
            } else if (roll < 0.76f) {
                // Layer 1: Natural macro powdery snow tufts (sprites 0..2)
                flakeLayer[i] = 1;
                flakeSpriteIdx[i] = rng.nextInt(3);
                flakeScale[i] = dp(9f + rng.nextFloat() * 9f) / 96f;
                flakeSpeedY[i] = dp(28f + rng.nextFloat() * 22f);
                flakeAlpha[i] = 175 + rng.nextInt(65);
                flakeRotVel[i] = (rng.nextFloat() - 0.5f) * 32f;
            } else if (roll < 0.90f) {
                // Layer 2: Real macro ice crystal snowflakes (sprites 3..5)
                flakeLayer[i] = 2;
                flakeSpriteIdx[i] = 3 + rng.nextInt(3);
                flakeScale[i] = dp(12f + rng.nextFloat() * 10f) / 96f;
                flakeSpeedY[i] = dp(34f + rng.nextFloat() * 22f);
                flakeAlpha[i] = 185 + rng.nextInt(55);
                flakeRotVel[i] = (rng.nextBoolean() ? 1f : -1f) * (16f + rng.nextFloat() * 34f);
            } else {
                // Layer 3: Large dreamy foreground camera-lens bokeh snow orbs (sprites 6..8)
                flakeLayer[i] = 3;
                flakeSpriteIdx[i] = 6 + rng.nextInt(3);
                flakeScale[i] = dp(22f + rng.nextFloat() * 22f) / 96f;
                flakeSpeedY[i] = dp(50f + rng.nextFloat() * 30f);
                flakeAlpha[i] = 95 + rng.nextInt(65);
                flakeRotVel[i] = 0f;
            }

            flakeDriftAmp[i] = dp(7f + rng.nextFloat() * 16f);
            flakeDriftFreq[i] = 0.55f + rng.nextFloat() * 1.05f;
            flakeDriftPhase[i] = rng.nextFloat() * 6.28f;
            return true;
        }
        return false;
    }

    private void scheduleNextIcicleBreak() {
        float minSec = Math.max(8f, icicleBreakIntervalSec * 0.55f);
        float maxSec = icicleBreakIntervalSec * 1.55f;
        nextIcicleBreakSec = minSec + rng.nextFloat() * (maxSec - minSec);
    }

    private void pickAndBreakIcicle(boolean allowAnyGrowing) {
        if (!showIcicles || loadedIcicleSprites == 0) return;
        int[] candidates = new int[ICICLE_COUNT];
        int count = 0;
        // Prefer fully grown heavy icicles!
        for (int i = 0; i < ICICLE_COUNT; i++) {
            if (icicleState[i] == ICICLE_FULL) {
                candidates[count++] = i;
            }
        }
        if (count == 0 && allowAnyGrowing) {
            for (int i = 0; i < ICICLE_COUNT; i++) {
                if (icicleState[i] == ICICLE_GROWING && icicleGrowth[i] > 0.5f) {
                    candidates[count++] = i;
                }
            }
        }
        if (count == 0) return;
        int idx = candidates[rng.nextInt(count)];
        icicleState[idx] = ICICLE_SHAKING;
        icicleStateTimer[idx] = 0.42f;
        icicleRot[idx] = 0f;
    }

    private void updateIcicles(float dt, int w, int h, float drawnTopSnowHeight) {
        if (!showIcicles || loadedIcicleSprites == 0) return;
        if (iciclesBreak) {
            nextIcicleBreakSec -= dt;
            if (nextIcicleBreakSec <= 0f) {
                pickAndBreakIcicle(false);
                scheduleNextIcicleBreak();
            }
        }

        float gravity = dp(860f);
        for (int i = 0; i < ICICLE_COUNT; i++) {
            int st = icicleState[i];
            if (st == ICICLE_GROWING) {
                icicleGrowth[i] += icicleGrowRate[i] * dt;
                if (icicleGrowth[i] >= 1.0f) {
                    icicleGrowth[i] = 1.0f;
                    icicleState[i] = ICICLE_FULL;
                }
            } else if (st == ICICLE_SHAKING) {
                icicleStateTimer[i] -= dt;
                if (icicleStateTimer[i] <= 0f) {
                    float attachY = sampleTopSnowAttachY(icicleXFrac[i], drawnTopSnowHeight);
                    icicleState[i] = ICICLE_FALLING;
                    icicleFallY[i] = attachY;
                    icicleFallVy[i] = dp(24f);
                    icicleRot[i] = 0f;
                    icicleRotVel[i] = (rng.nextBoolean() ? 1f : -1f) * (18f + rng.nextFloat() * 44f);
                    brokenIciclesTotal++;
                    spawnCrackShards(w * icicleXFrac[i], attachY + dp(6f), 10);
                    notifyTelemetry(true);
                }
            } else if (st == ICICLE_FALLING) {
                icicleFallVy[i] += gravity * dt;
                icicleFallY[i] += icicleFallVy[i] * dt;
                icicleRot[i] += icicleRotVel[i] * dt;
                if (icicleFallY[i] > h - dp(10f)) {
                    spawnCrackShards(w * icicleXFrac[i], h - dp(12f), 14);
                    icicleState[i] = ICICLE_GROWING;
                    icicleGrowth[i] = 0.08f;
                }
            }
        }
    }

    private void spawnCrackShards(float x, float y, int count) {
        int spawned = 0;
        for (int i = 0; i < MAX_SHARDS && spawned < count; i++) {
            if (shardActive[i]) continue;
            shardActive[i] = true;
            shardX[i] = x + (rng.nextFloat() - 0.5f) * dp(12f);
            shardY[i] = y;
            shardVx[i] = (rng.nextFloat() - 0.5f) * dp(150f);
            shardVy[i] = -dp(35f + rng.nextFloat() * 95f);
            shardSize[i] = dp(2.2f + rng.nextFloat() * 3.8f);
            shardRot[i] = rng.nextFloat() * 360f;
            shardRotVel[i] = (rng.nextFloat() - 0.5f) * 420f;
            shardLife[i] = 0.55f + rng.nextFloat() * 0.55f;
            spawned++;
        }
    }

    private void updateShards(float dt) {
        float gravity = dp(500f);
        for (int i = 0; i < MAX_SHARDS; i++) {
            if (!shardActive[i]) continue;
            shardLife[i] -= dt;
            if (shardLife[i] <= 0f) {
                shardActive[i] = false;
                continue;
            }
            shardVy[i] += gravity * dt;
            shardX[i] += shardVx[i] * dt;
            shardY[i] += shardVy[i] * dt;
            shardRot[i] += shardRotVel[i] * dt;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0L ? 0.033f : Math.min(0.10f, Math.max(0.005f, (now - lastFrameMs) / 1000.0f));
        lastFrameMs = now;
        elapsedSec += dt;

        int activeTheme = celebration.resolveTheme(themeMode);
        lastActiveTheme = activeTheme;

        if (activeTheme == CelebrationRenderer.THEME_NONE) {
            if (now - lastTelemetryMs > 15_000L) {
                notifyTelemetry(false);
            }
            return;
        }

        if (activeTheme != CelebrationRenderer.THEME_CHRISTMAS) {
            advanceWeatherCycle(dt);
            celebration.stepAndDrawWithDp(canvas, w, h, dt, elapsedSec,
                    getResources().getDisplayMetrics().density,
                    activeTheme, showSnowEdges, edgeSize, snowMode, currentDensity,
                    showCalendarCandle, candlePosition, candleSize, candleOffsetX, candleOffsetY, themeMode);
            if (now - lastTelemetryMs > 15_000L) {
                notifyTelemetry(false);
            }
            return;
        }

        float scale = edgeScale();
        float drawnTopH = 0f;
        if (topSnowBitmap != null && !topSnowBitmap.isRecycled()) {
            // Keep top snow drift tastefully proportioned (~9-15% of portrait height, or scaled aspect)
            float aspectH = w * (topSnowBitmap.getHeight() / (float) topSnowBitmap.getWidth());
            drawnTopH = Math.min(h * 0.18f * scale, aspectH * 0.52f * scale);
        }

        advanceWeatherCycle(dt);
        updateSnowflakes(dt, w, h);
        updateIcicles(dt, w, h, drawnTopH);
        updateShards(dt);

        // 1. Background & midground photographic snowflakes (layers 0, 1, 2)
        drawFlakeLayers(canvas, 0, 2);

        // 2. Photorealistic crystal glass icicles hanging seamlessly beneath top snow drift
        if (showIcicles && loadedIcicleSprites > 0) {
            bitmapPaint.setAlpha(248);
            for (int i = 0; i < ICICLE_COUNT; i++) {
                Bitmap sprite = icicleSprites[icicleSpriteIdx[i]];
                if (sprite == null || sprite.isRecycled()) continue;

                float x = w * icicleXFrac[i];
                float targetLenPx = dp(icicleTargetLenDp[i] * scale);
                float baseScale = targetLenPx / sprite.getHeight();
                float g = icicleGrowth[i];
                int st = icicleState[i];

                drawMatrix.reset();
                float sx = baseScale * (0.48f + 0.52f * g) * (icicleFlipX[i] ? -1f : 1f);
                float sy = baseScale * g;
                drawMatrix.postTranslate(-sprite.getWidth() * 0.5f, 0f);
                drawMatrix.postScale(sx, sy);

                if (st == ICICLE_FALLING) {
                    drawMatrix.postRotate(icicleRot[i]);
                    drawMatrix.postTranslate(x, icicleFallY[i]);
                } else {
                    float attachY = sampleTopSnowAttachY(icicleXFrac[i], drawnTopH);
                    float shakeX = (st == ICICLE_SHAKING)
                            ? (float) Math.sin(elapsedSec * 78f) * dp(2.4f)
                            : 0f;
                    drawMatrix.postTranslate(x + shakeX, attachY);
                }
                canvas.drawBitmap(sprite, drawMatrix, bitmapPaint);
            }
        }

        // 3. Real studio-photographed top snow drift & bottom snow corners
        if (showSnowEdges) {
            bitmapPaint.setAlpha(255);
            if (topSnowBitmap != null && !topSnowBitmap.isRecycled() && drawnTopH > 0f) {
                destRect.set(0f, 0f, w, drawnTopH);
                canvas.drawBitmap(topSnowBitmap, null, destRect, bitmapPaint);
            }
            if (bottomSnowBitmap != null && !bottomSnowBitmap.isRecycled()) {
                float aspectBH = w * (bottomSnowBitmap.getHeight() / (float) bottomSnowBitmap.getWidth());
                float drawnBotH = Math.min(h * 0.18f * scale, aspectBH * 0.52f * scale);
                destRect.set(0f, h - drawnBotH, w, h);
                canvas.drawBitmap(bottomSnowBitmap, null, destRect, bitmapPaint);
                drawSnowSparkles(canvas, w, h, drawnTopH, drawnBotH);
            }
        }

        // 4. Angular glinting crystal shards when icicles crack/shatter
        for (int i = 0; i < MAX_SHARDS; i++) {
            if (!shardActive[i]) continue;
            int alpha = Math.max(0, Math.min(240, Math.round(shardLife[i] * 280f)));
            shardPaint.setAlpha(alpha);
            shardEdgePaint.setAlpha(alpha);
            float sz = shardSize[i];
            canvas.save();
            canvas.translate(shardX[i], shardY[i]);
            canvas.rotate(shardRot[i]);
            shardPath.reset();
            shardPath.moveTo(0f, -sz);
            shardPath.lineTo(sz * 0.52f, 0f);
            shardPath.lineTo(-sz * 0.15f, sz * 0.95f);
            shardPath.lineTo(-sz * 0.58f, -sz * 0.15f);
            shardPath.close();
            canvas.drawPath(shardPath, shardPaint);
            canvas.drawPath(shardPath, shardEdgePaint);
            canvas.restore();
        }

        // 5. Photorealistic transparent Danish calendar candle with living flickering flame
        boolean autoHidePostXmas = "Automatisk".equals(themeMode) && celebration.isAutoPostChristmas();
        if (showCalendarCandle && !autoHidePostXmas) {
            drawPhotorealisticCalendarCandle(canvas, w, h);
        }

        // 6. Dreamy foreground camera-lens bokeh snow (layer 3)
        drawFlakeLayers(canvas, 3, 3);

        if (now - lastTelemetryMs > 15_000L) {
            notifyTelemetry(false);
        }
    }

    private void drawPhotorealisticCalendarCandle(Canvas canvas, int w, int h) {
        if (candleTopBitmap == null || candleShaftBitmap == null
                || candleBaseBitmap == null || candleFlameBitmap == null) return;
        if (candleTopBitmap.isRecycled() || candleShaftBitmap.isRecycled()
                || candleBaseBitmap.isRecycled() || candleFlameBitmap.isRecycled()) return;

        float sizeMult;
        if ("Lille".equals(candleSize)) sizeMult = 0.72f;
        else if ("Stor".equals(candleSize)) sizeMult = 1.32f;
        else if ("Ekstra stor".equals(candleSize)) sizeMult = 1.68f;
        else sizeMult = 1.0f;

        float baseW = Math.min(w * 0.28f, dp(175f)) * sizeMult;
        float pxScale = baseW / candleBaseBitmap.getWidth();

        // Compute real Danish calendar candle burn fraction (1-24 Dec, burning 08:00 -> 24:00 each day)
        Calendar cal = Calendar.getInstance();
        int month = cal.get(Calendar.MONTH); // Calendar.DECEMBER == 11
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int minute = cal.get(Calendar.MINUTE);
        boolean isDecember = (month == Calendar.DECEMBER);

        float burnedDays;
        if (isDecember) {
            int clampedDay = Math.max(1, Math.min(24, day));
            float todayBurn = Math.max(0f, Math.min(1f, ((hour + minute / 60.0f) - 8.0f) / 16.0f));
            burnedDays = (clampedDay - 1) + todayBurn;
        } else {
            burnedDays = 0f;
        }

        // Full shaft height on Dec 1 -> burns down to short stub on Dec 24
        float fullShaftH = baseW * 1.48f;
        float remainingFrac = Math.max(0.08f, 1.0f - (burnedDays / 24.4f));
        float currentShaftH = fullShaftH * remainingFrac;

        float topH = candleTopBitmap.getHeight() * pxScale;
        float baseH = candleBaseBitmap.getHeight() * pxScale;
        float flameH = baseW * 0.42f;
        float flameW = flameH * (candleFlameBitmap.getWidth() / (float) candleFlameBitmap.getHeight());

        float totalH = flameH * 0.72f + topH * 0.75f + currentShaftH + baseH * 0.88f;

        // Anchor position on screen
        float offX = dp(candleOffsetX);
        float offY = dp(candleOffsetY);
        float leftX;
        float bottomY;

        if ("Nederst venstre".equals(candlePosition)) {
            leftX = offX;
            bottomY = h - offY;
        } else if ("Nederst midt".equals(candlePosition)) {
            leftX = (w - baseW) * 0.5f;
            bottomY = h - offY;
        } else if ("Øverst højre".equals(candlePosition)) {
            leftX = w - baseW - offX;
            bottomY = offY + totalH;
        } else if ("Øverst venstre".equals(candlePosition)) {
            leftX = offX;
            bottomY = offY + totalH;
        } else {
            // Default: Nederst højre
            leftX = w - baseW - offX;
            bottomY = h - offY;
        }

        float baseTopY = bottomY - baseH;
        float shaftBottomY = baseTopY + baseH * 0.24f;
        float shaftTopY = shaftBottomY - currentShaftH;
        float topRimY = shaftTopY - topH * 0.72f;
        float centerX = leftX + baseW * 0.50f;
        float wickTipY = topRimY + topH * 0.28f;

        // Organic living flame motion (multi-harmonic sway + natural draft gusts + vertical flicker)
        float t = elapsedSec;
        float gust = (float) Math.pow(Math.max(0f, Math.sin(t * 0.55f + 1.2f)), 5.0) * 6.5f * (float) Math.sin(t * 2.9f);
        float swayDeg = (float) (Math.sin(t * 4.1f) * 4.8f + Math.sin(t * 8.9f) * 2.4f + Math.sin(t * 1.7f) * 2.8f) + gust;
        float flicker = (float) (Math.sin(t * 6.7f) * 0.06f + Math.sin(t * 14.3f) * 0.035f + Math.cos(t * 3.1f) * 0.03f);
        float flameScaleY = 1.0f + flicker * 1.35f;
        float flameScaleX = 1.0f - flicker * 0.65f;

        // 1. Soft warm golden atmospheric halo behind the flame (breathes with flicker)
        float haloR = baseW * (0.58f + flicker * 0.55f);
        float haloCy = wickTipY - flameH * 0.36f;
        candleGlowPaint.setShader(new RadialGradient(
                centerX, haloCy, haloR,
                new int[]{0x70FFBE55, 0x34FF8C24, 0x00FF7A18},
                new float[]{0f, 0.42f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(centerX, haloCy, haloR, candleGlowPaint);

        // 2. Wax shaft (stretched smoothly to today's remaining burn height)
        bitmapPaint.setAlpha(255);
        destRect.set(leftX, shaftTopY, leftX + baseW, shaftBottomY);
        canvas.drawBitmap(candleShaftBitmap, null, destRect, bitmapPaint);

        // 3. Spruce pine wreath, red berries, pine cone & lower candle base
        destRect.set(leftX, baseTopY, leftX + baseW, bottomY);
        canvas.drawBitmap(candleBaseBitmap, null, destRect, bitmapPaint);

        // 4. Melted glowing concave top rim & charred wick (drawn BEFORE numbers so numbers sit right up to the melted lip!)
        destRect.set(leftX, topRimY, leftX + baseW, topRimY + topH);
        canvas.drawBitmap(candleTopBitmap, null, destRect, bitmapPaint);

        // 5. Classic Danish 1-24 crimson serif numbers & tick marks aligned directly to the melted front wax lip!
        float meltedLipY = topRimY + topH * 0.42f;
        float wreathTopY = baseTopY + baseH * 0.24f;
        float visibleWaxSpan = Math.max(dp(12f), wreathTopY - meltedLipY);

        canvas.save();
        canvas.clipRect(leftX + baseW * 0.24f, meltedLipY, leftX + baseW * 0.76f, wreathTopY);

        // Exact burn-aligned row spacing: remaining days (24 - burnedDays) fill the exact wax from meltedLipY to wreathTopY
        float remainingDays = Math.max(0.6f, 24.0f - burnedDays);
        float rowStep = visibleWaxSpan / (remainingDays + 0.45f);
        // Clamp rowStep gently so numbers stay well-proportioned on both Dec 1 and Dec 24
        float minStep = baseW * 0.068f;
        float maxStep = baseW * 0.145f;
        rowStep = Math.max(minStep, Math.min(maxStep, rowStep));

        float textSize = Math.max(dp(7.5f), rowStep * 0.78f);
        candleNumPaint.setTextSize(textSize);
        candleTickPaint.setStrokeWidth(Math.max(1f, dp(0.7f)));
        float tickInner = baseW * 0.088f;
        float tickOuter = baseW * 0.138f;

        // Position day numbers directly relative to burnedDays at meltedLipY:
        // When burnedDays = 15.0 (Dec 16 08:00), day 16 sits cleanly right below meltedLipY;
        // As the day progresses (15.0 -> 16.0), meltedLipY slowly melts down across day 16 toward day 17!
        for (int d = 1; d <= 24; d++) {
            float offsetDays = d - burnedDays; // 1.0 at start of day d, 0.0 when day d is fully burned
            float baselineY = meltedLipY + offsetDays * rowStep;
            if (baselineY < meltedLipY - textSize * 0.2f || baselineY > wreathTopY + textSize) continue;
            String label = String.valueOf(d);
            canvas.drawText(label, centerX, baselineY, candleNumPaint);
            float tickY = baselineY - textSize * 0.33f;
            canvas.drawLine(centerX - tickOuter, tickY, centerX - tickInner, tickY, candleTickPaint);
            canvas.drawLine(centerX + tickInner, tickY, centerX + tickOuter, tickY, candleTickPaint);
        }
        canvas.restore();

        // 6. Warm translucent subsurface amber glow inside the upper wax below the flame
        float waxGlowR = baseW * 0.30f;
        candleGlowPaint.setShader(new RadialGradient(
                centerX, topRimY + topH * 0.55f, waxGlowR,
                new int[]{0x48FFB84D, 0x1CFF8C1A, 0x00FF8C1A},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(centerX, topRimY + topH * 0.55f, waxGlowR, candleGlowPaint);

        // 7. Real studio-photographed dancing flame pivoted cleanly at the wick tip
        canvas.save();
        canvas.translate(centerX, wickTipY + flameH * 0.06f);
        canvas.rotate(swayDeg);
        canvas.scale(flameScaleX, flameScaleY);
        bitmapPaint.setAlpha(Math.max(225, Math.min(255, Math.round(244 + flicker * 140))));
        destRect.set(-flameW * 0.5f, -flameH * 0.88f, flameW * 0.5f, flameH * 0.12f);
        canvas.drawBitmap(candleFlameBitmap, null, destRect, bitmapPaint);
        canvas.restore();
    }

    private void drawFlakeLayers(Canvas canvas, int minLayer, int maxLayer) {
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (!flakeActive[i]) continue;
            int layer = flakeLayer[i];
            if (layer < minLayer || layer > maxLayer) continue;
            int spIdx = flakeSpriteIdx[i];
            if (spIdx < 0 || spIdx >= FLAKE_SPRITE_COUNT) continue;
            Bitmap sp = flakeSprites[spIdx];
            if (sp == null || sp.isRecycled()) continue;

            bitmapPaint.setAlpha(flakeAlpha[i]);
            float s = flakeScale[i];
            drawMatrix.reset();
            drawMatrix.postTranslate(-sp.getWidth() * 0.5f, -sp.getHeight() * 0.5f);
            if (flakeRotVel[i] != 0f) {
                drawMatrix.postRotate(flakeRot[i]);
            }
            drawMatrix.postScale(s, s);
            drawMatrix.postTranslate(flakeX[i], flakeY[i]);
            canvas.drawBitmap(sp, drawMatrix, bitmapPaint);
        }
    }

    private void drawSnowSparkles(Canvas canvas, int w, int h, float drawnTopH, float drawnBotH) {
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            float wave = (float) Math.sin(elapsedSec * sparkleSpeed[i] + sparklePhase[i]);
            if (wave < 0.78f) continue;
            float intensity = (wave - 0.78f) / 0.22f;
            int alpha = Math.round(intensity * intensity * 195f);
            if (alpha < 12) continue;

            float x = w * sparkleXFrac[i];
            float y;
            if (sparkleTop[i]) {
                y = sampleTopSnowAttachY(sparkleXFrac[i], drawnTopH) * sparkleYFrac[i];
            } else {
                // Keep bottom sparkles inside left/right snow corner zones
                if (sparkleXFrac[i] > 0.28f && sparkleXFrac[i] < 0.72f) continue;
                y = h - drawnBotH * (0.12f + sparkleYFrac[i] * 0.45f);
            }
            float r = dp(2.0f + intensity * 2.4f);
            sparklePaint.setAlpha(alpha);
            sparklePaint.setStrokeWidth(dp(0.85f));
            canvas.drawLine(x - r, y, x + r, y, sparklePaint);
            canvas.drawLine(x, y - r, x, y + r, sparklePaint);
        }
    }

    private void notifyTelemetry(boolean force) {
        long now = SystemClock.uptimeMillis();
        if (!force && now - lastTelemetryMs < 15_000L) return;
        lastTelemetryMs = now;
        if (telemetryListener == null) return;
        int active = 0;
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (flakeActive[i]) active++;
        }
        String phaseName;
        if (lastActiveTheme != CelebrationRenderer.THEME_CHRISTMAS) {
            phaseName = "theme=" + CelebrationRenderer.themeName(lastActiveTheme)
                    + "|fw=" + celebration.getActiveFireworkCount()
                    + "|cf=" + celebration.getActiveConfettiCount()
                    + "|cd=" + celebration.getCountdownSummary();
            telemetryListener.onStateChanged(phaseName, celebration.getActiveConfettiCount(), brokenIciclesTotal, assetSummary);
            return;
        }
        switch (weatherPhase) {
            case PHASE_PAUSE: phaseName = "PAUSE"; break;
            case PHASE_MEDIUM: phaseName = "MEDIUM"; break;
            case PHASE_FLURRY: phaseName = "FLURRY"; break;
            default: phaseName = "LIGHT"; break;
        }
        telemetryListener.onStateChanged("theme=CHRISTMAS|" + phaseName + "|cd=" + celebration.getCountdownSummary(), active, brokenIciclesTotal, assetSummary);
    }
}
