package com.cats22.covernotifier;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.text.TextPaint;

import java.util.Locale;

/**
 * LABIRYNT '97 / MAZE '97 — Accelerometer Tilt-Ball Labyrinth for the 128x128 Cat S22 Flip Cover Screen!
 *
 * Uses the exact verified Cat S22 Flip cover accelerometer axes (+gx = right, +gy = down).
 *  - Tilt phone          : Roll steel ball through the USPF-97 CRT maze, avoiding crimson trap holes!
 *  - Vol+ / Vol-         : Switch level (1..6)
 *  - Short Yellow        : Recalibrate flat zero & reset ball (lets you play at any comfortable angle!)
 *  - Long Yellow         : Return to Cover Menu
 */
public class CoverMazeEngine {
    private static final String PREFS = "cover_maze_prefs";
    private static final String KEY_BEST_LVL = "best_lvl";

    public static final int NUM_LEVELS = 6;
    private static final float BALL_R = 2.8f;
    private static final float HOLE_R = 3.7f;
    private static final float GOAL_R = 5.4f;

    // Playfield bounds (below 14px top HUD bar)
    private static final float MIN_X = 3f, MAX_X = 125f, MIN_Y = 17f, MAX_Y = 125f;

    private static final int STATE_PLAYING = 0;
    private static final int STATE_FALLING = 1;
    private static final int STATE_WIN = 2;

    public static volatile int level = 1;
    public static volatile int bestLevel = 1;
    public static volatile int tries = 1;
    private static int state = STATE_PLAYING;

    private static float bx = 14f, by = 28f;
    private static float vx = 0f, vy = 0f;
    private static float fallX = 0f, fallY = 0f;
    private static float animTimer = 0f;
    private static float levelElapsedSec = 0f;
    private static long lastStepMs = 0L;
    private static long lastBumpHapticMs = 0L;

    // Accelerometer + optional zero-tilt calibration
    private static SensorManager sm = null;
    private static boolean active = false;
    private static volatile float gx = 0f, gy = 0f;
    private static volatile float calX = 0f, calY = 0f;
    private static float calFlashTimer = 0f;

    // Current level geometry
    private static float startX = 14f, startY = 28f;
    private static float goalX = 112f, goalY = 112f;
    private static float[][] walls = new float[0][]; // each: {l, t, r, b}
    private static float[][] holes = new float[0][]; // each: {x, y}
    private static Context appCtx = null;

