// SPDX-License-Identifier: MIT
package me.jxl.kiosk.plugins.christmasframe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

public final class ChristmasFrameView extends View {
    public interface TelemetryListener {
        void onStateChanged(String phase, int activeFlakes, int brokenCount);
    }

    private static final int MAX_FLAKES_CAP = 180;
    private static final int MAX_SHARDS = 36;
    private static final int ICICLE_COUNT = 22;

    private static final int PHASE_PAUSE = 0;
    private static final int PHASE_LIGHT = 1;
    private static final int PHASE_MEDIUM = 2;
    private static final int PHASE_FLURRY = 3;

    private static final int ICICLE_HANGING = 0;
    private static final int ICICLE_SHAKING = 1;
    private static final int ICICLE_FALLING = 2;
    private static final int ICICLE_REGROWING = 3;

    private final Random rng = new Random();
    private TelemetryListener telemetryListener;

    // Configuration
    private String snowMode = "Naturlig (med pauser)";
    private int maxSnowflakes = 75;
    private boolean showSnowEdges = true;
    private String edgeSize = "Medium";
    private boolean showIcicles = true;
    private boolean iciclesBreak = true;
    private int icicleBreakIntervalSec = 35;
    private int targetFps = 30;
    private boolean running = false;

    // Snowflakes (flat arrays for zero allocation per frame)
    private final boolean[] flakeActive = new boolean[MAX_FLAKES_CAP];
    private final float[] flakeX = new float[MAX_FLAKES_CAP];
    private final float[] flakeY = new float[MAX_FLAKES_CAP];
    private final float[] flakeRadius = new float[MAX_FLAKES_CAP];
    private final float[] flakeSpeedY = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftAmp = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftPhase = new float[MAX_FLAKES_CAP];
    private final float[] flakeDriftFreq = new float[MAX_FLAKES_CAP];
    private final int[] flakeAlpha = new int[MAX_FLAKES_CAP];
    private final int[] flakeLayer = new int[MAX_FLAKES_CAP];

    // Icicles
    private final float[] icicleXFrac = new float[ICICLE_COUNT];
    private final float[] icicleBaseWidth = new float[ICICLE_COUNT];
    private final float[] icicleFullLength = new float[ICICLE_COUNT];
    private final float[] icicleCurLength = new float[ICICLE_COUNT];
    private final int[] icicleState = new int[ICICLE_COUNT];
    private final float[] icicleFallY = new float[ICICLE_COUNT];
    private final float[] icicleFallVy = new float[ICICLE_COUNT];
    private final float[] icicleRot = new float[ICICLE_COUNT];
    private final float[] icicleRotVel = new float[ICICLE_COUNT];
    private final float[] icicleStateTimer = new float[ICICLE_COUNT];
    private final float[] icicleShimmerPhase = new float[ICICLE_COUNT];

    // Ice crack / shatter shards
    private final boolean[] shardActive = new boolean[MAX_SHARDS];
    private final float[] shardX = new float[MAX_SHARDS];
    private final float[] shardY = new float[MAX_SHARDS];
    private final float[] shardVx = new float[MAX_SHARDS];
    private final float[] shardVy = new float[MAX_SHARDS];
    private final float[] shardSize = new float[MAX_SHARDS];
    private final float[] shardLife = new float[MAX_SHARDS];

    // Organic weather state machine
    private int weatherPhase = PHASE_LIGHT;
    private float phaseRemainingSec = 40f;
    private float currentDensity = 0.35f;
    private float targetDensity = 0.40f;
    private float currentWind = 6f;
    private float targetWind = 8f;
    private float nextIcicleBreakSec = 25f;
    private float spawnAccumulator = 0f;
    private int brokenIciclesTotal = 0;

    private long lastFrameMs = 0L;
    private long lastTelemetryMs = 0L;
    private float elapsedSec = 0f;
    private int cachedW = 0;
    private int cachedH = 0;

