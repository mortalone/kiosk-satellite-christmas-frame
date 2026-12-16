// SPDX-License-Identifier: MIT
package me.jxl.kiosk.plugins.christmasframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Photorealistic winter & Christmas frame overlay for large portrait/landscape screens.
 * Pre-bakes high-detail offscreen bitmaps (3D shaded snow drifts, crystalline frost vignette,
 * rippled translucent 3D icicle sprites with internal bubbles & specular highlights, and
 * multi-layer bokeh/crystal snowflake sprites) once on size/config change so runtime
 * animation stays silky-smooth on Raspberry Pi 4 with minimal CPU overhead.
 */
public final class ChristmasFrameView extends View {
    public interface TelemetryListener {
        void onStateChanged(String phase, int activeFlakes, int brokenCount);
    }

    private static final int MAX_FLAKES_CAP = 180;
    private static final int MAX_SHARDS = 48;
    private static final int ICICLE_COUNT = 20;
    private static final int SPARKLE_COUNT = 28;
    private static final int FLAKE_SPRITE_COUNT = 8; // 0-1 distant soft, 2-3 mid organic, 4-5 crystal, 6-7 foreground bokeh

    private static final int PHASE_PAUSE = 0;
    private static final int PHASE_LIGHT = 1;
    private static final int PHASE_MEDIUM = 2;
    private static final int PHASE_FLURRY = 3;

    private static final int ICICLE_HANGING = 0;
    private static final int ICICLE_SHAKING = 1;
    private static final int ICICLE_FALLING = 2;
    private static final int ICICLE_REGROWING = 3;

    private final Random rng = new Random();
    private final TelemetryListener telemetryListener;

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

    // Baked photorealistic bitmaps
    private Bitmap topSnowBitmap;
    private Bitmap bottomSnowBitmap;
    private Bitmap frostCornerBitmap;
    private final Bitmap[] icicleSprites = new Bitmap[ICICLE_COUNT];
    private final Bitmap[] flakeSprites = new Bitmap[FLAKE_SPRITE_COUNT];
    private int topSnowHeightPx = 0;
    private int bottomSnowHeightPx = 0;

    // Top snow contour height at each icicle anchor so icicles hang organically from the drift
    private final float[] icicleAnchorY = new float[ICICLE_COUNT];
    private final float[] icicleXFrac = new float[ICICLE_COUNT];
    private final float[] icicleBaseWidthDp = new float[ICICLE_COUNT];
    private final float[] icicleFullLengthDp = new float[ICICLE_COUNT];
    private final float[] icicleGrowth = new float[ICICLE_COUNT]; // 0..1
    private final int[] icicleState = new int[ICICLE_COUNT];
    private final float[] icicleFallY = new float[ICICLE_COUNT];
    private final float[] icicleFallVy = new float[ICICLE_COUNT];
    private final float[] icicleRot = new float[ICICLE_COUNT];
    private final float[] icicleRotVel = new float[ICICLE_COUNT];
    private final float[] icicleStateTimer = new float[ICICLE_COUNT];
    private final float[] icicleShimmerPhase = new float[ICICLE_COUNT];

    // Subtle glinting ice sparkles on the snow drifts
    private final float[] sparkleX = new float[SPARKLE_COUNT];
    private final float[] sparkleY = new float[SPARKLE_COUNT];
    private final float[] sparklePhase = new float[SPARKLE_COUNT];
    private final float[] sparkleSpeed = new float[SPARKLE_COUNT];
    private final float[] sparkleRadius = new float[SPARKLE_COUNT];

    // Snowflakes (flat arrays, zero per-frame allocations)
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

    // Angular crystal shatter shards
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
    private float phaseRemainingSec = 42f;
    private float currentDensity = 0.35f;
    private float targetDensity = 0.40f;
    private float currentWind = 6f;
    private float targetWind = 9f;
    private float nextIcicleBreakSec = 24f;
    private float spawnAccumulator = 0f;
    private int brokenIciclesTotal = 0;

    private long lastFrameMs = 0L;
    private long lastTelemetryMs = 0L;
    private float elapsedSec = 0f;
    private int cachedW = 0;
    private int cachedH = 0;

    // Reusable runtime draw helpers
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint sparklePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shardEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shardPath = new Path();
    private final Matrix drawMatrix = new Matrix();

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

        sparklePaint.setStyle(Paint.Style.STROKE);
        sparklePaint.setStrokeCap(Paint.Cap.ROUND);
        sparklePaint.setColor(Color.WHITE);

        shardPaint.setStyle(Paint.Style.FILL);
        shardPaint.setColor(0xD8E8F8FF);
        shardEdgePaint.setStyle(Paint.Style.STROKE);
        shardEdgePaint.setColor(0xEEFFFFFF);
        shardEdgePaint.setStrokeWidth(1.2f);

        initIcicleParams();
        bakeFlakeSprites();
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
            rebuildBakedAssets(cachedW, cachedH);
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