    private static final SensorEventListener accelListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values.length < 2) return;
            float ax = event.values[0];
            float ay = event.values[1];
            // Verified Cat S22 Flip cover screen orientation: +gx = right, +gy = down
            gx = gx * 0.78f + (-ax) * 0.22f;
            gy = gy * 0.78f + ay * 0.22f;
        }

        @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    public static void start(Context ctx) {
        if (ctx != null) {
            appCtx = ctx.getApplicationContext();
            bestLevel = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_BEST_LVL, 1);
        }
        if (walls.length == 0) {
            loadLevel(level);
        }
        lastStepMs = SystemClock.uptimeMillis();
        if (active || appCtx == null) return;
        sm = (SensorManager) appCtx.getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) {
            Sensor acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (acc != null) {
                sm.registerListener(accelListener, acc, SensorManager.SENSOR_DELAY_GAME);
                active = true;
            }
        }
    }

    public static void stop() {
        if (active && sm != null) {
            try { sm.unregisterListener(accelListener); } catch (Exception ignored) {}
        }
        active = false;
        lastStepMs = 0L;
    }

    /** Short Yellow: sets current tilt angle as neutral flat zero & resets ball cleanly! */
    public static void calibrateAndReset(Context ctx) {
        if (ctx != null) appCtx = ctx.getApplicationContext();
        calX = gx;
        calY = gy;
        calFlashTimer = 0.9f;
        if (state == STATE_WIN) {
            nextLevel();
        } else {
            resetBall();
        }
    }

    public static void changeLevel(int delta) {
        level = ((level - 1 + delta) % NUM_LEVELS + NUM_LEVELS) % NUM_LEVELS + 1;
        tries = 1;
        loadLevel(level);
    }

    private static void nextLevel() {
        level = (level % NUM_LEVELS) + 1;
        if (level > bestLevel) {
            bestLevel = level;
            if (appCtx != null) {
                appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_BEST_LVL, bestLevel).apply();
            }
        }
        tries = 1;
        loadLevel(level);
    }

    private static void resetBall() {
        bx = startX;
        by = startY;
        vx = 0f;
        vy = 0f;
        state = STATE_PLAYING;
        animTimer = 0f;
        lastStepMs = SystemClock.uptimeMillis();
    }

    private static void loadLevel(int lvl) {
        levelElapsedSec = 0f;
        switch (lvl) {
            case 1: // Beginner S-Corridor (28px wide lanes, holes tucked to one side -> >=18px clear path!)
                startX = 14; startY = 31;
                goalX = 112; goalY = 111;
                walls = new float[][]{
                        {3, 47, 94, 52},
                        {34, 85, 125, 90}
                };
                holes = new float[][]{
                        {56, 23}, {118, 68}, {60, 79}, {20, 118}
                };
                break;

            case 2: // Zigzag Vault (23-26px lanes, holes tucked on alternating walls!)
                startX = 13; startY = 29;
                goalX = 113; goalY = 114;
                walls = new float[][]{
                        {3, 42, 98, 46},
                        {28, 69, 125, 73},
                        {3, 96, 98, 100}
                };
                holes = new float[][]{
                        {48, 22}, {78, 37}, {76, 52}, {48, 64}, {48, 79}, {78, 91}, {72, 119}
                };
                break;

            case 3: // Inward Spiral Vault (every lane >=20px, holes hugged to outer corners!)
                startX = 14; startY = 27;
                goalX = 64; goalY = 72;
                walls = new float[][]{
                        {26, 39, 102, 43},
                        {98, 39, 102, 105},
                        {26, 101, 102, 105},
                        {26, 58, 30, 105},
                        {26, 58, 79, 62},
                        {75, 58, 79, 84},
                        {48, 80, 79, 84}
                };
                holes = new float[][]{
                        {64, 22}, {119, 62}, {119, 98}, {64, 120}, {9, 78}, {52, 48}, {92, 74}
                };
                break;

            case 4: // Minefield Checkerboard (wide open room with clean diagonal lanes around traps!)
                startX = 13; startY = 114;
                goalX = 114; goalY = 27;
                walls = new float[][]{
                        {45, 17, 49, 74},
                        {79, 62, 83, 125}
                };
                holes = new float[][]{
                        {10, 86}, {38, 62}, {10, 36}, {38, 23},
                        {64, 34}, {64, 70}, {64, 104},
                        {90, 116}, {118, 86}, {90, 56}, {118, 52}
                };
                break;

            case 5: // Vertical Slalom (22-24px vertical lanes, holes tucked tightly against walls!)
                startX = 14; startY = 114;
                goalX = 115; goalY = 26;
                walls = new float[][]{
                        {28, 42, 32, 125},
                        {56, 17, 60, 98},
                        {84, 42, 88, 125},
                        {106, 17, 110, 94}
                };
                holes = new float[][]{
                        {9, 76}, {22, 54}, {38, 48}, {50, 82},
                        {66, 90}, {78, 52}, {94, 74}, {100, 118}, {119, 68}
                };
                break;

            default: // Level 6: Master USPF Bunker Maze (clean solvable path with >=15px clearance!)
                startX = 13; startY = 26;
                goalX = 114; goalY = 114;
                walls = new float[][]{
                        {25, 17, 29, 74},
                        {25, 70, 65, 74},
                        {49, 39, 53, 74},
                        {49, 39, 102, 43},
                        {98, 39, 102, 90},
                        {3, 96, 77, 100},
                        {73, 62, 77, 100}
                };
                holes = new float[][]{
                        {8, 54}, {8, 88}, {36, 58}, {35, 22},
                        {76, 22}, {119, 54}, {119, 86}, {92, 66},
                        {58, 90}, {34, 119}, {72, 119}
                };
                break;
        }
        resetBall();
    }

    public static void step() {
        long now = SystemClock.uptimeMillis();
        if (lastStepMs == 0L) lastStepMs = now;
        float dt = Math.min(0.045f, Math.max(0.008f, (now - lastStepMs) / 1000f));
        lastStepMs = now;

        if (calFlashTimer > 0f) calFlashTimer -= dt;

        if (state == STATE_FALLING) {
            animTimer += dt;
            bx += (fallX - bx) * Math.min(1f, dt * 14f);
            by += (fallY - by) * Math.min(1f, dt * 14f);
            if (animTimer >= 0.42f) {
                tries++;
                resetBall();
            }
            return;
        }

        if (state == STATE_WIN) {
            animTimer += dt;
            bx += (goalX - bx) * Math.min(1f, dt * 12f);
            by += (goalY - by) * Math.min(1f, dt * 12f);
            if (animTimer >= 1.25f) {
                nextLevel();
            }
            return;
        }

        levelElapsedSec += dt;

        // Calibrated tilt vector with small deadzone for calm flat feel
        float tx = gx - calX;
        float ty = gy - calY;
        float mag = (float) Math.hypot(tx, ty);
        float ax = 0f, ay = 0f;
        if (mag > 0.35f) {
            float eff = (mag - 0.35f) / mag;
            ax = tx * eff * 28f;
            ay = ty * eff * 28f;
        }

        // Subtle rim gravity pull ONLY right on the lip of trap holes (never unfair!)
        for (int i = 0; i < holes.length; i++) {
            float dx = holes[i][0] - bx;
            float dy = holes[i][1] - by;
            float d = (float) Math.hypot(dx, dy);
            if (d < HOLE_R + 1.5f && d > 0.2f) {
                float pull = (1f - d / (HOLE_R + 1.5f)) * 28f;
                ax += (dx / d) * pull;
                ay += (dy / d) * pull;
            }
        }

        // 2 physics substeps for rock-solid wall collisions even at high roll speed
        float subDt = dt * 0.5f;
        for (int s = 0; s < 2; s++) {
            vx = (vx + ax * subDt) * (float) Math.pow(0.24, subDt);
            vy = (vy + ay * subDt) * (float) Math.pow(0.24, subDt);
            float spd = (float) Math.hypot(vx, vy);
            if (spd > 88f) { vx = (vx / spd) * 88f; vy = (vy / spd) * 88f; }

            bx += vx * subDt;
            by += vy * subDt;

            // Outer boundary walls
            boolean hit = false;
            if (bx < MIN_X + BALL_R) { bx = MIN_X + BALL_R; if (vx < -14f) hit = true; vx = -vx * 0.35f; }
            if (bx > MAX_X - BALL_R) { bx = MAX_X - BALL_R; if (vx > 14f) hit = true; vx = -vx * 0.35f; }
            if (by < MIN_Y + BALL_R) { by = MIN_Y + BALL_R; if (vy < -14f) hit = true; vy = -vy * 0.35f; }
            if (by > MAX_Y - BALL_R) { by = MAX_Y - BALL_R; if (vy > 14f) hit = true; vy = -vy * 0.35f; }

            // Inner labyrinth AABB walls (exact closest-point circle collision!)
            for (int w = 0; w < walls.length; w++) {
                float wl = walls[w][0], wt = walls[w][1], wr = walls[w][2], wb = walls[w][3];
                float cx = Math.max(wl, Math.min(bx, wr));
                float cy = Math.max(wt, Math.min(by, wb));
                float dx = bx - cx;
                float dy = by - cy;
                float dSq = dx * dx + dy * dy;
                if (dSq < BALL_R * BALL_R) {
                    float d = (float) Math.sqrt(dSq);
                    float nx, ny, pen;
                    if (d > 0.001f) {
                        nx = dx / d; ny = dy / d; pen = BALL_R - d;
                    } else {
                        nx = 0f; ny = -1f; pen = BALL_R;
                    }
                    bx += nx * pen;
                    by += ny * pen;
                    float vn = vx * nx + vy * ny;
                    if (vn < 0f) {
                        if (vn < -18f) hit = true;
                        vx -= 1.35f * vn * nx;
                        vy -= 1.35f * vn * ny;
                    }
                }
            }

            if (hit && appCtx != null && (now - lastBumpHapticMs) > 120L) {
                lastBumpHapticMs = now;
                RetroSound.hapticTick(appCtx);
            }
        }

        // Check Trap Holes
        for (int i = 0; i < holes.length; i++) {
            float dx = bx - holes[i][0];
            float dy = by - holes[i][1];
            if (dx * dx + dy * dy < (HOLE_R - 0.6f) * (HOLE_R - 0.6f)) {
                state = STATE_FALLING;
                fallX = holes[i][0];
                fallY = holes[i][1];
                animTimer = 0f;
                if (appCtx != null) RetroSound.hapticDismiss(appCtx);
                return;
            }
        }

        // Check Extraction Goal Hole
        float gdx = bx - goalX, gdy = by - goalY;
        if (gdx * gdx + gdy * gdy < (GOAL_R - 0.3f) * (GOAL_R - 0.3f)) {
            state = STATE_WIN;
            animTimer = 0f;
            if (appCtx != null) RetroSound.hapticMenu(appCtx);
        }
    }

    public static void render(Canvas c, Paint fillP, Paint strokeP, TextPaint monoP, Context ctx) {
        final int BG = 0xFF000703, GRID = 0xFF061E0F, GREEN = 0xFF33FF66,
                BRIGHT = 0xFFC8FFD8, DIM = 0xFF105C28, RED = 0xFFFF2A2A, AMBER = 0xFFFACC15;
        boolean en = AppConfig.isEn(ctx);

        fillP.setColor(BG);
        c.drawRect(0, 0, 128, 128, fillP);

        // Subtle tactical CRT grid
        fillP.setColor(GRID);
        for (int g = 18; g < 126; g += 18) {
            c.drawRect(g, 16, g + 1, 126, fillP);
            c.drawRect(2, g, 126, g + 1, fillP);
        }

        // Outer maze border
        strokeP.setColor(GREEN); strokeP.setStrokeWidth(1.5f);
        c.drawRect(MIN_X - 1f, MIN_Y - 1f, MAX_X + 1f, MAX_Y + 1f, strokeP);

        // Labyrinth Walls
        for (int i = 0; i < walls.length; i++) {
            fillP.setColor(0xFF09361B);
            c.drawRect(walls[i][0], walls[i][1], walls[i][2], walls[i][3], fillP);
            strokeP.setColor(GREEN); strokeP.setStrokeWidth(1.0f);
            c.drawRect(walls[i][0], walls[i][1], walls[i][2], walls[i][3], strokeP);
        }

        // Trap Holes (dark pit + crimson warning rim)
        for (int i = 0; i < holes.length; i++) {
            fillP.setColor(0xFF000000);
            c.drawCircle(holes[i][0], holes[i][1], HOLE_R, fillP);
            strokeP.setColor(RED); strokeP.setStrokeWidth(1.1f);
            c.drawCircle(holes[i][0], holes[i][1], HOLE_R, strokeP);
        }

        // Extraction Goal Hole (pulsing green/amber target!)
        boolean pulse = ((SystemClock.uptimeMillis() / 280L) & 1L) == 0;
        fillP.setColor(0xFF062914);
        c.drawCircle(goalX, goalY, GOAL_R, fillP);
        strokeP.setColor(pulse ? AMBER : BRIGHT); strokeP.setStrokeWidth(1.4f);
        c.drawCircle(goalX, goalY, GOAL_R, strokeP);
        fillP.setColor(pulse ? BRIGHT : GREEN);
        c.drawCircle(goalX, goalY, 1.8f, fillP);

        // Steel / Phosphor Ball (shrinks into pit when falling!)
        float drawR = BALL_R;
        if (state == STATE_FALLING) {
            drawR = Math.max(0.5f, BALL_R * (1f - animTimer / 0.42f));
        } else if (state == STATE_WIN) {
            drawR = Math.max(0.8f, BALL_R * (1f - animTimer / 1.25f));
        }
        // Soft shadow
        fillP.setColor(0x66000000);
        c.drawCircle(bx + 1.1f, by + 1.2f, drawR, fillP);
        // Main ball body
        fillP.setColor(state == STATE_FALLING ? RED : BRIGHT);
        c.drawCircle(bx, by, drawR, fillP);
        // Specular highlight dot
        if (drawR > 1.8f) {
            fillP.setColor(0xFFFFFFFF);
            c.drawCircle(bx - 1.0f, by - 1.0f, 1.1f, fillP);
        }

        // Top HUD bar (y: 0..14)
        fillP.setColor(0xEE000804); c.drawRect(0, 0, 128, 14, fillP);
        fillP.setColor(DIM); c.drawRect(0, 14, 128, 15, fillP);
        monoP.setFakeBoldText(true); monoP.setTextSize(8f);
        monoP.setTextAlign(Paint.Align.LEFT); monoP.setColor(GREEN);
        c.drawText((en ? "L" : "P") + level + "/" + NUM_LEVELS, 3, 10.5f, monoP);

        monoP.setTextAlign(Paint.Align.CENTER);
        monoP.setColor(calFlashTimer > 0f ? AMBER : BRIGHT);
        if (calFlashTimer > 0f) {
            c.drawText(en ? "ZERO OK" : "ZERO OK", 64, 10.5f, monoP);
        } else {
            int sec = (int) levelElapsedSec;
            c.drawText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60), 64, 10.5f, monoP);
        }

        monoP.setTextAlign(Paint.Align.RIGHT); monoP.setColor(AMBER);
        c.drawText("●0", 125, 10.5f, monoP);

        // Win overlay
        if (state == STATE_WIN) {
            fillP.setColor(0xDD00160A); c.drawRect(14, 46, 114, 86, fillP);
            strokeP.setColor(AMBER); strokeP.setStrokeWidth(1.3f); c.drawRect(14, 46, 114, 86, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setTextSize(10.5f); monoP.setColor(BRIGHT);
            c.drawText((en ? "LEVEL " : "POZIOM ") + level + " OK!", 64, 63, monoP);
            monoP.setTextSize(8f); monoP.setColor(AMBER);
            c.drawText((en ? "TRIES: " : "PRÓBY: ") + tries, 64, 77, monoP);
        }

        // Subtle CRT scanlines
        fillP.setColor(0x1A000000);
        for (int y = 16; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, fillP);
    }
}