    // Reusable drawing objects
    private final Paint snowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgeSnowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgeShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iciclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint icicleHighlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path topEdgePath = new Path();
    private final Path topEdgeShadowPath = new Path();
    private final Path bottomLeftPath = new Path();
    private final Path bottomRightPath = new Path();
    private final Path iciclePath = new Path();

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            invalidate();
            long delay = Math.max(16L, 1000L / Math.max(15, targetFps));
            postDelayed(this, delay);
        }
    };

    public ChristmasFrameView(Context context, TelemetryListener listener) {
        super(context);
        this.telemetryListener = listener;
        setWillNotDraw(false);
        setBackgroundColor(Color.TRANSPARENT);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);

        snowPaint.setStyle(Paint.Style.FILL);
        snowPaint.setColor(Color.WHITE);

        edgeSnowPaint.setStyle(Paint.Style.FILL);
        edgeShadowPaint.setStyle(Paint.Style.FILL);
        edgeShadowPaint.setColor(0x3894B8D8);

        iciclePaint.setStyle(Paint.Style.FILL);
        icicleHighlightPaint.setStyle(Paint.Style.STROKE);
        icicleHighlightPaint.setStrokeCap(Paint.Cap.ROUND);
        icicleHighlightPaint.setColor(0xBBFFFFFF);

        shardPaint.setStyle(Paint.Style.FILL);
        shardPaint.setColor(0xDDE6F7FF);

        initIcicles();
        scheduleNextIcicleBreak();
    }

    public void configure(String snowMode, int maxSnowflakes, boolean showSnowEdges, String edgeSize,
                          boolean showIcicles, boolean iciclesBreak, int icicleBreakIntervalSec,
                          int opacityPercent, int targetFps) {
        this.snowMode = snowMode != null ? snowMode : "Naturlig (med pauser)";
        this.maxSnowflakes = Math.max(15, Math.min(MAX_FLAKES_CAP, maxSnowflakes));
        this.showSnowEdges = showSnowEdges;
        boolean edgeChanged = !this.edgeSize.equals(edgeSize);
        this.edgeSize = edgeSize != null ? edgeSize : "Medium";
        this.showIcicles = showIcicles;
        this.iciclesBreak = iciclesBreak;
        this.icicleBreakIntervalSec = Math.max(10, Math.min(180, icicleBreakIntervalSec));
        this.targetFps = Math.max(15, Math.min(60, targetFps));
        setAlpha(Math.max(0.20f, Math.min(1.0f, opacityPercent / 100.0f)));

        if (edgeChanged && cachedW > 0 && cachedH > 0) {
            rebuildStaticGeometry(cachedW, cachedH);
        }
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

    public void triggerIcicleBreakNow() {
        pickAndBreakIcicle();
    }

    public void triggerSnowFlurryNow() {
        weatherPhase = PHASE_FLURRY;
        phaseRemainingSec = 22f;
        targetDensity = 1.0f;
        targetWind = (rng.nextBoolean() ? 1f : -1f) * (24f + rng.nextFloat() * 14f);
        notifyTelemetry(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        return false; // 100% touch passthrough
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false; // 100% touch passthrough
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0) {
            cachedW = w;
            cachedH = h;
            rebuildStaticGeometry(w, h);
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    private float edgeScale() {
        if ("Lille".equals(edgeSize)) return 0.72f;
        if ("Stor".equals(edgeSize)) return 1.32f;
        return 1.0f;
    }

    private void initIcicles() {
        for (int i = 0; i < ICICLE_COUNT; i++) {
            float baseFrac = (i + 0.35f + rng.nextFloat() * 0.35f) / ICICLE_COUNT;
            icicleXFrac[i] = Math.max(0.02f, Math.min(0.98f, baseFrac));
            icicleBaseWidth[i] = 6f + rng.nextFloat() * 10f;
            // Make corner icicles slightly longer and center ones slightly shorter so photos stay clear
            float edgeBias = Math.abs(icicleXFrac[i] - 0.5f) * 2.0f; // 0 center, 1 edges
            icicleFullLength[i] = (18f + rng.nextFloat() * 34f) * (0.75f + 0.55f * edgeBias);
            icicleCurLength[i] = icicleFullLength[i];
            icicleState[i] = ICICLE_HANGING;
            icicleShimmerPhase[i] = rng.nextFloat() * 6.28f;
        }
    }

    private void rebuildStaticGeometry(int w, int h) {
        float scale = edgeScale();
        float topBase = dp(14f * scale);
        float topCorner = dp(34f * scale);

        // Top snow drift
        topEdgePath.reset();
        topEdgePath.moveTo(0, 0);
        topEdgePath.lineTo(w, 0);
        topEdgePath.lineTo(w, topCorner);
        int steps = 16;
        for (int i = steps; i >= 0; i--) {
            float t = (float) i / steps;
            float x = w * t;
            float edgeFactor = (float) Math.pow(Math.abs(t - 0.5f) * 2.0f, 1.7);
            float wave = (float) (Math.sin(t * Math.PI * 5.0) * dp(4.5f * scale)
                    + Math.cos(t * Math.PI * 9.0) * dp(2.2f * scale));
            float y = topBase + (topCorner - topBase) * edgeFactor + wave;
            topEdgePath.lineTo(x, Math.max(dp(5f), y));
        }
        topEdgePath.close();

        // Subtle cool shadow just beneath top snow edge
        topEdgeShadowPath.reset();
        topEdgeShadowPath.addPath(topEdgePath, 0f, dp(3.5f * scale));

        // Soft bottom-left snow corner
        float cornerW = Math.min(w * 0.28f, dp(165f * scale));
        float cornerH = dp(42f * scale);
        bottomLeftPath.reset();
        bottomLeftPath.moveTo(0, h);
        bottomLeftPath.lineTo(0, h - cornerH);
        bottomLeftPath.cubicTo(
                cornerW * 0.35f, h - cornerH * 0.92f,
                cornerW * 0.65f, h - cornerH * 0.25f,
                cornerW, h
        );
        bottomLeftPath.close();

        // Soft bottom-right snow corner
        bottomRightPath.reset();
        bottomRightPath.moveTo(w, h);
        bottomRightPath.lineTo(w - cornerW, h);
        bottomRightPath.cubicTo(
                w - cornerW * 0.65f, h - cornerH * 0.25f,
                w - cornerW * 0.35f, h - cornerH * 0.92f,
                w, h - cornerH
        );
        bottomRightPath.close();

        edgeSnowPaint.setShader(new LinearGradient(
                0, 0, 0, topCorner + dp(12f),
                new int[]{0xF5FFFFFF, 0xE8EEF8FF, 0xD8D7EBFA},
                new float[]{0f, 0.65f, 1f},
                Shader.TileMode.CLAMP
        ));
    }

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

        // Smoothly ease density and wind so snow transitions organically
        float densityRate = dt * 0.16f;
        currentDensity += (targetDensity - currentDensity) * Math.min(1f, densityRate);
        currentWind += (targetWind - currentWind) * Math.min(1f, dt * 0.25f);
    }

    private void pickNextWeatherPhase() {
        float roll = rng.nextFloat();
        if (weatherPhase == PHASE_PAUSE) {
            // After a pause, start gently with light snow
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
            // After a flurry, calm down to light snow or a pause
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
        int desiredActive = Math.round(maxSnowflakes * currentDensity);
        int activeCount = 0;

        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (!flakeActive[i]) continue;
            activeCount++;
            float layerWindScale = flakeLayer[i] == 0 ? 0.55f : (flakeLayer[i] == 1 ? 0.85f : 1.2f);
            float sway = (float) Math.sin(elapsedSec * flakeDriftFreq[i] + flakeDriftPhase[i]) * flakeDriftAmp[i];
            flakeX[i] += (currentWind * layerWindScale + sway) * dt;
            flakeY[i] += flakeSpeedY[i] * dt;

            // Wrap horizontally
            if (flakeX[i] < -dp(12)) flakeX[i] = w + dp(10);
            else if (flakeX[i] > w + dp(12)) flakeX[i] = -dp(10);

            if (flakeY[i] > h + dp(10)) {
                flakeActive[i] = false;
                activeCount--;
            }
        }

        if (activeCount < desiredActive && currentDensity > 0.02f) {
            float spawnRate = Math.max(1.5f, desiredActive * 0.16f);
            spawnAccumulator += spawnRate * dt;
            while (spawnAccumulator >= 1.0f && activeCount < desiredActive) {
                spawnAccumulator -= 1.0f;
                if (spawnOneFlake(w)) {
                    activeCount++;
                } else {
                    break;
                }
            }
        }
    }

    private boolean spawnOneFlake(int w) {
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (flakeActive[i]) continue;
            flakeActive[i] = true;
            flakeX[i] = rng.nextFloat() * w;
            flakeY[i] = -dp(4f + rng.nextFloat() * 14f);
            float rRoll = rng.nextFloat();
            int layer = rRoll < 0.45f ? 0 : (rRoll < 0.85f ? 1 : 2);
            flakeLayer[i] = layer;
            if (layer == 0) {
                flakeRadius[i] = dp(1.4f + rng.nextFloat() * 1.1f);
                flakeSpeedY[i] = dp(18f + rng.nextFloat() * 16f);
                flakeAlpha[i] = 110 + rng.nextInt(65);
            } else if (layer == 1) {
                flakeRadius[i] = dp(2.4f + rng.nextFloat() * 1.5f);
                flakeSpeedY[i] = dp(32f + rng.nextFloat() * 22f);
                flakeAlpha[i] = 165 + rng.nextInt(60);
            } else {
                flakeRadius[i] = dp(3.8f + rng.nextFloat() * 2.0f);
                flakeSpeedY[i] = dp(48f + rng.nextFloat() * 26f);
                flakeAlpha[i] = 205 + rng.nextInt(45);
            }
            flakeDriftAmp[i] = dp(6f + rng.nextFloat() * 14f);
            flakeDriftFreq[i] = 0.6f + rng.nextFloat() * 1.1f;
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

    private void pickAndBreakIcicle() {
        if (!showIcicles) return;
        int[] candidates = new int[ICICLE_COUNT];
        int count = 0;
        for (int i = 0; i < ICICLE_COUNT; i++) {
            if (icicleState[i] == ICICLE_HANGING && icicleCurLength[i] >= icicleFullLength[i] * 0.85f) {
                candidates[count++] = i;
            }
        }
        if (count == 0) return;
        int idx = candidates[rng.nextInt(count)];
        icicleState[idx] = ICICLE_SHAKING;
        icicleStateTimer[idx] = 0.38f;
        icicleRot[idx] = 0f;
    }

    private void updateIcicles(float dt, int w, int h) {
        if (!showIcicles) return;
        if (iciclesBreak) {
            nextIcicleBreakSec -= dt;
            if (nextIcicleBreakSec <= 0f) {
                pickAndBreakIcicle();
                scheduleNextIcicleBreak();
            }
        }

        float gravity = dp(760f);
        float topY = dp(11f * edgeScale());

        for (int i = 0; i < ICICLE_COUNT; i++) {
            int st = icicleState[i];
            if (st == ICICLE_SHAKING) {
                icicleStateTimer[i] -= dt;
                if (icicleStateTimer[i] <= 0f) {
                    icicleState[i] = ICICLE_FALLING;
                    icicleFallY[i] = topY;
                    icicleFallVy[i] = dp(25f);
                    icicleRot[i] = 0f;
                    icicleRotVel[i] = (rng.nextBoolean() ? 1f : -1f) * (24f + rng.nextFloat() * 50f);
                    brokenIciclesTotal++;
                    spawnCrackShards(w * icicleXFrac[i], topY + dp(4f), 6);
                    notifyTelemetry(true);
                }
            } else if (st == ICICLE_FALLING) {
                icicleFallVy[i] += gravity * dt;
                icicleFallY[i] += icicleFallVy[i] * dt;
                icicleRot[i] += icicleRotVel[i] * dt;
                if (icicleFallY[i] > h - dp(8f)) {
                    spawnCrackShards(w * icicleXFrac[i], h - dp(10f), 8);
                    icicleState[i] = ICICLE_REGROWING;
                    icicleCurLength[i] = dp(3f);
                    icicleStateTimer[i] = 0f;
                }
            } else if (st == ICICLE_REGROWING) {
                float growRate = icicleFullLength[i] / 42f; // Regrows slowly over ~42s
                icicleCurLength[i] += growRate * dt;
                if (icicleCurLength[i] >= icicleFullLength[i]) {
                    icicleCurLength[i] = icicleFullLength[i];
                    icicleState[i] = ICICLE_HANGING;
                }
            }
        }
    }

    private void spawnCrackShards(float x, float y, int count) {
        int spawned = 0;
        for (int i = 0; i < MAX_SHARDS && spawned < count; i++) {
            if (shardActive[i]) continue;
            shardActive[i] = true;
            shardX[i] = x + (rng.nextFloat() - 0.5f) * dp(10f);
            shardY[i] = y;
            shardVx[i] = (rng.nextFloat() - 0.5f) * dp(110f);
            shardVy[i] = -dp(25f + rng.nextFloat() * 75f);
            shardSize[i] = dp(1.8f + rng.nextFloat() * 2.5f);
            shardLife[i] = 0.55f + rng.nextFloat() * 0.45f;
            spawned++;
        }
    }

    private void updateShards(float dt) {
        float gravity = dp(420f);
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

        advanceWeatherCycle(dt);
        updateSnowflakes(dt, w, h);
        updateIcicles(dt, w, h);
        updateShards(dt);

        // 1. Falling snow (behind edges/icicles)
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (!flakeActive[i]) continue;
            snowPaint.setAlpha(flakeAlpha[i]);
            canvas.drawCircle(flakeX[i], flakeY[i], flakeRadius[i], snowPaint);
        }

        // 2. Icicles hanging / shaking / falling
        if (showIcicles) {
            float topBaseY = dp(10f * edgeScale());
            for (int i = 0; i < ICICLE_COUNT; i++) {
                float x = w * icicleXFrac[i];
                float halfW = dp(icicleBaseWidth[i] * 0.5f * edgeScale());
                float len = dp(icicleCurLength[i] * edgeScale());
                int st = icicleState[i];

                if (st == ICICLE_FALLING) {
                    canvas.save();
                    canvas.translate(x, icicleFallY[i]);
                    canvas.rotate(icicleRot[i]);
                    drawSingleIcicle(canvas, 0f, 0f, halfW, len, 0.85f);
                    canvas.restore();
                } else {
                    float shakeX = (st == ICICLE_SHAKING)
                            ? (float) Math.sin(elapsedSec * 70f) * dp(2.2f)
                            : 0f;
                    float shimmer = 0.55f + 0.45f * (float) Math.sin(elapsedSec * 1.4f + icicleShimmerPhase[i]);
                    drawSingleIcicle(canvas, x + shakeX, topBaseY, halfW, len, shimmer);
                }
            }
        }

        // 3. Snowy frame edges (top drift + bottom corners)
        if (showSnowEdges) {
            canvas.drawPath(topEdgeShadowPath, edgeShadowPaint);
            canvas.drawPath(topEdgePath, edgeSnowPaint);
            canvas.drawPath(bottomLeftPath, edgeSnowPaint);
            canvas.drawPath(bottomRightPath, edgeSnowPaint);
        }

        // 4. Crack / shatter ice shards
        for (int i = 0; i < MAX_SHARDS; i++) {
            if (!shardActive[i]) continue;
            shardPaint.setAlpha(Math.max(0, Math.min(240, Math.round(shardLife[i] * 260f))));
            canvas.drawCircle(shardX[i], shardY[i], shardSize[i], shardPaint);
        }

        if (now - lastTelemetryMs > 15_000L) {
            notifyTelemetry(false);
        }
    }

    private void drawSingleIcicle(Canvas canvas, float cx, float topY, float halfW, float len, float shimmer) {
        iciclePath.reset();
        iciclePath.moveTo(cx - halfW, topY);
        iciclePath.lineTo(cx + halfW, topY);
        iciclePath.lineTo(cx + halfW * 0.35f, topY + len * 0.62f);
        iciclePath.lineTo(cx, topY + len);
        iciclePath.lineTo(cx - halfW * 0.42f, topY + len * 0.58f);
        iciclePath.close();

        iciclePaint.setColor(0xB8DDF3FF);
        canvas.drawPath(iciclePath, iciclePaint);

        icicleHighlightPaint.setStrokeWidth(Math.max(1.2f, halfW * 0.28f));
        icicleHighlightPaint.setAlpha(Math.round(120 + shimmer * 115));
        canvas.drawLine(
                cx - halfW * 0.25f, topY + len * 0.08f,
                cx - halfW * 0.08f, topY + len * 0.72f,
                icicleHighlightPaint
        );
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
        switch (weatherPhase) {
            case PHASE_PAUSE: phaseName = "PAUSE"; break;
            case PHASE_MEDIUM: phaseName = "MEDIUM"; break;
            case PHASE_FLURRY: phaseName = "FLURRY"; break;
            default: phaseName = "LIGHT"; break;
        }
        telemetryListener.onStateChanged(phaseName, active, brokenIciclesTotal);
    }
}
