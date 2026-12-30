// SPDX-License-Identifier: MIT
package me.jxl.kiosk.plugins.christmasframe;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

/**
 * Lightweight, zero-allocation-per-frame seasonal celebration & countdown renderer:
 * - New Year (Buildup Dec 27-30 / Jan 1 02:00-Jan 2 & Party Dec 31 - Jan 1 02:00)
 *   with animated long-fuse bordbombe, live spark fountain, countdown, fireworks & confetti
 * - Year-round HA calendar countdowns (birthday, anniversary, event) parsed from
 *   pipe-delimited entity state: type|days|title|years|date
 */
public final class CelebrationRenderer {
    public static final int THEME_NONE = 0;
    public static final int THEME_CHRISTMAS = 1;
    public static final int THEME_NEWYEAR_BUILDUP = 2;
    public static final int THEME_NEWYEAR_PARTY = 3;
    public static final int THEME_BIRTHDAY = 4;
    public static final int THEME_ANNIVERSARY = 5;
    public static final int THEME_EVENT = 6;

    private static final int MAX_ROCKETS = 8;
    private static final int MAX_FW_SPARKS = 280;
    private static final int MAX_CONFETTI = 180;
    private static final int MAX_BALLOONS = 10;
    private static final int MAX_FUSE_SPARKS = 56;
    private static final int MAX_SPARKLER_SPARKS = 72;
    private static final int MAX_FLASHES = 6;
    private static final int FUSE_SAMPLES = 96;

    // Confetti/particle kinds
    private static final int KIND_CONFETTI = 0;
    private static final int KIND_SHIMMER = 1;
    private static final int KIND_HEART = 2;
    private static final int KIND_FLAG = 3;
    private static final int KIND_STREAMER = 4;
    private static final int KIND_BUBBLE = 5;

    private static final int[] NY_PARTY_COLORS = new int[]{
            0xFFFFD84D, 0xFFFF6B6B, 0xFF5CE1E6, 0xFFB388FF, 0xFFFFFFFF, 0xFFFF9F43, 0xFF7BED9F
    };
    private static final int[] NY_GOLD_COLORS = new int[]{
            0xFFFFE082, 0xFFFFCA28, 0xFFFFF8E1, 0xFFE0E0E0, 0xFFFFB74D
    };
    private static final int[] BDAY_COLORS = new int[]{
            0xFFFF5252, 0xFFFFD740, 0xFF40C4FF, 0xFF69F0AE, 0xFFFF80AB, 0xFFFFFFFF
    };
    private static final int[] ANNI_COLORS = new int[]{
            0xFFFFD54F, 0xFFFF8A80, 0xFFFFCDD2, 0xFFFFECB3, 0xFFFFB74D
    };

    private final Random rng = new Random();

    // Parsed HA countdown state (type|days|title|years|date)
    private String rawCountdown = "";
    private boolean hasCountdown = false;
    private String cdType = "event"; // birthday | anniversary | event
    private int cdDays = -1;
    private String cdTitle = "";
    private int cdYears = -1;
    private String cdDate = "";

    // Firework rockets
    private final boolean[] rocketActive = new boolean[MAX_ROCKETS];
    private final float[] rocketX = new float[MAX_ROCKETS];
    private final float[] rocketY = new float[MAX_ROCKETS];
    private final float[] rocketVx = new float[MAX_ROCKETS];
    private final float[] rocketVy = new float[MAX_ROCKETS];
    private final float[] rocketTargetY = new float[MAX_ROCKETS];
    private final int[] rocketColor = new int[MAX_ROCKETS];

    // Firework burst sparks
    private final boolean[] fwActive = new boolean[MAX_FW_SPARKS];
    private final float[] fwX = new float[MAX_FW_SPARKS];
    private final float[] fwY = new float[MAX_FW_SPARKS];
    private final float[] fwPx = new float[MAX_FW_SPARKS];
    private final float[] fwPy = new float[MAX_FW_SPARKS];
    private final float[] fwVx = new float[MAX_FW_SPARKS];
    private final float[] fwVy = new float[MAX_FW_SPARKS];
    private final float[] fwLife = new float[MAX_FW_SPARKS];
    private final float[] fwMaxLife = new float[MAX_FW_SPARKS];
    private final float[] fwSize = new float[MAX_FW_SPARKS];
    private final int[] fwColor = new int[MAX_FW_SPARKS];

    // Confetti / shimmer / hearts / flags / streamers
    private final boolean[] cfActive = new boolean[MAX_CONFETTI];
    private final float[] cfX = new float[MAX_CONFETTI];
    private final float[] cfY = new float[MAX_CONFETTI];
    private final float[] cfVx = new float[MAX_CONFETTI];
    private final float[] cfVy = new float[MAX_CONFETTI];
    private final float[] cfRot = new float[MAX_CONFETTI];
    private final float[] cfRotVel = new float[MAX_CONFETTI];
    private final float[] cfSize = new float[MAX_CONFETTI];
    private final float[] cfPhase = new float[MAX_CONFETTI];
    private final int[] cfColor = new int[MAX_CONFETTI];
    private final int[] cfKind = new int[MAX_CONFETTI];
    private final int[] cfAlpha = new int[MAX_CONFETTI];

    // Rising birthday balloons
    private final boolean[] blActive = new boolean[MAX_BALLOONS];
    private final float[] blX = new float[MAX_BALLOONS];
    private final float[] blY = new float[MAX_BALLOONS];
    private final float[] blVy = new float[MAX_BALLOONS];
    private final float[] blPhase = new float[MAX_BALLOONS];
    private final float[] blR = new float[MAX_BALLOONS];
    private final int[] blColor = new int[MAX_BALLOONS];

    // Bordbombe burning fuse sparks
    private final boolean[] fsActive = new boolean[MAX_FUSE_SPARKS];
    private final float[] fsX = new float[MAX_FUSE_SPARKS];
    private final float[] fsY = new float[MAX_FUSE_SPARKS];
    private final float[] fsVx = new float[MAX_FUSE_SPARKS];
    private final float[] fsVy = new float[MAX_FUSE_SPARKS];
    private final float[] fsLife = new float[MAX_FUSE_SPARKS];
    private final float[] fsMaxLife = new float[MAX_FUSE_SPARKS];
    private final int[] fsColor = new int[MAX_FUSE_SPARKS];

    // Handheld New Year sparkler (stjernekaster / kastestjerne) sparks
    private final boolean[] spActive = new boolean[MAX_SPARKLER_SPARKS];
    private final float[] spX = new float[MAX_SPARKLER_SPARKS];
    private final float[] spY = new float[MAX_SPARKLER_SPARKS];
    private final float[] spVx = new float[MAX_SPARKLER_SPARKS];
    private final float[] spVy = new float[MAX_SPARKLER_SPARKS];
    private final float[] spLife = new float[MAX_SPARKLER_SPARKS];
    private final float[] spMaxLife = new float[MAX_SPARKLER_SPARKS];
    private final int[] spColor = new int[MAX_SPARKLER_SPARKS];
    private float sparklerSpawnAcc = 0f;

    // Firework sky flash blooms
    private final boolean[] flActive = new boolean[MAX_FLASHES];
    private final float[] flX = new float[MAX_FLASHES];
    private final float[] flY = new float[MAX_FLASHES];
    private final float[] flR = new float[MAX_FLASHES];
    private final float[] flLife = new float[MAX_FLASHES];
    private final float[] flMaxLife = new float[MAX_FLASHES];
    private final int[] flColor = new int[MAX_FLASHES];

    // Pre-allocated curve points for the long coiled bordbombe fuse
    private final float[] fusePtsX = new float[FUSE_SAMPLES];
    private final float[] fusePtsY = new float[FUSE_SAMPLES];

    private float nextRocketSec = 4f;
    private float cfSpawnAcc = 0f;
    private float fuseSparkAcc = 0f;
    private int lastActiveTheme = THEME_NONE;
    private int activeFireworkCount = 0;
    private int activeConfettiCount = 0;
    private float lastTipX = 0f;
    private float lastTipY = 0f;
    private boolean fuseTipValid = false;

    // Optional photorealistic embedded New Year assets
    private Bitmap nyBordbombeBitmap;
    private Bitmap nyGarlandTopBitmap;
    private Bitmap nyClockBitmap;
    private Bitmap nyChampagneBitmap;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint serifTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF destRect = new RectF();

    // Reusable drawing objects
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public CelebrationRenderer() {
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        glowPaint.setStyle(Paint.Style.FILL);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        subTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        serifTextPaint.setTextAlign(Paint.Align.CENTER);
        serifTextPaint.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
    }

    public static String themeName(int theme) {
        switch (theme) {
            case THEME_CHRISTMAS: return "CHRISTMAS";
            case THEME_NEWYEAR_BUILDUP: return "NEWYEAR_BUILDUP";
            case THEME_NEWYEAR_PARTY: return "NEWYEAR_PARTY";
            case THEME_BIRTHDAY: return "BIRTHDAY";
            case THEME_ANNIVERSARY: return "ANNIVERSARY";
            case THEME_EVENT: return "EVENT";
            default: return "NONE";
        }
    }

    public void setAssets(Bitmap bordbombe, Bitmap garlandTop, Bitmap antiqueClock, Bitmap champagneFlute) {
        this.nyBordbombeBitmap = bordbombe;
        this.nyGarlandTopBitmap = garlandTop;
        this.nyClockBitmap = antiqueClock;
        this.nyChampagneBitmap = champagneFlute;
    }

    public void setCountdownRaw(String raw) {
        String s = raw == null ? "" : raw.trim();
        if (s.equals(rawCountdown)) return;
        rawCountdown = s;
        hasCountdown = false;
        cdType = "event";
        cdDays = -1;
        cdTitle = "";
        cdYears = -1;
        cdDate = "";

        if (s.isEmpty() || "none".equalsIgnoreCase(s) || "unknown".equalsIgnoreCase(s)
                || "unavailable".equalsIgnoreCase(s) || "ingen".equalsIgnoreCase(s)) {
            return;
        }

        String[] parts = s.split("\\|", -1);
        if (parts.length < 2) return;
        try {
            String rawType = parts[0].trim().toLowerCase(Locale.ROOT);
            if (rawType.contains("fød") || rawType.contains("fod") || rawType.contains("birth")) {
                cdType = "birthday";
            } else if (rawType.contains("bryllup") || rawType.contains("anni") || rawType.contains("årsdag")) {
                cdType = "anniversary";
            } else {
                cdType = "event";
            }
            cdDays = Integer.parseInt(parts[1].trim());
            cdTitle = parts.length > 2 ? parts[2].trim() : "";
            if (parts.length > 3 && !parts[3].trim().isEmpty()) {
                try { cdYears = Integer.parseInt(parts[3].trim()); } catch (Throwable ignored) {}
            }
            cdDate = parts.length > 4 ? parts[4].trim() : "";
            hasCountdown = cdDays >= 0;
        } catch (Throwable ignored) {
            hasCountdown = false;
        }
    }

    public boolean hasActiveCountdown(int maxDays) {
        return hasCountdown && cdDays >= 0 && cdDays <= maxDays;
    }

    public String getCountdownType() {
        return cdType;
    }

    public int getCountdownDays() {
        return cdDays;
    }

    public String getCountdownSummary() {
        if (!hasCountdown) return "none";
        return cdType + ":" + cdDays + "d" + (cdYears > 0 ? ":" + cdYears + "y" : "");
    }

    public int getActiveFireworkCount() {
        return activeFireworkCount;
    }

    public int getActiveConfettiCount() {
        return activeConfettiCount;
    }

    public int resolveTheme(String themeMode) {
        String mode = themeMode == null ? "Automatisk" : themeMode.trim();
        if ("Slukket".equals(mode)) return THEME_NONE;
        if ("Jul / Vinter".equals(mode)) return THEME_CHRISTMAS;
        if ("Nytår (Optakt)".equals(mode)) return THEME_NEWYEAR_BUILDUP;
        if ("Nytår (Fest!)".equals(mode)) return THEME_NEWYEAR_PARTY;
        if ("Fødselsdag".equals(mode)) return THEME_BIRTHDAY;
        if ("Bryllupsdag".equals(mode)) return THEME_ANNIVERSARY;
        if ("Mærkedag".equals(mode)) return THEME_EVENT;

        // Automatisk
        Calendar cal = Calendar.getInstance();
        int month = cal.get(Calendar.MONTH); // 0=Jan .. 11=Dec
        int day = cal.get(Calendar.DAY_OF_MONTH);
        int hour = cal.get(Calendar.HOUR_OF_DAY);

        if (month == Calendar.DECEMBER) {
            if (day <= 26) return THEME_CHRISTMAS;
            if (day <= 30) return THEME_NEWYEAR_BUILDUP;
            return THEME_NEWYEAR_PARTY; // Dec 31 all day
        }
        if (month == Calendar.JANUARY) {
            if (day == 1 && hour < 2) return THEME_NEWYEAR_PARTY; // Climax 00:00 - 02:00
            if (day <= 2) return THEME_NEWYEAR_BUILDUP;
        }
        if (hasActiveCountdown(14)) {
            if ("birthday".equals(cdType)) return THEME_BIRTHDAY;
            if ("anniversary".equals(cdType)) return THEME_ANNIVERSARY;
            return THEME_EVENT;
        }
        return THEME_NONE;
    }