    public void destroyBitmaps() {
        stopAnimation();
        recycleQuietly(topSnowBitmap); topSnowBitmap = null;
        recycleQuietly(bottomSnowBitmap); bottomSnowBitmap = null;
        recycleQuietly(frostCornerBitmap); frostCornerBitmap = null;
        for (int i = 0; i < ICICLE_COUNT; i++) {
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
        pickAndBreakIcicle();
    }

    public void triggerSnowFlurryNow() {
        weatherPhase = PHASE_FLURRY;
        phaseRemainingSec = 24f;
        targetDensity = 1.0f;
        targetWind = (rng.nextBoolean() ? 1f : -1f) * (24f + rng.nextFloat() * 14f);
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

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && h > 0 && (w != cachedW || h != cachedH)) {
            cachedW = w;
            cachedH = h;
            rebuildBakedAssets(w, h);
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

    // --- Deterministic smooth 1D noise for organic snow & icicle contours ---

    private static float hash1(int n) {
        int x = (n << 13) ^ n;
        return 1.0f - ((x * (x * x * 15731 + 789221) + 1376312589) & 0x7fffffff) / 1073741824.0f;
    }

    private static float valueNoise1D(float x, int seed) {
        int i = (int) Math.floor(x);
        float f = x - i;
        float u = f * f * (3f - 2f * f);
        float a = hash1(i + seed * 101);
        float b = hash1(i + 1 + seed * 101);
        return a + (b - a) * u;
    }

    private static float fbm1D(float x, int seed) {
        float sum = 0f;
        float amp = 0.55f;
        float freq = 1f;
        for (int o = 0; o < 4; o++) {
            sum += valueNoise1D(x * freq, seed + o * 37) * amp;
            freq *= 2.07f;
            amp *= 0.48f;
        }
        return sum;
    }

    private void initIcicleParams() {
        // Group icicles naturally in organic clusters with varying lengths & widths
        for (int i = 0; i < ICICLE_COUNT; i++) {
            float jitter = (rng.nextFloat() - 0.5f) * 0.65f;
            float baseFrac = (i + 0.5f + jitter) / ICICLE_COUNT;
            icicleXFrac[i] = Math.max(0.025f, Math.min(0.975f, baseFrac));

            float edgeBias = (float) Math.pow(Math.abs(icicleXFrac[i] - 0.5f) * 2.0f, 1.15);
            boolean hero = (i % 4 == 0) || (edgeBias > 0.72f);
            float baseLen = hero ? (44f + rng.nextFloat() * 44f) : (18f + rng.nextFloat() * 28f);
            icicleFullLengthDp[i] = baseLen * (0.72f + 0.52f * edgeBias);
            icicleBaseWidthDp[i] = Math.max(6.5f, icicleFullLengthDp[i] * (0.16f + rng.nextFloat() * 0.08f));
            icicleGrowth[i] = 1.0f;
            icicleState[i] = ICICLE_HANGING;
            icicleShimmerPhase[i] = rng.nextFloat() * 6.28f;
        }
    }

    // --- Photorealistic Offscreen Bitmap Baking ---

    private void rebuildBakedAssets(int w, int h) {
        recycleQuietly(topSnowBitmap);
        recycleQuietly(bottomSnowBitmap);
        recycleQuietly(frostCornerBitmap);

        float scale = edgeScale();
        bakeTopSnowDrift(w, scale);
        bakeBottomSnowCorners(w, scale);
        bakeFrostVignette(w, h, scale);
        bakeAllIcicleSprites(scale);
        initSparkles(w, h, scale);
    }

    private float sampleTopDriftY(float t, float scale) {
        float edgeFactor = (float) Math.pow(Math.abs(t - 0.5f) * 2.0f, 1.85);
        float base = dp(12f * scale);
        float cornerExtra = dp(34f * scale) * edgeFactor;
        float organic = fbm1D(t * 7.5f, 11) * dp(9.5f * scale)
                + fbm1D(t * 19.0f, 43) * dp(3.0f * scale);
        return Math.max(dp(4f), base + cornerExtra + organic);
    }

    private void bakeTopSnowDrift(int w, float scale) {
        int bmpH = Math.max(64, Math.round(dp(86f * scale)));
        topSnowHeightPx = bmpH;
        Bitmap bmp = Bitmap.createBitmap(w, bmpH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        // Compute contour points
        int steps = Math.max(80, w / 8);
        Path mainPath = new Path();
        Path shadowPath = new Path();
        Path rimHighlightPath = new Path();

        mainPath.moveTo(0, 0);
        mainPath.lineTo(w, 0);
        shadowPath.moveTo(0, 0);
        shadowPath.lineTo(w, 0);

        float[] ys = new float[steps + 1];
        for (int i = 0; i <= steps; i++) {
            float t = (float) i / steps;
            ys[i] = sampleTopDriftY(t, scale);
        }

        // Update icicle anchor Y positions so icicles emerge seamlessly from the underside of the snow drift
        for (int i = 0; i < ICICLE_COUNT; i++) {
            icicleAnchorY[i] = sampleTopDriftY(icicleXFrac[i], scale) - dp(4f * scale);
        }

        for (int i = steps; i >= 0; i--) {
            float x = (float) i / steps * w;
            mainPath.lineTo(x, ys[i]);
            shadowPath.lineTo(x, ys[i] + dp(5.5f * scale));
        }
        mainPath.close();
        shadowPath.close();

        // 1. Soft cast shadow onto the photo underneath
        Paint dropShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        dropShadow.setStyle(Paint.Style.FILL);
        dropShadow.setColor(0x5212263A);
        dropShadow.setMaskFilter(new BlurMaskFilter(dp(9f * scale), BlurMaskFilter.Blur.NORMAL));
        c.drawPath(shadowPath, dropShadow);

        // 2. Main snow body with rich 3D subsurface scattering gradient (bright sunlit top -> cool blue underside)
        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setStyle(Paint.Style.FILL);
        bodyPaint.setShader(new LinearGradient(
                0, 0, 0, dp(52f * scale),
                new int[]{0xFCFFFFFF, 0xF8F2F8FF, 0xEED8EAFA, 0xE2B2CFE8},
                new float[]{0f, 0.42f, 0.78f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        c.drawPath(mainPath, bodyPaint);

        // 3. Soft internal snow pillow mounds (secondary layer for sculpted 3D volume)
        c.save();
        c.clipPath(mainPath);
        Paint moundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(1337);
        for (int i = 0; i < 24; i++) {
            float mx = r.nextFloat() * w;
            float my = dp(2f + r.nextFloat() * 14f * scale);
            float rad = dp(18f + r.nextFloat() * 34f * scale);
            moundPaint.setShader(new RadialGradient(
                    mx, my, rad,
                    new int[]{0x58FFFFFF, 0x18E4F1FC, 0x00FFFFFF},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            ));
            c.drawCircle(mx, my, rad, moundPaint);
        }

        // 4. Fine granular snow-crystal texture (micro-grains so large screens look tactile, not plastic)
        Paint grainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int grains = Math.min(900, w);
        for (int i = 0; i < grains; i++) {
            float gx = r.nextFloat() * w;
            float t = gx / w;
            float maxY = sampleTopDriftY(t, scale);
            float gy = r.nextFloat() * maxY;
            boolean bright = r.nextFloat() > 0.35f;
            grainPaint.setColor(bright ? 0x55FFFFFF : 0x26799AB8);
            c.drawCircle(gx, gy, dp(0.7f + r.nextFloat() * 1.1f), grainPaint);
        }

        // 5. Crisp translucent rim along the underside of the drift
        for (int i = 0; i <= steps; i++) {
            float x = (float) i / steps * w;
            if (i == 0) rimHighlightPath.moveTo(x, ys[i] - dp(1.4f));
            else rimHighlightPath.lineTo(x, ys[i] - dp(1.4f));
        }
        Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(2.4f));
        rimPaint.setColor(0x5588B0D4);
        rimPaint.setMaskFilter(new BlurMaskFilter(dp(2.0f), BlurMaskFilter.Blur.NORMAL));
        c.drawPath(rimHighlightPath, rimPaint);
        c.restore();

        topSnowBitmap = bmp;
    }

    private void bakeBottomSnowCorners(int w, float scale) {
        int bmpH = Math.max(64, Math.round(dp(84f * scale)));
        bottomSnowHeightPx = bmpH;
        Bitmap bmp = Bitmap.createBitmap(w, bmpH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float cornerW = Math.min(w * 0.34f, dp(220f * scale));
        float cornerH = dp(48f * scale);

        Path leftDrift = buildBottomCornerPath(0, bmpH, cornerW, cornerH, true, scale);
        Path rightDrift = buildBottomCornerPath(w, bmpH, cornerW, cornerH, false, scale);

        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(0x4012263A);
        shadowPaint.setMaskFilter(new BlurMaskFilter(dp(8f * scale), BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(0, -dp(3f * scale));
        c.drawPath(leftDrift, shadowPaint);
        c.drawPath(rightDrift, shadowPaint);
        c.restore();

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setShader(new LinearGradient(
                0, bmpH - cornerH, 0, bmpH,
                new int[]{0xF8FFFFFF, 0xF0EBF5FF, 0xE2C4DCF0},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        c.drawPath(leftDrift, bodyPaint);
        c.drawPath(rightDrift, bodyPaint);

        // Add snow micro-grains inside bottom corners
        c.save();
        Path both = new Path(leftDrift);
        both.addPath(rightDrift);
        c.clipPath(both);
        Paint grainPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Random r = new Random(7331);
        for (int i = 0; i < 420; i++) {
            boolean left = r.nextBoolean();
            float gx = left ? r.nextFloat() * cornerW : w - r.nextFloat() * cornerW;
            float gy = bmpH - r.nextFloat() * cornerH;
            grainPaint.setColor(r.nextBoolean() ? 0x50FFFFFF : 0x24799AB8);
            c.drawCircle(gx, gy, dp(0.8f + r.nextFloat() * 1.1f), grainPaint);
        }
        c.restore();

        bottomSnowBitmap = bmp;
    }

    private Path buildBottomCornerPath(float anchorX, int bmpH, float cornerW, float cornerH, boolean left, float scale) {
        Path p = new Path();
        int steps = 36;
        if (left) {
            p.moveTo(0, bmpH);
            for (int i = 0; i <= steps; i++) {
                float t = (float) i / steps; // 0 at left edge, 1 at inner fade-out
                float x = cornerW * t;
                float profile = (float) Math.pow(1f - t, 1.65);
                float bump = fbm1D(t * 5.0f, 29) * dp(6.5f * scale) * (1f - t);
                float y = bmpH - Math.max(0f, cornerH * profile + bump);
                p.lineTo(x, y);
            }
            p.lineTo(cornerW, bmpH);
            p.close();
        } else {
            p.moveTo(anchorX, bmpH);
            for (int i = 0; i <= steps; i++) {
                float t = (float) i / steps;
                float x = anchorX - cornerW * t;
                float profile = (float) Math.pow(1f - t, 1.65);
                float bump = fbm1D(t * 5.0f, 67) * dp(6.5f * scale) * (1f - t);
                float y = bmpH - Math.max(0f, cornerH * profile + bump);
                p.lineTo(x, y);
            }
            p.lineTo(anchorX - cornerW, bmpH);
            p.close();
        }
        return p;
    }

    private void bakeFrostVignette(int w, int h, float scale) {
        // Quarter-resolution frosted glass corner vignette (super light on RAM, naturally soft when upscaled)
        int fw = Math.max(120, w / 4);
        int fh = Math.max(120, h / 4);
        Bitmap bmp = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float rad = Math.min(fw, fh) * 0.44f * Math.min(1.2f, scale);
        Paint cornerFrost = new Paint(Paint.ANTI_ALIAS_FLAG);
        float[][] corners = new float[][]{{0, 0}, {fw, 0}, {0, fh}, {fw, fh}};
        for (float[] pt : corners) {
            cornerFrost.setShader(new RadialGradient(
                    pt[0], pt[1], rad,
                    new int[]{0x42DCEEFF, 0x1CC8E2F8, 0x00C8E2F8},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP
            ));
            c.drawCircle(pt[0], pt[1], rad, cornerFrost);
        }

        // Delicate crystalline fern-like frost tendrils radiating softly from each corner
        Paint crystalPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        crystalPaint.setStyle(Paint.Style.STROKE);
        crystalPaint.setStrokeCap(Paint.Cap.ROUND);
        Random r = new Random(90210);
        for (int ci = 0; ci < 4; ci++) {
            float cx = corners[ci][0];
            float cy = corners[ci][1];
            float baseAngle = (ci == 0) ? 0.78f : (ci == 1) ? 2.35f : (ci == 2) ? -0.78f : -2.35f;
            for (int b = 0; b < 9; b++) {
                float angle = baseAngle + (r.nextFloat() - 0.5f) * 1.15f;
                float len = rad * (0.28f + r.nextFloat() * 0.52f);
                drawFrostBranch(c, crystalPaint, r, cx, cy, angle, len, 2);
            }
        }

        frostCornerBitmap = bmp;
    }

    private void drawFrostBranch(Canvas c, Paint p, Random r, float x, float y, float angle, float len, int depth) {
        if (depth <= 0 || len < 4f) return;
        float nx = x + (float) Math.cos(angle) * len;
        float ny = y + (float) Math.sin(angle) * len;
        p.setColor(depth == 2 ? 0x2EEAF6FF : 0x20D8EEFF);
        p.setStrokeWidth(depth == 2 ? 1.1f : 0.7f);
        c.drawLine(x, y, nx, ny, p);
        int sub = 3;
        for (int i = 1; i <= sub; i++) {
            float frac = i / (float) (sub + 1);
            float sx = x + (nx - x) * frac;
            float sy = y + (ny - y) * frac;
            float side = (i % 2 == 0) ? 1f : -1f;
            drawFrostBranch(c, p, r, sx, sy, angle + side * (0.55f + r.nextFloat() * 0.35f), len * 0.42f, depth - 1);
        }
    }

    private void bakeAllIcicleSprites(float scale) {
        for (int i = 0; i < ICICLE_COUNT; i++) {
            recycleQuietly(icicleSprites[i]);
            icicleSprites[i] = bakeSinglePhotorealisticIcicle(
                    dp(icicleBaseWidthDp[i] * scale),
                    dp(icicleFullLengthDp[i] * scale),
                    i * 97 + 19
            );
        }
    }

    /**
     * Renders a single high-detail 3D glass-like icicle with organic horizontal growth ripples,
     * Fresnel edge contrast, translucent cyan-white core, trapped micro air bubbles,
     * dual specular light reflections, and a glistening melted water droplet at the tip.
     */
    private Bitmap bakeSinglePhotorealisticIcicle(float widthPx, float lengthPx, int seed) {
        float padX = Math.max(6f, widthPx * 0.45f);
        float padBottom = Math.max(8f, widthPx * 0.5f);
        int bmpW = Math.max(16, Math.round(widthPx + padX * 2f));
        int bmpH = Math.max(24, Math.round(lengthPx + padBottom));
        Bitmap bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float cx = bmpW * 0.5f;
        float halfW = widthPx * 0.5f;
        int segs = 22;

        // Build organic rippled icicle silhouette (left edge down to rounded tip, then right edge back up)
        Path body = new Path();
        float[] leftX = new float[segs + 1];
        float[] rightX = new float[segs + 1];
        float[] segY = new float[segs + 1];
        for (int s = 0; s <= segs; s++) {
            float t = (float) s / segs; // 0 = top base, 1 = tip
            segY[s] = t * lengthPx;
            // Taper smoothly with realistic bulbous top & natural drip ripples along length
            float taper = (float) Math.pow(1f - t, 0.88);
            float ripple = 1.0f + (float) Math.sin(t * Math.PI * 5.5 + seed) * 0.12f * (1f - t * 0.5f)
                    + valueNoise1D(t * 8f, seed) * 0.10f;
            float wAtT = Math.max(1.2f, halfW * taper * ripple);
            float bend = (float) Math.sin(t * Math.PI * 1.4 + seed) * halfW * 0.08f;
            leftX[s] = cx - wAtT + bend;
            rightX[s] = cx + wAtT + bend;
        }

        body.moveTo(leftX[0], 0f);
        for (int s = 1; s <= segs; s++) {
            body.lineTo(leftX[s], segY[s]);
        }
        // Soft rounded tip
        body.quadTo(cx, lengthPx + Math.min(4f, halfW * 0.45f), rightX[segs], segY[segs]);
        for (int s = segs - 1; s >= 0; s--) {
            body.lineTo(rightX[s], segY[s]);
        }
        body.close();

        // 1. Subtle soft drop shadow so the icicle pops cleanly off both bright and dark photos
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(0x460D2034);
        shadow.setMaskFilter(new BlurMaskFilter(Math.max(2f, widthPx * 0.18f), BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(1.5f, 2f);
        c.drawPath(body, shadow);
        c.restore();

        // 2. Translucent crystalline body gradient (left-to-right optical refraction)
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setStyle(Paint.Style.FILL);
        fill.setShader(new LinearGradient(
                cx - halfW, 0, cx + halfW, 0,
                new int[]{0xD0C8E6FA, 0xEAEEF9FF, 0x88A8D4F0, 0xC479A8CC},
                new float[]{0f, 0.28f, 0.65f, 1.0f},
                Shader.TileMode.CLAMP
        ));
        c.drawPath(body, fill);

        // 3. Vertical frostiness gradient (opaque snowy-white near frozen top, crystal clear near tip)
        Paint topFrost = new Paint(Paint.ANTI_ALIAS_FLAG);
        topFrost.setShader(new LinearGradient(
                0, 0, 0, lengthPx,
                new int[]{0xD8FFFFFF, 0x48E8F6FF, 0x00FFFFFF},
                new float[]{0f, 0.34f, 0.85f},
                Shader.TileMode.CLAMP
        ));
        c.drawPath(body, topFrost);

        // 4. Trapped microscopic air bubbles & subtle internal fracture lines inside the ice
        c.save();
        c.clipPath(body);
        Random r = new Random(seed * 31L);
        Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int bubbleCount = Math.max(4, Math.round(lengthPx / 12f));
        for (int b = 0; b < bubbleCount; b++) {
            float bt = 0.08f + r.nextFloat() * 0.68f;
            float by = bt * lengthPx;
            float bx = cx + (r.nextFloat() - 0.5f) * halfW * (1f - bt) * 0.9f;
            float br = Math.max(0.8f, widthPx * (0.04f + r.nextFloat() * 0.05f));
            bubblePaint.setColor(0x78FFFFFF);
            c.drawOval(bx - br * 0.65f, by - br * 1.4f, bx + br * 0.65f, by + br * 1.4f, bubblePaint);
        }

        // 5. Primary razor-sharp specular light streak along left curved surface
        Path highlightL = new Path();
        for (int s = 0; s <= segs - 2; s++) {
            float t = (float) s / segs;
            float hx = leftX[s] + (rightX[s] - leftX[s]) * 0.24f;
            if (s == 0) highlightL.moveTo(hx, segY[s]);
            else highlightL.lineTo(hx, segY[s]);
        }
        Paint specL = new Paint(Paint.ANTI_ALIAS_FLAG);
        specL.setStyle(Paint.Style.STROKE);
        specL.setStrokeCap(Paint.Cap.ROUND);
        specL.setStrokeWidth(Math.max(1.2f, widthPx * 0.13f));
        specL.setShader(new LinearGradient(
                0, 0, 0, lengthPx * 0.9f,
                new int[]{0xE8FFFFFF, 0xAAFFFFFF, 0x20FFFFFF},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        c.drawPath(highlightL, specL);

        // 6. Secondary rim light on the right edge (internal reflection)
        Path highlightR = new Path();
        for (int s = 2; s <= segs - 1; s++) {
            float hx = rightX[s] - (rightX[s] - leftX[s]) * 0.14f;
            if (s == 2) highlightR.moveTo(hx, segY[s]);
            else highlightR.lineTo(hx, segY[s]);
        }
        Paint specR = new Paint(Paint.ANTI_ALIAS_FLAG);
        specR.setStyle(Paint.Style.STROKE);
        specR.setStrokeWidth(Math.max(0.9f, widthPx * 0.06f));
        specR.setColor(0x66FFFFFF);
        c.drawPath(highlightR, specR);
        c.restore();

        // 7. Delicate dark-ice Fresnel outline so icicle edges read cleanly against bright sky/snow photos
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(0.8f, dp(0.75f)));
        rim.setColor(0x685A84A8);
        c.drawPath(body, rim);

        // 8. Bright specular glint right at the melting tip
        Paint tipGlint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float glintR = Math.max(1.8f, widthPx * 0.16f);
        tipGlint.setShader(new RadialGradient(
                cx, lengthPx - glintR * 0.4f, glintR * 1.4f,
                new int[]{0xE6FFFFFF, 0x44DCF2FF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        c.drawCircle(cx, lengthPx - glintR * 0.4f, glintR * 1.4f, tipGlint);

        return bmp;
    }

    private void bakeFlakeSprites() {
        // 0-1: Soft distant snow dots (radial blur, never hard circles)
        flakeSprites[0] = bakeSoftBokehFlake(18, 0.55f, 0xF0FFFFFF);
        flakeSprites[1] = bakeSoftBokehFlake(22, 0.48f, 0xE8EAF6FF);
        // 2-3: Organic soft snow clumps
        flakeSprites[2] = bakeOrganicSnowClump(28, 101);
        flakeSprites[3] = bakeOrganicSnowClump(32, 202);
        // 4-5: Delicate 6-pointed crystalline snowflakes
        flakeSprites[4] = bakeCrystalSnowflake(36, 303);
        flakeSprites[5] = bakeCrystalSnowflake(42, 404);
        // 6-7: Large cinematic out-of-focus foreground bokeh flakes
        flakeSprites[6] = bakeSoftBokehFlake(54, 0.30f, 0xC8FFFFFF);
        flakeSprites[7] = bakeSoftBokehFlake(68, 0.24f, 0xB8F0F8FF);
    }

    private Bitmap bakeSoftBokehFlake(int size, float coreFrac, int color) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float r = size * 0.5f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int mid = (color & 0x00FFFFFF) | 0x66000000;
        p.setShader(new RadialGradient(
                r, r, r,
                new int[]{color, mid, 0x00FFFFFF},
                new float[]{0f, coreFrac, 1f},
                Shader.TileMode.CLAMP
        ));
        c.drawCircle(r, r, r, p);
        return bmp;
    }

    private Bitmap bakeOrganicSnowClump(int size, int seed) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float r = size * 0.5f;
        Random rand = new Random(seed);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (int i = 0; i < 4; i++) {
            float ox = r + (rand.nextFloat() - 0.5f) * size * 0.22f;
            float oy = r + (rand.nextFloat() - 0.5f) * size * 0.22f;
            float rad = size * (0.24f + rand.nextFloat() * 0.14f);
            p.setShader(new RadialGradient(
                    ox, oy, rad,
                    new int[]{0xEAFFFFFF, 0x70E8F4FF, 0x00FFFFFF},
                    new float[]{0f, 0.58f, 1f},
                    Shader.TileMode.CLAMP
            ));
            c.drawCircle(ox, oy, rad, p);
        }
        return bmp;
    }

    private Bitmap bakeCrystalSnowflake(int size, int seed) {
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        float cx = size * 0.5f;
        float cy = size * 0.5f;
        float armLen = size * 0.40f;

        // Soft glowing halo behind crystal
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setShader(new RadialGradient(
                cx, cy, armLen * 1.1f,
                new int[]{0x58FFFFFF, 0x18E4F4FF, 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        c.drawCircle(cx, cy, armLen * 1.1f, halo);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(0xEEFFFFFF);

        float branch1Pos = (seed % 2 == 0) ? 0.48f : 0.42f;
        float branch2Pos = (seed % 2 == 0) ? 0.76f : 0.72f;
        for (int i = 0; i < 6; i++) {
            c.save();
            c.rotate(i * 60f, cx, cy);
            p.setStrokeWidth(Math.max(1.2f, size * 0.045f));
            c.drawLine(cx, cy, cx, cy - armLen, p);

            p.setStrokeWidth(Math.max(0.9f, size * 0.032f));
            float y1 = cy - armLen * branch1Pos;
            float b1 = armLen * 0.28f;
            c.drawLine(cx, y1, cx - b1 * 0.72f, y1 - b1 * 0.68f, p);
            c.drawLine(cx, y1, cx + b1 * 0.72f, y1 - b1 * 0.68f, p);

            float y2 = cy - armLen * branch2Pos;
            float b2 = armLen * 0.20f;
            c.drawLine(cx, y2, cx - b2 * 0.72f, y2 - b2 * 0.68f, p);
            c.drawLine(cx, y2, cx + b2 * 0.72f, y2 - b2 * 0.68f, p);
            c.restore();
        }
        return bmp;
    }

    private void initSparkles(int w, int h, float scale) {
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            boolean top = i < SPARKLE_COUNT - 8;
            if (top) {
                float t = 0.02f + rng.nextFloat() * 0.96f;
                sparkleX[i] = w * t;
                sparkleY[i] = Math.max(dp(2f), sampleTopDriftY(t, scale) * (0.25f + rng.nextFloat() * 0.65f));
            } else {
                boolean left = (i % 2 == 0);
                float cw = Math.min(w * 0.30f, dp(190f * scale));
                sparkleX[i] = left ? rng.nextFloat() * cw * 0.75f : w - rng.nextFloat() * cw * 0.75f;
                sparkleY[i] = h - dp(4f + rng.nextFloat() * 24f * scale);
            }
            sparklePhase[i] = rng.nextFloat() * 6.28f;
            sparkleSpeed[i] = 0.45f + rng.nextFloat() * 0.95f;
            sparkleRadius[i] = dp(2.2f + rng.nextFloat() * 2.6f);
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
        currentWind += (targetWind - currentWind) * Math.min(1f, dt * 0.25f);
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

            if (flakeX[i] < -dp(36)) flakeX[i] = w + dp(30);
            else if (flakeX[i] > w + dp(36)) flakeX[i] = -dp(30);

            if (flakeY[i] > h + dp(36)) {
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
            flakeY[i] = -dp(10f + rng.nextFloat() * 24f);
            flakeRot[i] = rng.nextFloat() * 360f;

            float roll = rng.nextFloat();
            if (roll < 0.42f) {
                // Layer 0: Distant tiny soft flakes
                flakeLayer[i] = 0;
                flakeSpriteIdx[i] = rng.nextInt(2); // 0 or 1
                flakeScale[i] = (0.35f + rng.nextFloat() * 0.30f) * dp(1f) * 0.55f;
                flakeSpeedY[i] = dp(18f + rng.nextFloat() * 14f);
                flakeAlpha[i] = 105 + rng.nextInt(70);
                flakeRotVel[i] = 0f;
            } else if (roll < 0.76f) {
                // Layer 1: Midground organic snow clumps
                flakeLayer[i] = 1;
                flakeSpriteIdx[i] = 2 + rng.nextInt(2); // 2 or 3
                flakeScale[i] = (0.42f + rng.nextFloat() * 0.35f) * dp(1f) * 0.55f;
                flakeSpeedY[i] = dp(30f + rng.nextFloat() * 20f);
                flakeAlpha[i] = 165 + rng.nextInt(65);
                flakeRotVel[i] = (rng.nextFloat() - 0.5f) * 35f;
            } else if (roll < 0.92f) {
                // Layer 2: Crisp rotating 6-pointed crystal snowflakes
                flakeLayer[i] = 2;
                flakeSpriteIdx[i] = 4 + rng.nextInt(2); // 4 or 5
                flakeScale[i] = (0.48f + rng.nextFloat() * 0.38f) * dp(1f) * 0.55f;
                flakeSpeedY[i] = dp(38f + rng.nextFloat() * 24f);
                flakeAlpha[i] = 185 + rng.nextInt(60);
                flakeRotVel[i] = (rng.nextBoolean() ? 1f : -1f) * (18f + rng.nextFloat() * 38f);
            } else {
                // Layer 3: Large soft out-of-focus foreground bokeh flakes
                flakeLayer[i] = 3;
                flakeSpriteIdx[i] = 6 + rng.nextInt(2); // 6 or 7
                flakeScale[i] = (0.55f + rng.nextFloat() * 0.45f) * dp(1f) * 0.55f;
                flakeSpeedY[i] = dp(52f + rng.nextFloat() * 30f);
                flakeAlpha[i] = 115 + rng.nextInt(65);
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

    private void pickAndBreakIcicle() {
        if (!showIcicles) return;
        int[] candidates = new int[ICICLE_COUNT];
        int count = 0;
        for (int i = 0; i < ICICLE_COUNT; i++) {
            if (icicleState[i] == ICICLE_HANGING && icicleGrowth[i] >= 0.90f) {
                candidates[count++] = i;
            }
        }
        if (count == 0) return;
        int idx = candidates[rng.nextInt(count)];
        icicleState[idx] = ICICLE_SHAKING;
        icicleStateTimer[idx] = 0.42f;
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

        float gravity = dp(820f);
        for (int i = 0; i < ICICLE_COUNT; i++) {
            int st = icicleState[i];
            if (st == ICICLE_SHAKING) {
                icicleStateTimer[i] -= dt;
                if (icicleStateTimer[i] <= 0f) {
                    icicleState[i] = ICICLE_FALLING;
                    icicleFallY[i] = icicleAnchorY[i];
                    icicleFallVy[i] = dp(20f);
                    icicleRot[i] = 0f;
                    icicleRotVel[i] = (rng.nextBoolean() ? 1f : -1f) * (20f + rng.nextFloat() * 48f);
                    brokenIciclesTotal++;
                    spawnCrackShards(w * icicleXFrac[i], icicleAnchorY[i] + dp(5f), 9);
                    notifyTelemetry(true);
                }
            } else if (st == ICICLE_FALLING) {
                icicleFallVy[i] += gravity * dt;
                icicleFallY[i] += icicleFallVy[i] * dt;
                icicleRot[i] += icicleRotVel[i] * dt;
                if (icicleFallY[i] > h - dp(10f)) {
                    spawnCrackShards(w * icicleXFrac[i], h - dp(12f), 14);
                    icicleState[i] = ICICLE_REGROWING;
                    icicleGrowth[i] = 0.08f;
                }
            } else if (st == ICICLE_REGROWING) {
                icicleGrowth[i] += dt / 48f; // Regrows naturally over ~48 seconds
                if (icicleGrowth[i] >= 1.0f) {
                    icicleGrowth[i] = 1.0f;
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
            shardX[i] = x + (rng.nextFloat() - 0.5f) * dp(12f);
            shardY[i] = y;
            shardVx[i] = (rng.nextFloat() - 0.5f) * dp(145f);
            shardVy[i] = -dp(35f + rng.nextFloat() * 95f);
            shardSize[i] = dp(2.2f + rng.nextFloat() * 3.8f);
            shardRot[i] = rng.nextFloat() * 360f;
            shardRotVel[i] = (rng.nextFloat() - 0.5f) * 420f;
            shardLife[i] = 0.55f + rng.nextFloat() * 0.55f;
            spawned++;
        }
    }

    private void updateShards(float dt) {
        float gravity = dp(480f);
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

        advanceWeatherCycle(dt);
        updateSnowflakes(dt, w, h);
        updateIcicles(dt, w, h);
        updateShards(dt);

        // 1. Subtle crystalline frost vignette in corners
        if (showSnowEdges && frostCornerBitmap != null && !frostCornerBitmap.isRecycled()) {
            bitmapPaint.setAlpha(235);
            drawMatrix.reset();
            drawMatrix.setScale((float) w / frostCornerBitmap.getWidth(), (float) h / frostCornerBitmap.getHeight());
            canvas.drawBitmap(frostCornerBitmap, drawMatrix, bitmapPaint);
        }

        // 2. Background & midground snowflakes (layers 0, 1, 2)
        drawFlakeLayers(canvas, 0, 2);

        // 3. Photorealistic 3D icicles hanging beneath top snow drift
        if (showIcicles) {
            for (int i = 0; i < ICICLE_COUNT; i++) {
                Bitmap sprite = icicleSprites[i];
                if (sprite == null || sprite.isRecycled()) continue;

                float x = w * icicleXFrac[i];
                int st = icicleState[i];
                float halfW = sprite.getWidth() * 0.5f;

                bitmapPaint.setAlpha(245);
                if (st == ICICLE_FALLING) {
                    canvas.save();
                    canvas.translate(x, icicleFallY[i]);
                    canvas.rotate(icicleRot[i]);
                    canvas.drawBitmap(sprite, -halfW, 0f, bitmapPaint);
                    canvas.restore();
                } else {
                    float shakeX = (st == ICICLE_SHAKING)
                            ? (float) Math.sin(elapsedSec * 75f) * dp(2.4f)
                            : 0f;
                    float g = icicleGrowth[i];
                    canvas.save();
                    canvas.translate(x + shakeX, icicleAnchorY[i]);
                    if (g < 0.999f) {
                        canvas.scale(0.45f + 0.55f * g, g);
                    }
                    canvas.drawBitmap(sprite, -halfW, 0f, bitmapPaint);
                    canvas.restore();
                }
            }
        }

        // 4. Pre-baked 3D sculpted snow drifts (top + bottom corners)
        if (showSnowEdges) {
            bitmapPaint.setAlpha(255);
            if (topSnowBitmap != null && !topSnowBitmap.isRecycled()) {
                canvas.drawBitmap(topSnowBitmap, 0f, 0f, bitmapPaint);
            }
            if (bottomSnowBitmap != null && !bottomSnowBitmap.isRecycled()) {
                canvas.drawBitmap(bottomSnowBitmap, 0f, h - bottomSnowHeightPx, bitmapPaint);
            }
            drawSnowSparkles(canvas);
        }

        // 5. Angular glinting ice shards when icicles crack/shatter
        for (int i = 0; i < MAX_SHARDS; i++) {
            if (!shardActive[i]) continue;
            int alpha = Math.max(0, Math.min(235, Math.round(shardLife[i] * 280f)));
            shardPaint.setAlpha(alpha);
            shardEdgePaint.setAlpha(alpha);
            float sz = shardSize[i];
            canvas.save();
            canvas.translate(shardX[i], shardY[i]);
            canvas.rotate(shardRot[i]);
            shardPath.reset();
            shardPath.moveTo(0f, -sz);
            shardPath.lineTo(sz * 0.55f, 0f);
            shardPath.lineTo(-sz * 0.15f, sz * 0.95f);
            shardPath.lineTo(-sz * 0.60f, -sz * 0.15f);
            shardPath.close();
            canvas.drawPath(shardPath, shardPaint);
            canvas.drawPath(shardPath, shardEdgePaint);
            canvas.restore();
        }

        // 6. Cinematic out-of-focus foreground bokeh snowflakes (layer 3 — passes gently over edges)
        drawFlakeLayers(canvas, 3, 3);

        if (now - lastTelemetryMs > 15_000L) {
            notifyTelemetry(false);
        }
    }

    private void drawFlakeLayers(Canvas canvas, int minLayer, int maxLayer) {
        for (int i = 0; i < MAX_FLAKES_CAP; i++) {
            if (!flakeActive[i]) continue;
            int layer = flakeLayer[i];
            if (layer < minLayer || layer > maxLayer) continue;
            Bitmap sp = flakeSprites[flakeSpriteIdx[i]];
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

    private void drawSnowSparkles(Canvas canvas) {
        for (int i = 0; i < SPARKLE_COUNT; i++) {
            float wave = (float) Math.sin(elapsedSec * sparkleSpeed[i] + sparklePhase[i]);
            if (wave < 0.72f) continue; // Only glint briefly like real ice crystals catching light
            float intensity = (wave - 0.72f) / 0.28f;
            int alpha = Math.round(intensity * intensity * 210f);
            if (alpha < 12) continue;
            float r = sparkleRadius[i] * (0.6f + 0.5f * intensity);
            float x = sparkleX[i];
            float y = sparkleY[i];
            sparklePaint.setAlpha(alpha);
            sparklePaint.setStrokeWidth(dp(0.9f));
            canvas.drawLine(x - r, y, x + r, y, sparklePaint);
            canvas.drawLine(x, y - r, x, y + r, sparklePaint);
            float dr = r * 0.52f;
            sparklePaint.setAlpha(alpha / 2);
            canvas.drawLine(x - dr, y - dr, x + dr, y + dr, sparklePaint);
            canvas.drawLine(x - dr, y + dr, x + dr, y - dr, sparklePaint);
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
        switch (weatherPhase) {
            case PHASE_PAUSE: phaseName = "PAUSE"; break;
            case PHASE_MEDIUM: phaseName = "MEDIUM"; break;
            case PHASE_FLURRY: phaseName = "FLURRY"; break;
            default: phaseName = "LIGHT"; break;
        }
        telemetryListener.onStateChanged(phaseName, active, brokenIciclesTotal);
    }
}