    public boolean isAutoPostChristmas() {
        Calendar cal = Calendar.getInstance();
        return cal.get(Calendar.MONTH) == Calendar.DECEMBER && cal.get(Calendar.DAY_OF_MONTH) >= 25;
    }

    public void triggerFireworkNow(int w, int h) {
        if (w <= 0 || h <= 0) return;
        float x = w * (0.20f + rng.nextFloat() * 0.60f);
        float targetY = h * (0.14f + rng.nextFloat() * 0.24f);
        launchRocket(x, h * 0.92f, targetY, NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)], true, h);
    }

    public void resetParticles() {
        for (int i = 0; i < MAX_ROCKETS; i++) rocketActive[i] = false;
        for (int i = 0; i < MAX_FW_SPARKS; i++) fwActive[i] = false;
        for (int i = 0; i < MAX_CONFETTI; i++) cfActive[i] = false;
        for (int i = 0; i < MAX_BALLOONS; i++) blActive[i] = false;
        for (int i = 0; i < MAX_FUSE_SPARKS; i++) fsActive[i] = false;
        for (int i = 0; i < MAX_SPARKLER_SPARKS; i++) spActive[i] = false;
        for (int i = 0; i < MAX_FLASHES; i++) flActive[i] = false;
        fuseTipValid = false;
    }

    public void stepAndDraw(Canvas canvas, int w, int h, float dt, float elapsedSec,
                            int theme, boolean showEdges, String edgeSize,
                            String snowMode, float weatherDensity,
                            boolean showWidget, String widgetPosition, String widgetSize,
                            int offsetX, int offsetY, String themeMode) {
        float dp = canvas.getDensity() > 0 ? canvas.getDensity() / 160f : 1f;
        // Fallback to resource-like scale using screen width if Canvas density is unset
        if (canvas.getDensity() == 0) {
            dp = Math.max(1f, Math.min(2.5f, Math.min(w, h) / 720f));
        }
        stepAndDrawInternal(canvas, w, h, dt, elapsedSec, dp, theme, showEdges, edgeSize,
                snowMode, weatherDensity, showWidget, widgetPosition, widgetSize, offsetX, offsetY, themeMode);
    }

    public void stepAndDrawWithDp(Canvas canvas, int w, int h, float dt, float elapsedSec, float dp,
                                  int theme, boolean showEdges, String edgeSize,
                                  String snowMode, float weatherDensity,
                                  boolean showWidget, String widgetPosition, String widgetSize,
                                  int offsetX, int offsetY, String themeMode) {
        stepAndDrawInternal(canvas, w, h, dt, elapsedSec, dp, theme, showEdges, edgeSize,
                snowMode, weatherDensity, showWidget, widgetPosition, widgetSize, offsetX, offsetY, themeMode);
    }

    private void stepAndDrawInternal(Canvas canvas, int w, int h, float dt, float elapsedSec, float dp,
                                     int theme, boolean showEdges, String edgeSize,
                                     String snowMode, float weatherDensity,
                                     boolean showWidget, String widgetPosition, String widgetSize,
                                     int offsetX, int offsetY, String themeMode) {
        if (theme != lastActiveTheme) {
            resetParticles();
            lastActiveTheme = theme;
            nextRocketSec = (theme == THEME_NEWYEAR_PARTY) ? 0.8f : 4.5f;
        }

        boolean forcedMode = !"Automatisk".equals(themeMode == null ? "Automatisk" : themeMode.trim());
        boolean isCelebrationDay = forcedMode || !hasCountdown || cdDays == 0;
        boolean allowParticles = !"Ingen sne".equals(snowMode);

        // 1. Update fireworks for New Year (and rare sparks on forced/day celebration)
        updateFireworks(dt, w, h, dp, theme);

        // 2. Update confetti / shimmer / hearts / Danish flags
        updateConfetti(dt, w, h, dp, theme, isCelebrationDay, allowParticles, weatherDensity);

        // 3. Update rising balloons for Birthday
        if (theme == THEME_BIRTHDAY && isCelebrationDay && allowParticles) {
            updateBalloons(dt, w, h, dp);
        }

        // 4. Draw decorative top border (if showEdges enabled)
        if (showEdges) {
            drawTopDecorBorder(canvas, w, h, dp, elapsedSec, theme, edgeSize, isCelebrationDay);
        }

        // 5. Draw confetti / shimmer / hearts / flags
        drawConfetti(canvas, dp);

        // 6. Draw rising birthday balloons
        if (theme == THEME_BIRTHDAY && isCelebrationDay && allowParticles) {
            drawBalloons(canvas, dp, elapsedSec);
        }

        // 7. Draw firework rockets & starbursts
        drawFireworks(canvas, dp);

        // 8. Draw corner widget (Long-fuse Bordbombe / Birthday cake / Wedding rings / Event badge)
        fuseTipValid = false;
        if (showWidget) {
            if (theme == THEME_NEWYEAR_BUILDUP || theme == THEME_NEWYEAR_PARTY) {
                drawNewYearBordbombe(canvas, w, h, dp, elapsedSec, theme, widgetPosition, widgetSize, offsetX, offsetY, themeMode);
            } else if (theme == THEME_BIRTHDAY || theme == THEME_ANNIVERSARY || theme == THEME_EVENT) {
                drawCountdownCard(canvas, w, h, dp, elapsedSec, theme, widgetPosition, widgetSize, offsetX, offsetY, isCelebrationDay);
            }
        }

        // 9. Update & draw live spark fountain at the tip of the burning bordbombe fuse
        if (fuseTipValid) {
            updateFuseSparks(dt, dp, theme == THEME_NEWYEAR_PARTY);
            drawFuseSparks(canvas, dp);
        } else {
            // Drain any remaining sparks smoothly
            updateFuseSparksOnly(dt, dp);
            drawFuseSparks(canvas, dp);
        }

        // 10. Blazing handheld New Year sparklers (stjernekastere / kastestjerner) in party mode
        if (theme == THEME_NEWYEAR_PARTY) {
            drawSparklersAndSparks(canvas, w, h, dp, dt, elapsedSec, widgetPosition);
            drawAntiqueClock(canvas, w, h, dp, elapsedSec, widgetPosition, widgetSize, showEdges, edgeSize);
            drawChampagneToast(canvas, w, h, dp, elapsedSec, widgetPosition, forcedMode);
            drawHappyNewYearBanner(canvas, w, h, dp, elapsedSec, showEdges, edgeSize, forcedMode);
        }
    }

    // --- Fireworks ---

    private void updateFireworks(float dt, int w, int h, float dp, int theme) {
        if (theme == THEME_NEWYEAR_BUILDUP || theme == THEME_NEWYEAR_PARTY) {
            nextRocketSec -= dt;
            if (nextRocketSec <= 0f) {
                Calendar cal = Calendar.getInstance();
                int month = cal.get(Calendar.MONTH);
                int day = cal.get(Calendar.DAY_OF_MONTH);
                int hour = cal.get(Calendar.HOUR_OF_DAY);

                if (theme == THEME_NEWYEAR_BUILDUP) {
                    // Classy occasional gold/champagne corner fireworks
                    boolean left = rng.nextBoolean();
                    float x = left ? w * (0.08f + rng.nextFloat() * 0.18f) : w * (0.74f + rng.nextFloat() * 0.18f);
                    float targetY = h * (0.12f + rng.nextFloat() * 0.18f);
                    int col = NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
                    launchRocket(x, h * 0.62f, targetY, col, false, h);
                    nextRocketSec = 10f + rng.nextFloat() * 8f;
                } else {
                    // Party mode: HELT GAS escalating through Dec 31 into midnight GRAND FINALE
                    boolean isMidnightFinale = (month == Calendar.JANUARY && day == 1 && hour < 2)
                            || (month == Calendar.DECEMBER && day == 31 && hour == 23 && cal.get(Calendar.MINUTE) >= 30);
                    boolean isEvening = (month == Calendar.DECEMBER && day == 31 && hour >= 18);

                    float x = w * (0.10f + rng.nextFloat() * 0.80f);
                    float targetY = h * (0.08f + rng.nextFloat() * 0.30f);
                    int col = NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)];
                    launchRocket(x, h * 0.90f, targetY, col, true, h);

                    if (isMidnightFinale) {
                        // Frequent double-rocket salvo for maximum New Year's climax!
                        if (rng.nextFloat() < 0.60f) {
                            float x2 = w * (0.10f + rng.nextFloat() * 0.80f);
                            float targetY2 = h * (0.09f + rng.nextFloat() * 0.28f);
                            int col2 = NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)];
                            launchRocket(x2, h * 0.92f, targetY2, col2, true, h);
                        }
                        nextRocketSec = 0.35f + rng.nextFloat() * 0.50f;
                    } else if (isEvening) {
                        if (rng.nextFloat() < 0.25f) {
                            float x2 = w * (0.12f + rng.nextFloat() * 0.76f);
                            float targetY2 = h * (0.10f + rng.nextFloat() * 0.26f);
                            int col2 = NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)];
                            launchRocket(x2, h * 0.90f, targetY2, col2, true, h);
                        }
                        nextRocketSec = 0.9f + rng.nextFloat() * 0.9f;
                    } else {
                        nextRocketSec = 2.2f + rng.nextFloat() * 2.0f;
                    }
                }
            }
        }

        int live = 0;
        for (int i = 0; i < MAX_ROCKETS; i++) {
            if (!rocketActive[i]) continue;
            live++;
            rocketX[i] += rocketVx[i] * dt;
            rocketY[i] += rocketVy[i] * dt;
            rocketVy[i] += dp * 140f * dt;
            if (rocketY[i] <= rocketTargetY[i] || rocketVy[i] >= 0f) {
                rocketActive[i] = false;
                boolean big = (theme == THEME_NEWYEAR_PARTY);
                explodeFirework(rocketX[i], rocketY[i], rocketColor[i], dp, big);
            }
        }

        float gravity = dp * 115f;
        float drag = (float) Math.pow(0.28, dt);
        for (int i = 0; i < MAX_FW_SPARKS; i++) {
            if (!fwActive[i]) continue;
            live++;
            fwLife[i] -= dt;
            if (fwLife[i] <= 0f) {
                fwActive[i] = false;
                continue;
            }
            fwPx[i] = fwX[i];
            fwPy[i] = fwY[i];
            fwVx[i] *= drag;
            fwVy[i] = fwVy[i] * drag + gravity * dt;
            fwX[i] += fwVx[i] * dt;
            fwY[i] += fwVy[i] * dt;
        }
        for (int i = 0; i < MAX_FLASHES; i++) {
            if (!flActive[i]) continue;
            flLife[i] -= dt;
            if (flLife[i] <= 0f) flActive[i] = false;
        }
        activeFireworkCount = live;
    }

    private void launchRocket(float startX, float startY, float targetY, int color, boolean big, int h) {
        for (int i = 0; i < MAX_ROCKETS; i++) {
            if (rocketActive[i]) continue;
            rocketActive[i] = true;
            rocketX[i] = startX;
            rocketY[i] = startY;
            rocketVx[i] = (rng.nextFloat() - 0.5f) * 32f;
            float speed = big ? (h * 0.62f + rng.nextFloat() * h * 0.18f) : (h * 0.44f + rng.nextFloat() * h * 0.10f);
            rocketVy[i] = -Math.max(240f, speed);
            rocketTargetY[i] = targetY;
            rocketColor[i] = color;
            return;
        }
    }

    private void explodeFirework(float cx, float cy, int color, float dp, boolean big) {
        // Spawn brief warm sky flash bloom behind the starburst
        for (int i = 0; i < MAX_FLASHES; i++) {
            if (flActive[i]) continue;
            flActive[i] = true;
            flX[i] = cx;
            flY[i] = cy;
            flR[i] = dp * (big ? 135f : 78f);
            flMaxLife[i] = big ? 0.38f : 0.28f;
            flLife[i] = flMaxLife[i];
            flColor[i] = color;
            break;
        }

        // Choose cinema-grade burst style in party mode
        float styleRoll = rng.nextFloat();
        boolean isWillow = big && styleRoll < 0.35f;
        boolean isChrysanthemum = big && !isWillow && styleRoll < 0.75f;
        // remaining 25%: Glittering Brocade Crown

        int count = big ? (44 + rng.nextInt(14)) : 22;
        int secondary = NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)];
        int spawned = 0;
        for (int i = 0; i < MAX_FW_SPARKS && spawned < count; i++) {
            if (fwActive[i]) continue;
            boolean innerRing = isChrysanthemum && (spawned >= (count * 2) / 3);
            float ringDenom = innerRing ? Math.max(1, count - (count * 2) / 3)
                    : (isChrysanthemum ? (count * 2) / 3f : count);
            float ringIdx = innerRing ? (spawned - (count * 2) / 3) : spawned;
            float angle = (float) ((Math.PI * 2.0 * ringIdx) / ringDenom + (rng.nextFloat() - 0.5f) * 0.22);

            float spd;
            float life;
            float sz;
            int col;
            if (isWillow) {
                spd = dp * (75f + rng.nextFloat() * 145f);
                life = 1.55f + rng.nextFloat() * 0.80f;
                sz = dp * (2.2f + rng.nextFloat() * 1.6f);
                col = (spawned % 4 == 0) ? 0xFFFFF8E1 : NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
            } else if (isChrysanthemum) {
                spd = dp * (innerRing ? (55f + rng.nextFloat() * 65f) : (108f + rng.nextFloat() * 155f));
                life = 1.15f + rng.nextFloat() * 0.85f;
                sz = dp * (2.3f + rng.nextFloat() * 1.9f);
                col = innerRing ? secondary : ((spawned % 5 == 0) ? 0xFFFFFFFF : color);
            } else if (big) {
                // Glittering Brocade Crown
                spd = dp * (88f + rng.nextFloat() * 165f);
                life = 1.30f + rng.nextFloat() * 0.90f;
                sz = dp * (2.4f + rng.nextFloat() * 2.0f);
                col = (spawned % 3 == 0) ? 0xFFFFE082 : ((spawned % 3 == 1) ? color : secondary);
            } else {
                spd = dp * (60f + rng.nextFloat() * 90f);
                life = 0.95f + rng.nextFloat() * 0.65f;
                sz = dp * (1.9f + rng.nextFloat() * 1.3f);
                col = color;
            }

            fwActive[i] = true;
            fwX[i] = cx;
            fwY[i] = cy;
            fwPx[i] = cx;
            fwPy[i] = cy;
            fwVx[i] = (float) Math.cos(angle) * spd;
            fwVy[i] = (float) Math.sin(angle) * spd;
            fwMaxLife[i] = life;
            fwLife[i] = life;
            fwSize[i] = sz;
            fwColor[i] = col;
            spawned++;
        }
    }

    private void drawFireworks(Canvas canvas, float dp) {
        // 1. Brief sky flash blooms behind bursting rockets
        for (int i = 0; i < MAX_FLASHES; i++) {
            if (!flActive[i]) continue;
            float frac = Math.max(0f, Math.min(1f, flLife[i] / flMaxLife[i]));
            float r = flR[i] * (0.55f + 0.55f * (1f - frac));
            int alpha = Math.round(frac * frac * 95f);
            if (alpha < 4) continue;
            glowPaint.setShader(new RadialGradient(
                    flX[i], flY[i], r,
                    new int[]{(0x00FFF8E1) | (alpha << 24),
                              (flColor[i] & 0x00FFFFFF) | ((alpha / 2) << 24),
                              0x00000000},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(flX[i], flY[i], r, glowPaint);
        }

        // 2. Ascending rockets with golden comet tail & warm head halo
        for (int i = 0; i < MAX_ROCKETS; i++) {
            if (!rocketActive[i]) continue;
            float rx = rocketX[i];
            float ry = rocketY[i];
            float tailX = rx - rocketVx[i] * 0.08f;
            float tailY = ry + dp * 26f;
            strokePaint.setColor(0x55FFB74D);
            strokePaint.setStrokeWidth(dp * 5.2f);
            canvas.drawLine(rx, ry, tailX, tailY, strokePaint);
            strokePaint.setColor(0xE6FFF3CC);
            strokePaint.setStrokeWidth(dp * 2.1f);
            canvas.drawLine(rx, ry, rx - rocketVx[i] * 0.04f, ry + dp * 14f, strokePaint);

            glowPaint.setShader(new RadialGradient(
                    rx, ry, dp * 10f,
                    new int[]{0xCCFFFDE7, 0x44FF9100, 0x00FF9100},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(rx, ry, dp * 10f, glowPaint);
            fillPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(rx, ry, dp * 2.5f, fillPaint);
        }

        // 3. Double-pass luminous starburst trails + hot white-gold tips
        for (int i = 0; i < MAX_FW_SPARKS; i++) {
            if (!fwActive[i]) continue;
            float frac = Math.max(0f, Math.min(1f, fwLife[i] / fwMaxLife[i]));
            // Glitter strobe twinkle as sparks fade out
            float strobe = (frac < 0.42f && ((i + (int) (fwLife[i] * 28f)) & 1) == 0) ? 0.35f : 1.0f;
            int alpha = Math.round(frac * frac * 252f * strobe);
            if (alpha < 8) continue;
            float wBase = fwSize[i] * (0.55f + 0.45f * frac);
            // Pass 1: soft wide colored glow trail
            strokePaint.setColor((fwColor[i] & 0x00FFFFFF) | (Math.round(alpha * 0.35f) << 24));
            strokePaint.setStrokeWidth(wBase * 2.3f);
            canvas.drawLine(fwPx[i], fwPy[i], fwX[i], fwY[i], strokePaint);
            // Pass 2: crisp bright inner streak
            strokePaint.setColor((fwColor[i] & 0x00FFFFFF) | (alpha << 24));
            strokePaint.setStrokeWidth(wBase);
            canvas.drawLine(fwPx[i], fwPy[i], fwX[i], fwY[i], strokePaint);
            // Hot white-gold spark tip
            fillPaint.setColor((0x00FFFDF0) | (Math.min(255, alpha + 35) << 24));
            canvas.drawCircle(fwX[i], fwY[i], fwSize[i] * 0.52f, fillPaint);
        }
    }

    // --- Confetti / Shimmer / Hearts / Danish Flags ---

    private void updateConfetti(float dt, int w, int h, float dp, int theme,
                                boolean isCelebrationDay, boolean allowParticles, float weatherDensity) {
        float targetCount = 0f;
        if (allowParticles) {
            if (theme == THEME_NEWYEAR_BUILDUP) {
                targetCount = 32f + 28f * Math.max(0.25f, weatherDensity);
            } else if (theme == THEME_NEWYEAR_PARTY) {
                targetCount = 95f + 70f * Math.max(0.40f, weatherDensity);
            } else if (theme == THEME_BIRTHDAY) {
                targetCount = isCelebrationDay ? 56f : 12f;
            } else if (theme == THEME_ANNIVERSARY) {
                targetCount = isCelebrationDay ? 38f : 12f;
            } else if (theme == THEME_EVENT) {
                targetCount = isCelebrationDay ? 32f : 10f;
            }
        }

        int active = 0;
        for (int i = 0; i < MAX_CONFETTI; i++) {
            if (cfActive[i]) active++;
        }

        if (active < targetCount) {
            cfSpawnAcc += dt * (targetCount - active) * 0.55f;
            while (cfSpawnAcc >= 1f && active < MAX_CONFETTI) {
                cfSpawnAcc -= 1f;
                if (spawnConfetti(w, h, dp, theme, isCelebrationDay)) active++;
            }
        }

        for (int i = 0; i < MAX_CONFETTI; i++) {
            if (!cfActive[i]) continue;
            cfPhase[i] += dt * (1.2f + (i % 5) * 0.25f);
            float sway = (float) Math.sin(cfPhase[i]) * dp * (cfKind[i] == KIND_SHIMMER ? 10f : 22f);
            cfX[i] += (cfVx[i] + sway) * dt;
            cfY[i] += cfVy[i] * dt;
            cfRot[i] += cfRotVel[i] * dt;

            if (cfKind[i] == KIND_HEART || cfKind[i] == KIND_BUBBLE) {
                if (cfY[i] < -dp * 40f) cfActive[i] = false;
            } else {
                if (cfY[i] > h + dp * 40f) cfActive[i] = false;
            }
            if (cfX[i] < -dp * 60f || cfX[i] > w + dp * 60f) cfActive[i] = false;
        }
        activeConfettiCount = active;
    }

    private boolean spawnConfetti(int w, int h, float dp, int theme, boolean isCelebrationDay) {
        for (int i = 0; i < MAX_CONFETTI; i++) {
            if (cfActive[i]) continue;
            cfActive[i] = true;
            cfX[i] = rng.nextFloat() * w;
            cfPhase[i] = rng.nextFloat() * 6.28f;
            cfRot[i] = rng.nextFloat() * 360f;
            cfRotVel[i] = (rng.nextFloat() - 0.5f) * 180f;
            cfVx[i] = (rng.nextFloat() - 0.5f) * dp * 14f;

            if (theme == THEME_NEWYEAR_BUILDUP) {
                float r = rng.nextFloat();
                if (r < 0.12f) {
                    // Rising champagne bubble
                    cfKind[i] = KIND_BUBBLE;
                    cfY[i] = h + dp * 14f;
                    cfVy[i] = -dp * (20f + rng.nextFloat() * 24f);
                    cfSize[i] = dp * (2.6f + rng.nextFloat() * 4.0f);
                    cfColor[i] = 0xFFFFEAB3;
                    cfAlpha[i] = 95 + rng.nextInt(80);
                } else {
                    cfY[i] = -dp * 12f;
                    cfKind[i] = r < 0.57f ? KIND_SHIMMER : (r < 0.72f ? KIND_STREAMER : KIND_CONFETTI);
                    cfColor[i] = NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
                    cfVy[i] = dp * (22f + rng.nextFloat() * 30f);
                    cfSize[i] = dp * (cfKind[i] == KIND_SHIMMER ? (2.4f + rng.nextFloat() * 2.8f) : (4.8f + rng.nextFloat() * 4.2f));
                    cfAlpha[i] = 140 + rng.nextInt(100);
                }
            } else if (theme == THEME_NEWYEAR_PARTY) {
                float r = rng.nextFloat();
                if (r < 0.10f) {
                    // Rising champagne bubble
                    cfKind[i] = KIND_BUBBLE;
                    cfY[i] = h + dp * 16f;
                    cfVy[i] = -dp * (28f + rng.nextFloat() * 36f);
                    cfSize[i] = dp * (3.0f + rng.nextFloat() * 4.8f);
                    cfColor[i] = 0xFFFFF3C4;
                    cfAlpha[i] = 115 + rng.nextInt(95);
                } else {
                    cfY[i] = -dp * 18f;
                    cfKind[i] = r < 0.30f ? KIND_SHIMMER : (r < 0.54f ? KIND_STREAMER : KIND_CONFETTI);
                    cfColor[i] = NY_PARTY_COLORS[rng.nextInt(NY_PARTY_COLORS.length)];
                    cfVy[i] = dp * (38f + rng.nextFloat() * 58f);
                    cfSize[i] = dp * (cfKind[i] == KIND_SHIMMER ? (2.6f + rng.nextFloat() * 3.4f) : (5.5f + rng.nextFloat() * 5.2f));
                    cfAlpha[i] = 190 + rng.nextInt(65);
                }
            } else if (theme == THEME_BIRTHDAY) {
                cfY[i] = -dp * 16f;
                if (isCelebrationDay) {
                    float r = rng.nextFloat();
                    cfKind[i] = r < 0.18f ? KIND_FLAG : (r < 0.35f ? KIND_STREAMER : KIND_CONFETTI);
                    cfColor[i] = BDAY_COLORS[rng.nextInt(BDAY_COLORS.length)];
                    cfVy[i] = dp * (32f + rng.nextFloat() * 42f);
                    cfSize[i] = dp * (cfKind[i] == KIND_FLAG ? (11f + rng.nextFloat() * 5f) : (5f + rng.nextFloat() * 4f));
                    cfAlpha[i] = 185 + rng.nextInt(65);
                } else {
                    cfKind[i] = KIND_SHIMMER;
                    cfColor[i] = NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
                    cfVy[i] = dp * (16f + rng.nextFloat() * 20f);
                    cfSize[i] = dp * (2f + rng.nextFloat() * 2.2f);
                    cfAlpha[i] = 95 + rng.nextInt(75);
                }
            } else if (theme == THEME_ANNIVERSARY) {
                if (isCelebrationDay && rng.nextFloat() < 0.58f) {
                    cfKind[i] = KIND_HEART;
                    cfY[i] = h + dp * 20f;
                    cfVy[i] = -dp * (22f + rng.nextFloat() * 26f);
                    cfSize[i] = dp * (7f + rng.nextFloat() * 6f);
                    cfColor[i] = ANNI_COLORS[rng.nextInt(ANNI_COLORS.length)];
                    cfAlpha[i] = 145 + rng.nextInt(90);
                } else {
                    cfKind[i] = KIND_SHIMMER;
                    cfY[i] = -dp * 12f;
                    cfVy[i] = dp * (16f + rng.nextFloat() * 22f);
                    cfSize[i] = dp * (2.2f + rng.nextFloat() * 2.5f);
                    cfColor[i] = NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
                    cfAlpha[i] = 115 + rng.nextInt(85);
                }
            } else {
                cfY[i] = -dp * 12f;
                cfKind[i] = KIND_SHIMMER;
                cfColor[i] = NY_GOLD_COLORS[rng.nextInt(NY_GOLD_COLORS.length)];
                cfVy[i] = dp * (18f + rng.nextFloat() * 24f);
                cfSize[i] = dp * (2.2f + rng.nextFloat() * 2.6f);
                cfAlpha[i] = isCelebrationDay ? (145 + rng.nextInt(90)) : (90 + rng.nextInt(65));
            }
            return true;
        }
        return false;
    }

    private void drawConfetti(Canvas canvas, float dp) {
        for (int i = 0; i < MAX_CONFETTI; i++) {
            if (!cfActive[i]) continue;
            int col = (cfColor[i] & 0x00FFFFFF) | (cfAlpha[i] << 24);
            float x = cfX[i];
            float y = cfY[i];
            float sz = cfSize[i];
            int kind = cfKind[i];

            if (kind == KIND_SHIMMER) {
                fillPaint.setColor(col);
                canvas.drawCircle(x, y, sz, fillPaint);
                strokePaint.setColor((0x00FFFFFF) | (Math.min(255, cfAlpha[i]) << 24));
                strokePaint.setStrokeWidth(Math.max(1f, dp * 0.8f));
                float r = sz * 1.9f;
                canvas.drawLine(x - r, y, x + r, y, strokePaint);
                canvas.drawLine(x, y - r, x, y + r, strokePaint);
            } else if (kind == KIND_HEART) {
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate((float) Math.sin(cfPhase[i]) * 14f);
                fillPaint.setColor(col);
                drawHeartPath(sz);
                canvas.drawPath(path, fillPaint);
                canvas.restore();
            } else if (kind == KIND_FLAG) {
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(cfRot[i] * 0.25f);
                float fw = sz;
                float fh = sz * 0.72f;
                // Danish Dannebrog
                fillPaint.setColor((0x00C60C30) | (cfAlpha[i] << 24));
                rect.set(-fw * 0.5f, -fh * 0.5f, fw * 0.5f, fh * 0.5f);
                canvas.drawRect(rect, fillPaint);
                fillPaint.setColor((0x00FFFFFF) | (cfAlpha[i] << 24));
                float bar = fh * 0.19f;
                canvas.drawRect(-fw * 0.5f, -bar * 0.5f, fw * 0.5f, bar * 0.5f, fillPaint);
                canvas.drawRect(-fw * 0.18f, -fh * 0.5f, -fw * 0.18f + bar, fh * 0.5f, fillPaint);
                canvas.restore();
            } else if (kind == KIND_STREAMER) {
                // 3D metallic curling serpentine ribbon with shadow edge & specular highlight
                float sLen = sz * 2.2f;
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(cfRot[i]);
                path.reset();
                path.moveTo(-sLen, 0f);
                path.cubicTo(-sLen * 0.55f, -sz * 0.95f, -sLen * 0.10f, sz * 0.95f, 0f, 0f);
                path.cubicTo(sLen * 0.15f, -sz * 0.85f, sLen * 0.60f, sz * 0.95f, sLen, 0f);

                // Subtle dark backing edge for depth
                strokePaint.setColor((0x00000000) | (Math.round(cfAlpha[i] * 0.35f) << 24));
                strokePaint.setStrokeWidth(Math.max(2.6f, dp * 3.8f));
                canvas.drawPath(path, strokePaint);
                // Rich metallic ribbon color
                strokePaint.setColor(col);
                strokePaint.setStrokeWidth(Math.max(1.8f, dp * 2.8f));
                canvas.drawPath(path, strokePaint);
                // Thin white-gold specular glint along ribbon spine
                canvas.translate(0f, -dp * 0.65f);
                strokePaint.setColor((0x00FFF8E1) | (Math.min(255, Math.round(cfAlpha[i] * 0.72f)) << 24));
                strokePaint.setStrokeWidth(Math.max(0.8f, dp * 0.95f));
                canvas.drawPath(path, strokePaint);
                canvas.restore();
            } else if (kind == KIND_BUBBLE) {
                // Translucent rising champagne bubble with specular glint
                fillPaint.setColor((cfColor[i] & 0x00FFFFFF) | (Math.max(20, cfAlpha[i] / 5) << 24));
                canvas.drawCircle(x, y, sz, fillPaint);
                strokePaint.setColor((0x00FFF8E1) | (cfAlpha[i] << 24));
                strokePaint.setStrokeWidth(Math.max(1f, dp * 0.9f));
                canvas.drawCircle(x, y, sz, strokePaint);
                fillPaint.setColor((0x00FFFFFF) | (Math.min(255, cfAlpha[i] + 40) << 24));
                canvas.drawCircle(x - sz * 0.34f, y - sz * 0.34f, sz * 0.24f, fillPaint);
            } else {
                // Tumbling metallic foil confetti with specular glint flash
                float flip = (float) Math.cos(cfPhase[i] * 2.2f);
                float absFlip = Math.abs(flip);
                canvas.save();
                canvas.translate(x, y);
                canvas.rotate(cfRot[i]);
                fillPaint.setColor(absFlip > 0.88f
                        ? ((0x00FFFDE7) | (Math.min(255, cfAlpha[i] + 45) << 24))
                        : col);
                rect.set(-sz * 0.55f, -sz * 0.30f * Math.max(0.25f, absFlip),
                        sz * 0.55f, sz * 0.30f * Math.max(0.25f, absFlip));
                canvas.drawRect(rect, fillPaint);
                canvas.restore();
            }
        }
    }

    private void drawHeartPath(float sz) {
        path.reset();
        path.moveTo(0f, sz * 0.45f);
        path.cubicTo(-sz * 0.9f, -sz * 0.15f, -sz * 0.55f, -sz * 0.9f, 0f, -sz * 0.32f);
        path.cubicTo(sz * 0.55f, -sz * 0.9f, sz * 0.9f, -sz * 0.15f, 0f, sz * 0.45f);
        path.close();
    }

    // --- Birthday Balloons ---

    private void updateBalloons(float dt, int w, int h, float dp) {
        int active = 0;
        for (int i = 0; i < MAX_BALLOONS; i++) {
            if (!blActive[i]) continue;
            active++;
            blPhase[i] += dt * 1.1f;
            blY[i] -= blVy[i] * dt;
            blX[i] += (float) Math.sin(blPhase[i]) * dp * 12f * dt;
            if (blY[i] < -blR[i] * 3.5f) blActive[i] = false;
        }
        if (active < 5 && rng.nextFloat() < dt * 0.65f) {
            for (int i = 0; i < MAX_BALLOONS; i++) {
                if (blActive[i]) continue;
                blActive[i] = true;
                blR[i] = dp * (16f + rng.nextFloat() * 14f);
                blX[i] = w * (0.06f + rng.nextFloat() * 0.88f);
                blY[i] = h + blR[i] * 2f;
                blVy[i] = dp * (24f + rng.nextFloat() * 20f);
                blPhase[i] = rng.nextFloat() * 6.28f;
                blColor[i] = BDAY_COLORS[rng.nextInt(BDAY_COLORS.length - 1)];
                break;
            }
        }
    }

    private void drawBalloons(Canvas canvas, float dp, float elapsedSec) {
        strokePaint.setColor(0x88FFFFFF);
        strokePaint.setStrokeWidth(Math.max(1f, dp * 1.0f));
        for (int i = 0; i < MAX_BALLOONS; i++) {
            if (!blActive[i]) continue;
            float r = blR[i];
            float cx = blX[i];
            float cy = blY[i];
            float sway = (float) Math.sin(elapsedSec * 1.4f + blPhase[i]) * dp * 5f;
            // String
            path.reset();
            path.moveTo(cx, cy + r * 1.18f);
            path.quadTo(cx + sway, cy + r * 1.95f, cx - sway * 0.6f, cy + r * 2.85f);
            canvas.drawPath(path, strokePaint);
            // Body
            fillPaint.setColor((blColor[i] & 0x00FFFFFF) | (0xC8 << 24));
            rect.set(cx - r, cy - r * 1.18f, cx + r, cy + r * 1.18f);
            canvas.drawOval(rect, fillPaint);
            // Gloss highlight
            fillPaint.setColor(0x55FFFFFF);
            rect.set(cx - r * 0.55f, cy - r * 0.72f, cx - r * 0.12f, cy - r * 0.15f);
            canvas.drawOval(rect, fillPaint);
        }
    }

    // --- Top Decorative Border ---

    private void drawTopDecorBorder(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                    int theme, String edgeSize, boolean isCelebrationDay) {
        float scale = "Lille".equals(edgeSize) ? 0.72f : ("Stor".equals(edgeSize) ? 1.25f : 1.0f);
        if (theme == THEME_NEWYEAR_BUILDUP || theme == THEME_NEWYEAR_PARTY) {
            boolean party = (theme == THEME_NEWYEAR_PARTY);
            if (nyGarlandTopBitmap != null && !nyGarlandTopBitmap.isRecycled()) {
                float bw = nyGarlandTopBitmap.getWidth();
                float bh = nyGarlandTopBitmap.getHeight();
                // Keep natural garland height scaled nicely by edgeSize, tiling seamlessly across wide screens
                float drawH = Math.min(h * 0.22f, dp * (party ? 118f : 102f) * scale);
                float tileW = drawH * (bw / Math.max(1f, bh));
                if (tileW > w * 0.98f) {
                    // Single full-width fit for normal screens
                    destRect.set(0f, 0f, w, w * (bh / Math.max(1f, bw)));
                    bitmapPaint.setAlpha(party ? 255 : 238);
                    canvas.drawBitmap(nyGarlandTopBitmap, null, destRect, bitmapPaint);
                } else {
                    float x = 0f;
                    int tileIdx = 0;
                    bitmapPaint.setAlpha(party ? 255 : 238);
                    while (x < w) {
                        float nextX = x + tileW;
                        canvas.save();
                        if ((tileIdx & 1) == 1) {
                            canvas.translate(nextX, 0f);
                            canvas.scale(-1f, 1f);
                            destRect.set(0f, 0f, tileW + 1f, drawH);
                        } else {
                            destRect.set(x, 0f, nextX + 1f, drawH);
                        }
                        canvas.drawBitmap(nyGarlandTopBitmap, null, destRect, bitmapPaint);
                        canvas.restore();
                        x = nextX;
                        tileIdx++;
                    }
                }

                // Animated warm fairy-light halos & 4-point star glints woven across the garland
                float bandH = Math.min(h * 0.20f, dp * 90f * scale);
                int lights = party ? 24 : 16;
                for (int i = 0; i < lights; i++) {
                    float sx = (w / (float) (lights + 1)) * (i + 1);
                    float sy = bandH * (0.24f + 0.36f * (float) Math.abs(Math.sin(i * 1.15f)));
                    float twinkle = 0.40f + 0.60f * (float) Math.sin(elapsedSec * (party ? 3.2f : 1.9f + (i % 4) * 0.35f) + i * 1.7f);
                    int baseCol = (party && i % 3 == 0) ? NY_PARTY_COLORS[i % NY_PARTY_COLORS.length] : 0xFFFFE082;
                    int alpha = Math.round((party ? 245 : 175) * twinkle);
                    float haloR = dp * (party ? 13f : 9.5f) * (0.7f + 0.4f * twinkle) * scale;
                    glowPaint.setShader(new RadialGradient(
                            sx, sy, haloR,
                            new int[]{(baseCol & 0x00FFFFFF) | (Math.min(255, alpha) << 24),
                                      (baseCol & 0x00FFFFFF) | ((alpha / 3) << 24),
                                      0x00FFD54F},
                            new float[]{0f, 0.42f, 1f},
                            Shader.TileMode.CLAMP));
                    canvas.drawCircle(sx, sy, haloR, glowPaint);

                    float r = dp * (party ? 5.2f : 3.8f) * twinkle * scale;
                    strokePaint.setColor((0x00FFFFFF) | (Math.min(255, alpha + 20) << 24));
                    strokePaint.setStrokeWidth(Math.max(1f, dp * 1.1f));
                    canvas.drawLine(sx - r, sy, sx + r, sy, strokePaint);
                    canvas.drawLine(sx, sy - r, sx, sy + r, strokePaint);
                }
            } else {
                // Fallback gradient + stars if bitmap is missing
                float barH = dp * 46f * scale;
                glowPaint.setShader(new LinearGradient(
                        0f, 0f, 0f, barH,
                        new int[]{0x80201606, 0x38FFD54F, 0x00FFD54F},
                        new float[]{0f, 0.42f, 1f},
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, barH, glowPaint);

                int stars = 18;
                for (int i = 0; i < stars; i++) {
                    float sx = (w / (float) (stars + 1)) * (i + 1);
                    float sy = dp * (10f + (i % 3) * 8f) * scale;
                    float twinkle = 0.45f + 0.55f * (float) Math.sin(elapsedSec * (1.8f + (i % 4) * 0.4f) + i * 1.3f);
                    int alpha = Math.round((party ? 235 : 170) * twinkle);
                    float r = dp * (3.2f + (i % 2) * 1.8f) * twinkle * scale;
                    strokePaint.setColor((0x00FFE082) | (alpha << 24));
                    strokePaint.setStrokeWidth(Math.max(1f, dp * 1.2f));
                    canvas.drawLine(sx - r, sy, sx + r, sy, strokePaint);
                    canvas.drawLine(sx, sy - r, sx, sy + r, strokePaint);
                }
            }
        } else if (theme == THEME_BIRTHDAY && isCelebrationDay) {
            // Subtle Danish flag bunting across top edge
            int count = Math.max(8, Math.min(18, Math.round(w / (dp * 58f))));
            float segW = w / (float) count;
            float dropY = dp * 18f * scale;
            strokePaint.setColor(0xBBFFFFFF);
            strokePaint.setStrokeWidth(dp * 1.4f);
            path.reset();
            path.moveTo(0f, dp * 4f);
            path.quadTo(w * 0.5f, dropY + dp * 10f * scale, w, dp * 4f);
            canvas.drawPath(path, strokePaint);

            for (int i = 1; i < count; i++) {
                float t = i / (float) count;
                float x = i * segW;
                float y = dp * 4f + 4f * t * (1f - t) * (dropY + dp * 6f * scale);
                float fw = dp * 17f * scale;
                float fh = dp * 12f * scale;
                fillPaint.setColor(0xE6C60C30);
                canvas.drawRect(x - fw * 0.5f, y, x + fw * 0.5f, y + fh, fillPaint);
                fillPaint.setColor(0xEEFFFFFF);
                float bar = fh * 0.22f;
                canvas.drawRect(x - fw * 0.5f, y + (fh - bar) * 0.5f, x + fw * 0.5f, y + (fh + bar) * 0.5f, fillPaint);
                canvas.drawRect(x - fw * 0.18f, y, x - fw * 0.18f + bar, y + fh, fillPaint);
            }
        } else if (theme == THEME_ANNIVERSARY && isCelebrationDay) {
            float barH = dp * 38f * scale;
            glowPaint.setShader(new LinearGradient(
                    0f, 0f, 0f, barH,
                    new int[]{0x66401820, 0x2AFFD54F, 0x00FFD54F},
                    new float[]{0f, 0.45f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, barH, glowPaint);
        }
    }

    // --- New Year Bordbombe with Long Coiled Burning Fuse ---

    private void drawNewYearBordbombe(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                      int theme, String pos, String sizeStr,
                                      int offsetX, int offsetY, String themeMode) {
        boolean usePhotoBordbombe = (nyBordbombeBitmap != null && !nyBordbombeBitmap.isRecycled());
        float sizeMult = sizeMultiplier(sizeStr);
        float bodyW = Math.min(w * 0.24f, dp * 124f) * sizeMult;
        float bodyH = usePhotoBordbombe
                ? bodyW * (nyBordbombeBitmap.getHeight() / Math.max(1f, (float) nyBordbombeBitmap.getWidth()))
                : bodyW * 1.12f;
        float fuseAreaH = bodyW * 1.38f;
        float pillH = dp * 30f * Math.max(0.85f, sizeMult * 0.9f);
        float totalH = fuseAreaH + bodyH + dp * 10f + pillH;

        float offX = offsetX * dp;
        float offY = offsetY * dp;
        float leftX = anchorLeftX(w, bodyW, offX, pos);
        float bottomY = anchorBottomY(h, totalH, offY, pos);

        float pillTopY = bottomY - pillH;
        float bodyBottomY = pillTopY - dp * 8f;
        float bodyTopY = bodyBottomY - bodyH;
        float cx = leftX + bodyW * 0.5f;

        // Calculate real countdown from Dec 27 00:00 -> Jan 1 00:00
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        int year = now.get(Calendar.YEAR);
        int targetYear = (month == Calendar.DECEMBER) ? (year + 1) : year;

        boolean popped = false;
        float remainingFrac;
        String countdownLabel;

        boolean forced = !"Automatisk".equals(themeMode == null ? "Automatisk" : themeMode.trim());
        if (month == Calendar.JANUARY && day <= 2 && !forced) {
            popped = true;
            remainingFrac = 0f;
            countdownLabel = "GODT NYTÅR " + targetYear + "!";
        } else if (month == Calendar.DECEMBER && day >= 27) {
            Calendar startCal = Calendar.getInstance();
            startCal.set(year, Calendar.DECEMBER, 27, 0, 0, 0);
            startCal.set(Calendar.MILLISECOND, 0);

            Calendar endCal = Calendar.getInstance();
            endCal.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0);
            endCal.set(Calendar.MILLISECOND, 0);

            long totalMs = Math.max(1L, endCal.getTimeInMillis() - startCal.getTimeInMillis());
            long remMs = Math.max(0L, endCal.getTimeInMillis() - now.getTimeInMillis());
            if (remMs <= 0L) {
                popped = true;
                remainingFrac = 0f;
                countdownLabel = "GODT NYTÅR " + targetYear + "!";
            } else {
                remainingFrac = Math.max(0.02f, Math.min(1f, remMs / (float) totalMs));
                countdownLabel = formatCountdownMs(remMs);
            }
        } else {
            // Forced preview outside Dec 27 - Jan 2
            remainingFrac = (theme == THEME_NEWYEAR_PARTY) ? 0.18f : 0.68f;
            long demoMs = (theme == THEME_NEWYEAR_PARTY)
                    ? (3L * 3600L + 14L * 60L + 22L) * 1000L
                    : (2L * 86400L + 7L * 3600L + 15L * 60L) * 1000L;
            countdownLabel = formatCountdownMs(demoMs);
        }

        boolean party = (theme == THEME_NEWYEAR_PARTY);

        // Soft warm golden ambient rim glow behind the bordbombe (stronger in Fest!)
        float backGlowR = bodyW * (party ? 0.98f : 0.80f);
        glowPaint.setShader(new RadialGradient(
                cx, bodyTopY + bodyH * 0.52f, backGlowR,
                new int[]{party ? 0x56FFD54F : 0x30FFD54F, party ? 0x20FF9100 : 0x10FFB74D, 0x00000000},
                new float[]{0f, 0.52f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, bodyTopY + bodyH * 0.52f, backGlowR, glowPaint);

        // Ground shadow beneath bordbombe
        glowPaint.setShader(new RadialGradient(
                cx, bodyBottomY, bodyW * 0.72f,
                new int[]{0x66000000, 0x00000000},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, bodyBottomY, bodyW * 0.72f, glowPaint);

        if (usePhotoBordbombe) {
            // Photorealistic brushed champagne-gold Danish bordbombe PNG/WebP
            bitmapPaint.setAlpha(255);
            destRect.set(leftX, bodyTopY, leftX + bodyW, bodyBottomY);
            canvas.drawBitmap(nyBordbombeBitmap, null, destRect, bitmapPaint);

            // Subtle festive golden glitter/confetti flecks clustered around the base
            for (int f = 0; f < 16; f++) {
                float fx = cx + ((f - 7.5f) / 7.5f) * bodyW * 0.68f + (float) Math.sin(f * 3.1f) * dp * 6f;
                float fy = bodyBottomY - dp * 1.5f + (float) Math.cos(f * 2.3f) * dp * 4.5f;
                float glint = 0.45f + 0.55f * (float) Math.sin(elapsedSec * 2.6f + f * 1.4f);
                int fc = (f % 3 == 0) ? 0xFFFFF8E1 : ((f % 3 == 1) ? 0xFFFFD54F : 0xFFC0C0C0);
                fillPaint.setColor((fc & 0x00FFFFFF) | (Math.round((party ? 235 : 175) * glint) << 24));
                canvas.drawCircle(fx, fy, dp * (1.8f + (f % 2) * 1.2f), fillPaint);
            }
        } else {
            // Fallback vector cylinder body
            rect.set(leftX + bodyW * 0.08f, bodyTopY, leftX + bodyW * 0.92f, bodyBottomY);
            fillPaint.setShader(new LinearGradient(
                    rect.left, bodyTopY, rect.right, bodyTopY,
                    new int[]{0xFF141826, 0xFF283149, 0xFF141826},
                    new float[]{0f, 0.35f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawRoundRect(rect, dp * 8f, dp * 8f, fillPaint);
            fillPaint.setShader(null);

            canvas.save();
            path.reset();
            path.addRoundRect(rect, dp * 8f, dp * 8f, Path.Direction.CW);
            canvas.clipPath(path);
            fillPaint.setColor(0xFFD9A62E);
            float stripeW = bodyW * 0.16f;
            for (int s = -1; s <= 3; s++) {
                float sx = rect.left + s * bodyW * 0.34f;
                path.reset();
                path.moveTo(sx, bodyBottomY);
                path.lineTo(sx + stripeW, bodyBottomY);
                path.lineTo(sx + stripeW + bodyH * 0.45f, bodyTopY);
                path.lineTo(sx + bodyH * 0.45f, bodyTopY);
                path.close();
                canvas.drawPath(path, fillPaint);
            }
            textPaint.setTextSize(bodyW * 0.23f);
            textPaint.setColor(0xFF141826);
            canvas.drawText(String.valueOf(targetYear), cx + dp * 1f, bodyTopY + bodyH * 0.60f + dp * 1f, textPaint);
            textPaint.setColor(0xFFFFF8E1);
            canvas.drawText(String.valueOf(targetYear), cx, bodyTopY + bodyH * 0.60f, textPaint);
            canvas.restore();

            fillPaint.setColor(0xFFE6BE5C);
            rect.set(leftX + bodyW * 0.04f, bodyBottomY - dp * 9f, leftX + bodyW * 0.96f, bodyBottomY + dp * 2f);
            canvas.drawRoundRect(rect, dp * 5f, dp * 5f, fillPaint);
            rect.set(leftX + bodyW * 0.04f, bodyTopY - dp * 6f, leftX + bodyW * 0.96f, bodyTopY + dp * 7f);
            canvas.drawRoundRect(rect, dp * 5f, dp * 5f, fillPaint);
        }

        float lidCenterY = usePhotoBordbombe ? (bodyTopY + bodyH * 0.06f) : (bodyTopY - dp * 5f);

        if (popped) {
            // Energetic popped confetti & streamer fountain from the top of the bordbombe!
            for (int k = 0; k < 14; k++) {
                float a = -2.6f + k * 0.20f;
                float len = bodyW * (0.52f + 0.28f * (float) Math.sin(elapsedSec * 3.8f + k));
                strokePaint.setColor(NY_PARTY_COLORS[k % NY_PARTY_COLORS.length]);
                strokePaint.setStrokeWidth(dp * 3.2f);
                float ex = cx + (float) Math.cos(a) * len;
                float ey = lidCenterY + (float) Math.sin(a) * len;
                path.reset();
                path.moveTo(cx, lidCenterY);
                path.quadTo(cx + (ex - cx) * 0.45f, ey - dp * 22f, ex, ey);
                canvas.drawPath(path, strokePaint);

                fillPaint.setColor(0xFFFFF8E1);
                canvas.drawCircle(ex, ey, dp * 2.4f, fillPaint);
            }
        } else {
            // Build long coiled S-curve fuse rising high above the top lid
            float baseX = cx;
            float baseY = lidCenterY;
            float amp = bodyW * 0.48f;
            for (int i = 0; i < FUSE_SAMPLES; i++) {
                float u = i / (float) (FUSE_SAMPLES - 1); // 0 = base at bordbombe, 1 = far end of fuse
                float spiral = (float) Math.sin(u * Math.PI * 3.0) * amp * (0.55f + 0.45f * u);
                float curl = (float) Math.cos(u * Math.PI * 1.5) * bodyW * 0.14f;
                fusePtsX[i] = baseX + spiral + curl;
                fusePtsY[i] = baseY - u * fuseAreaH + (float) Math.sin(u * Math.PI * 6.0) * dp * 3f;
            }

            int burnIdx = Math.max(1, Math.min(FUSE_SAMPLES - 1, Math.round(remainingFrac * (FUSE_SAMPLES - 1))));

            // Faint scorched trace of already-burned fuse so user sees how long it started!
            path.reset();
            path.moveTo(fusePtsX[burnIdx], fusePtsY[burnIdx]);
            for (int i = burnIdx + 1; i < FUSE_SAMPLES; i++) {
                path.lineTo(fusePtsX[i], fusePtsY[i]);
            }
            strokePaint.setColor(0x36FFD54F);
            strokePaint.setStrokeWidth(Math.max(1.2f, dp * 1.6f));
            canvas.drawPath(path, strokePaint);

            // Active unburned braided golden-brown fuse
            path.reset();
            path.moveTo(fusePtsX[0], fusePtsY[0]);
            for (int i = 1; i <= burnIdx; i++) {
                path.lineTo(fusePtsX[i], fusePtsY[i]);
            }
            strokePaint.setColor(0xFF4E342E);
            strokePaint.setStrokeWidth(dp * 4.8f);
            canvas.drawPath(path, strokePaint);
            strokePaint.setColor(0xFFD7B56D);
            strokePaint.setStrokeWidth(dp * 2.4f);
            canvas.drawPath(path, strokePaint);

            // Glowing hot ember at the exact burning tip
            float tipX = fusePtsX[burnIdx];
            float tipY = fusePtsY[burnIdx];
            lastTipX = tipX;
            lastTipY = tipY;
            fuseTipValid = true;

            float pulse = 0.85f + 0.25f * (float) Math.sin(elapsedSec * 17f);
            float haloR = dp * (16f + (theme == THEME_NEWYEAR_PARTY ? 8f : 2f)) * pulse;
            glowPaint.setShader(new RadialGradient(
                    tipX, tipY, haloR,
                    new int[]{0xFFFFFDE7, 0xCCFF9100, 0x00FF3D00},
                    new float[]{0f, 0.35f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(tipX, tipY, haloR, glowPaint);

            fillPaint.setColor(0xFFFFFFFF);
            canvas.drawCircle(tipX, tipY, dp * 3.8f * pulse, fillPaint);
        }

        // Countdown pill directly beneath the bordbombe
        float pillW = Math.max(bodyW * 1.18f, dp * 126f);
        rect.set(cx - pillW * 0.5f, pillTopY, cx + pillW * 0.5f, bottomY);
        fillPaint.setColor(popped ? 0xCC4A2C00 : 0xB80E1320);
        canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, fillPaint);
        strokePaint.setColor(popped ? 0xFFFFD54F : 0x99E6BE5C);
        strokePaint.setStrokeWidth(Math.max(1f, dp * 1.3f));
        canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, strokePaint);

        textPaint.setColor(popped ? 0xFFFFF3C4 : 0xFFFFFFFF);
        textPaint.setTextSize(pillH * (popped ? 0.42f : 0.48f));
        float textY = pillTopY + pillH * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f;
        canvas.drawText(countdownLabel, cx, textY, textPaint);
    }

    private void updateFuseSparks(float dt, float dp, boolean intense) {
        fuseSparkAcc += dt * (intense ? 65f : 28f);
        while (fuseSparkAcc >= 1f) {
            fuseSparkAcc -= 1f;
            for (int i = 0; i < MAX_FUSE_SPARKS; i++) {
                if (fsActive[i]) continue;
                float a = rng.nextFloat() * 6.283f;
                float spd = dp * (intense ? (35f + rng.nextFloat() * 85f) : (22f + rng.nextFloat() * 52f));
                fsActive[i] = true;
                fsX[i] = lastTipX;
                fsY[i] = lastTipY;
                fsVx[i] = (float) Math.cos(a) * spd;
                fsVy[i] = (float) Math.sin(a) * spd - dp * 25f;
                fsMaxLife[i] = 0.25f + rng.nextFloat() * 0.35f;
                fsLife[i] = fsMaxLife[i];
                fsColor[i] = rng.nextFloat() < 0.4f ? 0xFFFFF59D : (rng.nextFloat() < 0.7f ? 0xFFFFB74D : 0xFFFF6D00);
                break;
            }
        }
        updateFuseSparksOnly(dt, dp);
    }

    private void updateFuseSparksOnly(float dt, float dp) {
        float g = dp * 140f;
        for (int i = 0; i < MAX_FUSE_SPARKS; i++) {
            if (!fsActive[i]) continue;
            fsLife[i] -= dt;
            if (fsLife[i] <= 0f) {
                fsActive[i] = false;
                continue;
            }
            fsVy[i] += g * dt;
            fsX[i] += fsVx[i] * dt;
            fsY[i] += fsVy[i] * dt;
        }
    }

    private void drawFuseSparks(Canvas canvas, float dp) {
        for (int i = 0; i < MAX_FUSE_SPARKS; i++) {
            if (!fsActive[i]) continue;
            float frac = Math.max(0f, Math.min(1f, fsLife[i] / fsMaxLife[i]));
            int alpha = Math.round(frac * 255f);
            strokePaint.setColor((fsColor[i] & 0x00FFFFFF) | (alpha << 24));
            strokePaint.setStrokeWidth(Math.max(1.2f, dp * 1.9f * frac));
            canvas.drawLine(fsX[i], fsY[i], fsX[i] - fsVx[i] * 0.032f, fsY[i] - fsVy[i] * 0.032f, strokePaint);
        }
    }

    // --- Handheld New Year Sparklers (Stjernekastere / Kastestjerner) ---

    private void drawSparklersAndSparks(Canvas canvas, int w, int h, float dp, float dt,
                                        float elapsedSec, String widgetPosition) {
        boolean widgetLeft = widgetPosition != null && widgetPosition.contains("venstre");

        // Two angled metallic sparklers framing the screen without obscuring the bordbombe
        float s1BaseX = widgetLeft ? w * 0.94f : w * 0.06f;
        float s1BaseY = h * 0.97f;
        float s1TipX  = widgetLeft ? w * 0.84f : w * 0.16f;
        float s1TipY  = h * 0.72f + (float) Math.sin(elapsedSec * 1.4f) * dp * 3.5f;

        float s2BaseX = widgetLeft ? w * 0.04f : w * 0.96f;
        float s2BaseY = h * 0.62f;
        float s2TipX  = widgetLeft ? w * 0.13f : w * 0.87f;
        float s2TipY  = h * 0.44f + (float) Math.cos(elapsedSec * 1.7f) * dp * 3.5f;

        drawSingleSparklerStick(canvas, dp, elapsedSec, s1BaseX, s1BaseY, s1TipX, s1TipY, 0f);
        drawSingleSparklerStick(canvas, dp, elapsedSec, s2BaseX, s2BaseY, s2TipX, s2TipY, 2.3f);

        // Emit blazing golden-white needle sparks from both glowing tips
        sparklerSpawnAcc += dt * 110f;
        while (sparklerSpawnAcc >= 1f) {
            sparklerSpawnAcc -= 1f;
            boolean first = rng.nextBoolean();
            float tx = first ? s1TipX : s2TipX;
            float ty = first ? s1TipY : s2TipY;
            for (int i = 0; i < MAX_SPARKLER_SPARKS; i++) {
                if (spActive[i]) continue;
                float a = rng.nextFloat() * 6.283f;
                float spd = dp * (65f + rng.nextFloat() * 140f);
                spActive[i] = true;
                spX[i] = tx;
                spY[i] = ty;
                spVx[i] = (float) Math.cos(a) * spd;
                spVy[i] = (float) Math.sin(a) * spd - dp * 18f;
                spMaxLife[i] = 0.22f + rng.nextFloat() * 0.34f;
                spLife[i] = spMaxLife[i];
                float r = rng.nextFloat();
                spColor[i] = r < 0.48f ? 0xFFFFFDE7 : (r < 0.82f ? 0xFFFFD54F : 0xFFFF9100);
                break;
            }
        }

        // Update & draw sharp needle sparks with crackling tails
        float g = dp * 190f;
        for (int i = 0; i < MAX_SPARKLER_SPARKS; i++) {
            if (!spActive[i]) continue;
            spLife[i] -= dt;
            if (spLife[i] <= 0f) {
                spActive[i] = false;
                continue;
            }
            spVy[i] += g * dt;
            spX[i] += spVx[i] * dt;
            spY[i] += spVy[i] * dt;
            float frac = Math.max(0f, Math.min(1f, spLife[i] / spMaxLife[i]));
            int alpha = Math.round(frac * 255f);
            float tx = spX[i] - spVx[i] * 0.045f;
            float ty = spY[i] - spVy[i] * 0.045f;
            strokePaint.setColor((spColor[i] & 0x00FFFFFF) | (alpha << 24));
            strokePaint.setStrokeWidth(Math.max(1.0f, dp * 1.7f * frac));
            canvas.drawLine(spX[i], spY[i], tx, ty, strokePaint);
            // Tiny crackle star tip on fresh bright sparks
            if (frac > 0.65f && (i & 3) == 0) {
                fillPaint.setColor((0x00FFFFFF) | (alpha << 24));
                canvas.drawCircle(spX[i], spY[i], dp * 1.8f, fillPaint);
            }
        }
    }

    private void drawSingleSparklerStick(Canvas canvas, float dp, float elapsedSec,
                                         float baseX, float baseY, float tipX, float tipY, float phase) {
        // Dark steel wire handle (lower 42%)
        float coatStartX = baseX + (tipX - baseX) * 0.42f;
        float coatStartY = baseY + (tipY - baseY) * 0.42f;
        strokePaint.setColor(0xFF454B54);
        strokePaint.setStrokeWidth(dp * 2.2f);
        canvas.drawLine(baseX, baseY, coatStartX, coatStartY, strokePaint);

        // Textured unburned pyrotechnic coating (middle 53%)
        float collarX = baseX + (tipX - baseX) * 0.94f;
        float collarY = baseY + (tipY - baseY) * 0.94f;
        strokePaint.setColor(0xFF6B6E75);
        strokePaint.setStrokeWidth(dp * 4.8f);
        canvas.drawLine(coatStartX, coatStartY, collarX, collarY, strokePaint);
        strokePaint.setColor(0xFF9EA2AB);
        strokePaint.setStrokeWidth(dp * 1.6f);
        canvas.drawLine(coatStartX, coatStartY, collarX, collarY, strokePaint);

        // Glowing red-orange transition collar right behind the burning core
        strokePaint.setColor(0xFFFF6D00);
        strokePaint.setStrokeWidth(dp * 5.2f);
        canvas.drawLine(collarX, collarY, tipX, tipY, strokePaint);

        // Blazing incandescent halo
        float pulse = 0.82f + 0.28f * (float) Math.sin(elapsedSec * 23f + phase);
        float haloR = dp * 28f * pulse;
        glowPaint.setShader(new RadialGradient(
                tipX, tipY, haloR,
                new int[]{0xFFFFFFFF, 0xCCFFE082, 0x44FF9100, 0x00FF6D00},
                new float[]{0f, 0.24f, 0.58f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(tipX, tipY, haloR, glowPaint);

        // Rapidly jittering 8-point crackling star spikes
        int rays = 8;
        for (int r = 0; r < rays; r++) {
            float a = (float) ((Math.PI * 2.0 * r) / rays + elapsedSec * 2.1f + phase);
            float jitter = 0.65f + 0.65f * (float) Math.abs(Math.sin(elapsedSec * 31f + r * 2.7f + phase));
            float len = dp * 14f * jitter;
            strokePaint.setColor(r % 2 == 0 ? 0xFFFFFFFF : 0xFFFFE082);
            strokePaint.setStrokeWidth(Math.max(1f, dp * (r % 2 == 0 ? 1.8f : 1.1f)));
            canvas.drawLine(tipX, tipY,
                    tipX + (float) Math.cos(a) * len,
                    tipY + (float) Math.sin(a) * len, strokePaint);
        }
        fillPaint.setColor(0xFFFFFFFF);
        canvas.drawCircle(tipX, tipY, dp * 4.4f * pulse, fillPaint);
    }

    // --- Antique Brass Clock Countdown (Nytår Fest!) ---

    private void drawAntiqueClock(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                  String widgetPosition, String widgetSize,
                                  boolean showEdges, String edgeSize) {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);
        int second = now.get(Calendar.SECOND);
        int millis = now.get(Calendar.MILLISECOND);

        boolean isPostMidnight = (month == Calendar.JANUARY && day <= 2);
        long remMs = -1L;
        if (month == Calendar.DECEMBER && day == 31) {
            Calendar midnight = Calendar.getInstance();
            midnight.set(now.get(Calendar.YEAR) + 1, Calendar.JANUARY, 1, 0, 0, 0);
            midnight.set(Calendar.MILLISECOND, 0);
            remMs = Math.max(0L, midnight.getTimeInMillis() - now.getTimeInMillis());
        }
        boolean finalMinute = (remMs >= 0L && remMs <= 60_000L);
        boolean finalTen = (remMs >= 0L && remMs <= 10_000L);

        boolean widgetLeft = widgetPosition != null && widgetPosition.contains("venstre");
        float scale = "Lille".equals(edgeSize) ? 0.72f : ("Stor".equals(edgeSize) ? 1.25f : 1.0f);
        float garlandOffset = showEdges ? Math.min(h * 0.14f, dp * 64f * scale) : dp * 16f;
        float sizeMult = sizeMultiplier(widgetSize);
        float baseDiam = Math.min(w * 0.16f, dp * 116f) * sizeMult;
        if (finalMinute) baseDiam *= 1.12f;
        float r = baseDiam * 0.5f;

        float marginX = Math.max(dp * 18f, w * 0.025f);
        float cx = widgetLeft ? (w - marginX - r) : (marginX + r);
        float cy = garlandOffset + r + dp * 12f;

        // Pulsing warm antique gold aura (intensifies during final 60 seconds!)
        float pulse = finalMinute
                ? (0.85f + 0.30f * (float) Math.sin(elapsedSec * 9f))
                : (0.88f + 0.12f * (float) Math.sin(elapsedSec * 2.1f));
        float haloR = r * (finalMinute ? 1.48f : 1.28f) * pulse;
        glowPaint.setShader(new RadialGradient(
                cx, cy, haloR,
                new int[]{finalMinute ? 0x99FFD54F : 0x55E6BE5C,
                          finalMinute ? 0x44FF9100 : 0x1EFFB74D,
                          0x00000000},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, haloR, glowPaint);

        if (nyClockBitmap != null && !nyClockBitmap.isRecycled()) {
            bitmapPaint.setAlpha(255);
            destRect.set(cx - r, cy - r, cx + r, cy + r);
            canvas.drawBitmap(nyClockBitmap, null, destRect, bitmapPaint);
        } else {
            // Fallback vector antique dial
            fillPaint.setColor(0xFFF6EEDB);
            canvas.drawCircle(cx, cy, r * 0.90f, fillPaint);
            strokePaint.setColor(0xFFD4AF37);
            strokePaint.setStrokeWidth(dp * 4f);
            canvas.drawCircle(cx, cy, r * 0.90f, strokePaint);
        }

        // Live animated antique hands using exact current time
        float secSmooth = second + millis / 1000f;
        float minSmooth = minute + secSmooth / 60f;
        float hourSmooth = (hour % 12) + minSmooth / 60f;

        // Hour hand (ornate dark bronze)
        float hAng = (float) Math.toRadians(hourSmooth * 30f - 90f);
        strokePaint.setColor(0xFF1E1A16);
        strokePaint.setStrokeWidth(Math.max(2.6f, r * 0.085f));
        canvas.drawLine(cx - (float) Math.cos(hAng) * r * 0.12f,
                        cy - (float) Math.sin(hAng) * r * 0.12f,
                        cx + (float) Math.cos(hAng) * r * 0.44f,
                        cy + (float) Math.sin(hAng) * r * 0.44f, strokePaint);

        // Minute hand (slender antique dark bronze)
        float mAng = (float) Math.toRadians(minSmooth * 6f - 90f);
        strokePaint.setColor(0xFF1E1A16);
        strokePaint.setStrokeWidth(Math.max(1.8f, r * 0.056f));
        canvas.drawLine(cx - (float) Math.cos(mAng) * r * 0.14f,
                        cy - (float) Math.sin(mAng) * r * 0.14f,
                        cx + (float) Math.cos(mAng) * r * 0.62f,
                        cy + (float) Math.sin(mAng) * r * 0.62f, strokePaint);

        // Second hand (gold-crimson slender sweep)
        float sAng = (float) Math.toRadians(secSmooth * 6f - 90f);
        strokePaint.setColor(0xFFC62828);
        strokePaint.setStrokeWidth(Math.max(1.2f, r * 0.028f));
        canvas.drawLine(cx - (float) Math.cos(sAng) * r * 0.18f,
                        cy - (float) Math.sin(sAng) * r * 0.18f,
                        cx + (float) Math.cos(sAng) * r * 0.68f,
                        cy + (float) Math.sin(sAng) * r * 0.68f, strokePaint);

        // Center antique brass cap
        fillPaint.setColor(0xFFE6BE5C);
        canvas.drawCircle(cx, cy, Math.max(2.5f, r * 0.07f), fillPaint);
        fillPaint.setColor(0xFF3E2F1A);
        canvas.drawCircle(cx, cy, Math.max(1.2f, r * 0.03f), fillPaint);

        // Label beneath the clock: dramatic 10..1 final countdown or crisp time pill
        float pillW = Math.max(dp * 86f, r * 1.48f);
        float pillH = dp * 24f;
        float pillTop = cy + r + dp * 8f;
        if (finalTen && remMs > 0L) {
            int secsLeft = Math.max(1, (int) Math.ceil(remMs / 1000.0));
            String bigNum = String.valueOf(secsLeft);
            float pop = 1.0f + 0.22f * ((remMs % 1000L) / 1000f);
            serifTextPaint.setTextSize(dp * 44f * pop);
            serifTextPaint.setColor(0xAA000000);
            canvas.drawText(bigNum, cx + dp * 2f, pillTop + dp * 38f + dp * 2f, serifTextPaint);
            serifTextPaint.setColor(0xFFFFE082);
            canvas.drawText(bigNum, cx, pillTop + dp * 38f, serifTextPaint);
        } else {
            String lbl = isPostMidnight
                    ? "GODT NYTÅR!"
                    : String.format(Locale.US, "%02d:%02d:%02d", hour, minute, second);
            rect.set(cx - pillW * 0.5f, pillTop, cx + pillW * 0.5f, pillTop + pillH);
            fillPaint.setColor(0xB80E1320);
            canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, fillPaint);
            strokePaint.setColor(0xAAE6BE5C);
            strokePaint.setStrokeWidth(Math.max(1f, dp * 1.2f));
            canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, strokePaint);
            textPaint.setColor(isPostMidnight ? 0xFFFFE082 : 0xFFFFFFFF);
            textPaint.setTextSize(pillH * (isPostMidnight ? 0.44f : 0.54f));
            float ty = pillTop + pillH * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f;
            canvas.drawText(lbl, cx, ty, textPaint);
        }
    }

    // --- Animated Clinking Champagne Flutes Toast (around midnight & manual preview) ---

    private void drawChampagneToast(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                    String widgetPosition, boolean forcedMode) {
        if (nyChampagneBitmap == null || nyChampagneBitmap.isRecycled()) return;
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);

        boolean midnightWindow = (month == Calendar.DECEMBER && day == 31 && hour == 23 && minute >= 45)
                || (month == Calendar.JANUARY && day == 1 && hour < 2);
        if (!forcedMode && !midnightWindow) return;

        boolean widgetLeft = widgetPosition != null && widgetPosition.contains("venstre");
        float glassH = Math.min(h * 0.22f, dp * 136f);
        float glassW = glassH * (nyChampagneBitmap.getWidth() / Math.max(1f, (float) nyChampagneBitmap.getHeight()));

        // Place gently inward from the lower corner opposite the bordbombe
        float anchorX = widgetLeft ? (w * 0.78f) : (w * 0.22f);
        float anchorY = h - dp * 26f - glassH * 0.5f;

        // Smooth 5.5s clink cycle: glide in -> clink flash -> pull back
        float cycle = (elapsedSec % 5.5f) / 5.5f;
        float approach;
        if (cycle < 0.30f) {
            float t = cycle / 0.30f;
            approach = t * t * (3f - 2f * t);
        } else if (cycle < 0.42f) {
            approach = 1f;
        } else if (cycle < 0.75f) {
            float t = (cycle - 0.42f) / 0.33f;
            approach = 1f - (t * t * (3f - 2f * t));
        } else {
            approach = 0f;
        }

        float floatY = (float) Math.sin(elapsedSec * 1.6f) * dp * 4.5f;
        float halfSep = dp * (36f - 18f * approach);
        float extraTilt = 5.5f * approach;

        bitmapPaint.setAlpha(248);

        // Left champagne flute (tilted right toward center)
        canvas.save();
        canvas.translate(anchorX - halfSep, anchorY + floatY);
        canvas.rotate(extraTilt);
        destRect.set(-glassW * 0.5f, -glassH * 0.5f, glassW * 0.5f, glassH * 0.5f);
        canvas.drawBitmap(nyChampagneBitmap, null, destRect, bitmapPaint);
        canvas.restore();

        // Right champagne flute (horizontally mirrored, tilted left toward center)
        canvas.save();
        canvas.translate(anchorX + halfSep, anchorY + floatY);
        canvas.scale(-1f, 1f);
        canvas.rotate(extraTilt);
        destRect.set(-glassW * 0.5f, -glassH * 0.5f, glassW * 0.5f, glassH * 0.5f);
        canvas.drawBitmap(nyChampagneBitmap, null, destRect, bitmapPaint);
        canvas.restore();

        // Golden sparkle burst at the clink moment!
        if (cycle >= 0.28f && cycle <= 0.58f) {
            float bt = (cycle - 0.28f) / 0.30f;
            float alphaFrac = (float) Math.sin(bt * Math.PI);
            float clinkX = anchorX;
            float clinkY = anchorY + floatY - glassH * 0.36f;
            float haloR = dp * (22f + 26f * bt);
            int a = Math.round(235f * alphaFrac);
            glowPaint.setShader(new RadialGradient(
                    clinkX, clinkY, haloR,
                    new int[]{(0x00FFFFFF) | (a << 24),
                              (0x00FFE082) | ((a / 2) << 24),
                              0x00FFD54F},
                    new float[]{0f, 0.40f, 1f},
                    Shader.TileMode.CLAMP));
            canvas.drawCircle(clinkX, clinkY, haloR, glowPaint);

            strokePaint.setColor((0x00FFF8E1) | (a << 24));
            strokePaint.setStrokeWidth(Math.max(1.2f, dp * 1.9f * alphaFrac));
            float rayLen = dp * (12f + 18f * bt);
            for (int k = 0; k < 8; k++) {
                float ang = (float) (k * Math.PI * 0.25 + bt * 0.3f);
                float rl = (k % 2 == 0) ? rayLen : rayLen * 0.55f;
                canvas.drawLine(clinkX, clinkY,
                        clinkX + (float) Math.cos(ang) * rl,
                        clinkY + (float) Math.sin(ang) * rl, strokePaint);
            }
        }
    }

    // --- Animated Luxury Gold "HAPPY NEW YEAR" / "GODT NYTÅR YYYY" Banner ---

    private void drawHappyNewYearBanner(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                        boolean showEdges, String edgeSize, boolean forcedMode) {
        Calendar now = Calendar.getInstance();
        int month = now.get(Calendar.MONTH);
        int day = now.get(Calendar.DAY_OF_MONTH);
        int year = now.get(Calendar.YEAR);
        int targetYear = (month == Calendar.DECEMBER) ? (year + 1) : year;
        boolean isMidnightParty = (month == Calendar.JANUARY && day <= 2);

        float alphaFrac = 1.0f;
        if (!forcedMode && !isMidnightParty) {
            // Dec 31 daytime/evening: gracefully fade in for ~9s every ~22s
            float cyc = elapsedSec % 22f;
            if (cyc > 11f) return;
            if (cyc < 1.8f) alphaFrac = cyc / 1.8f;
            else if (cyc > 9.2f) alphaFrac = (11f - cyc) / 1.8f;
            else alphaFrac = 1.0f;
        }
        int alpha = Math.max(0, Math.min(255, Math.round(alphaFrac * 255f)));
        if (alpha < 6) return;

        float scale = "Lille".equals(edgeSize) ? 0.72f : ("Stor".equals(edgeSize) ? 1.25f : 1.0f);
        float topY = showEdges ? Math.min(h * 0.17f, dp * 86f * scale) : dp * 46f;
        float floatY = (float) Math.sin(elapsedSec * 1.4f) * dp * 3.0f;
        float breathe = 1.0f + 0.025f * (float) Math.sin(elapsedSec * 2.1f);
        float cx = w * 0.5f;
        float baseY = topY + dp * 42f + floatY;

        String mainText = "HAPPY NEW YEAR";
        String subText = "GODT NYTÅR " + targetYear;
        float mainSize = Math.min(w * 0.056f, dp * 46f) * breathe;
        float subSize = mainSize * 0.44f;

        // Soft ambient glow behind lettering
        glowPaint.setShader(new RadialGradient(
                cx, baseY - mainSize * 0.25f, mainSize * 5.2f,
                new int[]{(0x00FFD54F) | (Math.round(alpha * 0.22f) << 24),
                          (0x00000000)},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, baseY - mainSize * 0.25f, mainSize * 5.2f, glowPaint);

        // Drop shadow pass
        serifTextPaint.setShader(null);
        serifTextPaint.setTextSize(mainSize);
        serifTextPaint.setColor((0x00000000) | (Math.round(alpha * 0.75f) << 24));
        canvas.drawText(mainText, cx + dp * 2.2f, baseY + dp * 2.4f, serifTextPaint);

        // Live sweeping metallic champagne-gold-white gradient shimmer across the letters
        float shimmerSpan = mainSize * 9.5f;
        float shimmerPos = ((elapsedSec * 0.34f) % 1.6f) - 0.3f;
        float gLeft = cx - shimmerSpan * 0.5f + shimmerSpan * shimmerPos;
        serifTextPaint.setShader(new LinearGradient(
                gLeft - mainSize * 2.2f, baseY - mainSize,
                gLeft + mainSize * 2.2f, baseY,
                new int[]{
                        (0x00C99A2E) | (alpha << 24),
                        (0x00FFE082) | (alpha << 24),
                        (0x00FFFFFF) | (alpha << 24),
                        (0x00FFD54F) | (alpha << 24),
                        (0x00C99A2E) | (alpha << 24)
                },
                new float[]{0f, 0.32f, 0.50f, 0.68f, 1f},
                Shader.TileMode.CLAMP));
        canvas.drawText(mainText, cx, baseY, serifTextPaint);
        serifTextPaint.setShader(null);

        // Elegant Danish subtitle below
        float subY = baseY + subSize * 1.28f;
        textPaint.setTextSize(subSize);
        textPaint.setColor((0x00000000) | (Math.round(alpha * 0.70f) << 24));
        canvas.drawText(subText, cx + dp * 1.4f, subY + dp * 1.4f, textPaint);
        textPaint.setColor((0x00FFF3C4) | (alpha << 24));
        canvas.drawText(subText, cx, subY, textPaint);

        // 4 subtle twinkling star glints framing the animated headline
        float halfW = serifTextPaint.measureText(mainText) * 0.52f;
        for (int i = 0; i < 4; i++) {
            float sx = (i % 2 == 0) ? (cx - halfW - dp * 14f) : (cx + halfW + dp * 14f);
            float sy = (i < 2) ? (baseY - mainSize * 0.65f) : (baseY + dp * 4f);
            float tw = 0.45f + 0.55f * (float) Math.sin(elapsedSec * 3.8f + i * 1.6f);
            float sr = dp * (5.5f + 3.5f * tw);
            strokePaint.setColor((0x00FFF8E1) | (Math.round(alpha * tw) << 24));
            strokePaint.setStrokeWidth(Math.max(1f, dp * 1.3f));
            canvas.drawLine(sx - sr, sy, sx + sr, sy, strokePaint);
            canvas.drawLine(sx, sy - sr, sx, sy + sr, strokePaint);
        }
    }

    // --- Year-Round Countdown Card (Birthday / Anniversary / Event) ---

    private void drawCountdownCard(Canvas canvas, int w, int h, float dp, float elapsedSec,
                                   int theme, String pos, String sizeStr,
                                   int offsetX, int offsetY, boolean isCelebrationDay) {
        float sizeMult = sizeMultiplier(sizeStr);
        float cardW = Math.min(w * 0.44f, dp * 210f) * sizeMult;
        float cardH = dp * 108f * sizeMult;
        float offX = offsetX * dp;
        float offY = offsetY * dp;
        float leftX = anchorLeftX(w, cardW, offX, pos);
        float bottomY = anchorBottomY(h, cardH, offY, pos);
        float topY = bottomY - cardH;
        float cx = leftX + cardW * 0.5f;

        // Rounded frosted dark-glass card
        rect.set(leftX, topY, leftX + cardW, bottomY);
        int bgColor = theme == THEME_BIRTHDAY ? 0xC21D1426
                : (theme == THEME_ANNIVERSARY ? 0xC228141A : 0xC2101A28);
        int borderColor = theme == THEME_BIRTHDAY ? 0xAAFF80AB
                : (theme == THEME_ANNIVERSARY ? 0xAAFFD54F : 0xAA64B5F6);
        fillPaint.setColor(bgColor);
        canvas.drawRoundRect(rect, dp * 16f, dp * 16f, fillPaint);
        strokePaint.setColor(borderColor);
        strokePaint.setStrokeWidth(Math.max(1f, dp * 1.5f));
        canvas.drawRoundRect(rect, dp * 16f, dp * 16f, strokePaint);

        // Vector icon at top center of card
        float iconCy = topY + cardH * 0.31f;
        if (theme == THEME_BIRTHDAY) {
            drawMiniBirthdayCake(canvas, cx, iconCy, dp * sizeMult, elapsedSec);
        } else if (theme == THEME_ANNIVERSARY) {
            drawMiniWeddingRings(canvas, cx, iconCy, dp * sizeMult);
        } else {
            drawMiniEventStar(canvas, cx, iconCy, dp * sizeMult, elapsedSec);
        }

        // Resolve title & subtitle from HA countdown data (or preview fallback)
        String title;
        String subtitle;
        if (hasCountdown && !cdTitle.isEmpty()) {
            title = cdTitle;
            subtitle = buildCountdownSubtitle(theme);
        } else if (theme == THEME_BIRTHDAY) {
            title = "Fødselsdag!";
            subtitle = "Tilføj en mærkedag i HA";
        } else if (theme == THEME_ANNIVERSARY) {
            title = "Bryllupsdag!";
            subtitle = "Tilføj en mærkedag i HA";
        } else {
            title = "Mærkedag";
            subtitle = "Tilføj en mærkedag i HA";
        }

        if (title.length() > 26) title = title.substring(0, 25) + "…";
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setTextSize(dp * 15f * Math.max(0.8f, sizeMult * 0.92f));
        canvas.drawText(title, cx, topY + cardH * 0.67f, textPaint);

        subTextPaint.setColor(isCelebrationDay ? 0xFFFFE082 : 0xDDE0E0E0);
        subTextPaint.setTextSize(dp * 12f * Math.max(0.8f, sizeMult * 0.92f));
        canvas.drawText(subtitle, cx, topY + cardH * 0.87f, subTextPaint);
    }

    private String buildCountdownSubtitle(int theme) {
        String when;
        if (cdDays <= 0) {
            when = "I dag!";
        } else if (cdDays == 1) {
            when = "I morgen";
        } else {
            when = "Om " + cdDays + " dage";
        }
        if (cdYears > 0) {
            if (theme == THEME_BIRTHDAY) {
                return (cdDays <= 0 ? "Tillykke med de " + cdYears + " år!" : when + " • " + cdYears + " år");
            }
            if (theme == THEME_ANNIVERSARY) {
                String milestone = danishAnniversaryName(cdYears);
                String yrPart = cdYears + " år" + (milestone != null ? " (" + milestone + ")" : "");
                return when + " • " + yrPart;
            }
            return when + " • " + cdYears + " år";
        }
        return when;
    }

    private static String danishAnniversaryName(int years) {
        switch (years) {
            case 1: return "Papir";
            case 2: return "Bomuld";
            case 3: return "Læder";
            case 5: return "Træ";
            case 10: return "Tin";
            case 12: return "Kobber";
            case 15: return "Krystal";
            case 20: return "Porcelæn";
            case 25: return "Sølvbryllup";
            case 30: return "Perle";
            case 35: return "Koral";
            case 40: return "Rubin";
            case 50: return "Guldbryllup";
            case 60: return "Diamant";
            default: return null;
        }
    }

    private void drawMiniBirthdayCake(Canvas canvas, float cx, float cy, float dp, float elapsedSec) {
        // Plate
        fillPaint.setColor(0xFFE0E0E0);
        rect.set(cx - dp * 22f, cy + dp * 12f, cx + dp * 22f, cy + dp * 15f);
        canvas.drawRoundRect(rect, dp * 2f, dp * 2f, fillPaint);
        // Bottom tier
        fillPaint.setColor(0xFFFF80AB);
        rect.set(cx - dp * 17f, cy + dp * 1f, cx + dp * 17f, cy + dp * 12f);
        canvas.drawRoundRect(rect, dp * 3f, dp * 3f, fillPaint);
        // Top tier
        fillPaint.setColor(0xFFFFD54F);
        rect.set(cx - dp * 12f, cy - dp * 8f, cx + dp * 12f, cy + dp * 2f);
        canvas.drawRoundRect(rect, dp * 3f, dp * 3f, fillPaint);
        // Icing
        fillPaint.setColor(0xFFFFFFFF);
        rect.set(cx - dp * 12f, cy - dp * 9f, cx + dp * 12f, cy - dp * 4f);
        canvas.drawRoundRect(rect, dp * 3f, dp * 3f, fillPaint);
        // 3 candles + flickering flames
        for (int i = -1; i <= 1; i++) {
            float x = cx + i * dp * 6.5f;
            fillPaint.setColor(0xFF40C4FF);
            canvas.drawRect(x - dp * 1.3f, cy - dp * 16f, x + dp * 1.3f, cy - dp * 8f, fillPaint);
            float flick = (float) Math.sin(elapsedSec * 9f + i * 2.1f) * dp * 1.0f;
            fillPaint.setColor(0xFFFFD740);
            canvas.drawCircle(x + flick * 0.4f, cy - dp * 18.5f, dp * 2.3f, fillPaint);
        }
    }

    private void drawMiniWeddingRings(Canvas canvas, float cx, float cy, float dp) {
        strokePaint.setColor(0xFFFFD54F);
        strokePaint.setStrokeWidth(dp * 3.0f);
        canvas.drawCircle(cx - dp * 7.5f, cy + dp * 2f, dp * 10.5f, strokePaint);
        strokePaint.setColor(0xFFFFECB3);
        canvas.drawCircle(cx + dp * 7.5f, cy + dp * 2f, dp * 10.5f, strokePaint);
        // Tiny rose heart above rings
        canvas.save();
        canvas.translate(cx, cy - dp * 10f);
        fillPaint.setColor(0xFFFF8A80);
        drawHeartPath(dp * 7f);
        canvas.drawPath(path, fillPaint);
        canvas.restore();
    }

    private void drawMiniEventStar(Canvas canvas, float cx, float cy, float dp, float elapsedSec) {
        float pulse = 1.0f + 0.08f * (float) Math.sin(elapsedSec * 3.2f);
        path.reset();
        int spikes = 5;
        float outerR = dp * 15f * pulse;
        float innerR = outerR * 0.46f;
        for (int i = 0; i < spikes * 2; i++) {
            float r = (i % 2 == 0) ? outerR : innerR;
            double a = -Math.PI / 2.0 + i * Math.PI / spikes;
            float x = cx + (float) Math.cos(a) * r;
            float y = cy + (float) Math.sin(a) * r;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        path.close();
        fillPaint.setColor(0xFFFFD54F);
        canvas.drawPath(path, fillPaint);
    }

    // --- Helpers ---

    private static float sizeMultiplier(String sizeStr) {
        if ("Lille".equals(sizeStr)) return 0.78f;
        if ("Stor".equals(sizeStr)) return 1.24f;
        if ("Ekstra stor".equals(sizeStr)) return 1.48f;
        return 1.0f;
    }

    private static float anchorLeftX(int w, float itemW, float offX, String pos) {
        if ("Nederst venstre".equals(pos) || "Øverst venstre".equals(pos)) return offX;
        if ("Nederst midt".equals(pos)) return (w - itemW) * 0.5f;
        return w - itemW - offX;
    }

    private static float anchorBottomY(int h, float itemH, float offY, String pos) {
        if ("Øverst højre".equals(pos) || "Øverst venstre".equals(pos)) return offY + itemH;
        return h - offY;
    }

    private static String formatCountdownMs(long remMs) {
        long totalSec = Math.max(0L, remMs / 1000L);
        long days = totalSec / 86400L;
        long hours = (totalSec % 86400L) / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (days > 0) {
            return String.format(Locale.ROOT, "%dd %02dt %02dm", days, hours, mins);
        }
        return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, mins, secs);
    }
}
