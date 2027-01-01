package com.cats22.covernotifier;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.text.TextPaint;

import java.util.Locale;
import java.util.Random;

/**
 * ESCAPE '97 (Classic Crisp v1 Edition) — Retro USPF-97 CRT Rooftop Platformer for Cat S22 Flip!
 *  - Hold Vol- (Top-Left)   : Run LEFT
 *  - Hold Vol+ (Top-Right)  : Run RIGHT
 *  - Press Yellow (Bottom)  : Instant JUMP + Double Jump (variable jump height!)
 *  - Hold Yellow (750ms)    : Return to Cover Menu
 */
public class CoverPlatformerEngine {
    private static final String PREFS = "cover_platformer_prefs";
    private static final String KEY_BEST = "best_score";

    public static final int STATE_TITLE = 0;
    public static final int STATE_PLAYING = 1;
    public static final int STATE_SECTOR_CLEAR = 2;
    public static final int STATE_GAME_OVER = 3;

    public static volatile boolean leftHeld = false;
    public static volatile boolean rightHeld = false;

    public static volatile int state = STATE_TITLE;
    public static volatile int score = 0;
    public static volatile int highScore = 0;
    public static volatile int sector = 1;
    public static volatile int lives = 3;
    public static volatile int tapesCollected = 0;

    private static float px = 18f, py = 76f;
    private static float vx = 0f, vy = 0f;
    private static final float PW = 7f, PH = 9f;
    private static boolean onGround = false;
    private static int facing = 1;
    private static int airJumpsLeft = 1;
    private static float coyoteTimer = 0f;
    private static float jumpBufferTimer = 0f;
    private static float invulnTimer = 0f;
    private static float animPhase = 0f;
    private static float stateTimer = 0f;

    private static float camX = 0f;
    private static float levelEndX = 520f;

    private static final int MAX_PLATS = 24;
    private static final float[] platX = new float[MAX_PLATS];
    private static final float[] platY = new float[MAX_PLATS];
    private static final float[] platW = new float[MAX_PLATS];
    private static final float[] platH = new float[MAX_PLATS];
    private static final float[] platAmp = new float[MAX_PLATS];
    private static final float[] platSpd = new float[MAX_PLATS];
    private static final float[] platBaseX = new float[MAX_PLATS];
    private static int platCount = 0;

    private static final int MAX_SPIKES = 14;
    private static final float[] spkX = new float[MAX_SPIKES];
    private static final float[] spkY = new float[MAX_SPIKES];
    private static int spkCount = 0;

    private static final int MAX_TAPES = 18;
    private static final float[] tapeX = new float[MAX_TAPES];
    private static final float[] tapeY = new float[MAX_TAPES];
    private static final boolean[] tapeTaken = new boolean[MAX_TAPES];
    private static int tapeCount = 0;

    private static final int MAX_DRONES = 10;
    private static final float[] drX = new float[MAX_DRONES];
    private static final float[] drY = new float[MAX_DRONES];
    private static final float[] drMin = new float[MAX_DRONES];
    private static final float[] drMax = new float[MAX_DRONES];
    private static final float[] drDir = new float[MAX_DRONES];
    private static final boolean[] drAlive = new boolean[MAX_DRONES];
    private static int drCount = 0;

    private static final int MAX_PARTS = 24;
    private static final float[] ptX = new float[MAX_PARTS];
    private static final float[] ptY = new float[MAX_PARTS];
    private static final float[] ptVx = new float[MAX_PARTS];
    private static final float[] ptVy = new float[MAX_PARTS];
    private static final float[] ptLife = new float[MAX_PARTS];
    private static final int[] ptCol = new int[MAX_PARTS];

    private static long lastStepMs = 0L;
    private static float worldTime = 0f;
    private static Context appCtx = null;

    public static void startOrResume(Context ctx) {
        if (ctx != null) {
            appCtx = ctx.getApplicationContext();
            SharedPreferences sp = appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            highScore = sp.getInt(KEY_BEST, 0);
        }
        leftHeld = false;
        rightHeld = false;
        lastStepMs = SystemClock.uptimeMillis();
        if (platCount == 0 || state == STATE_GAME_OVER) {
            state = STATE_TITLE;
            sector = 1;
            score = 0;
            lives = 3;
            tapesCollected = 0;
            generateSector(1);
        }
    }

    public static void pause() {
        leftHeld = false;
        rightHeld = false;
        lastStepMs = 0L;
    }

    public static void setFireHeld(Context ctx, boolean down) {
        // Unused in classic v1 mode
    }

    public static void setMoveInput(boolean left, boolean down) {
        if (left) leftHeld = down;
        else rightHeld = down;
        if (down && state == STATE_TITLE) {
            beginNewRun();
        }
    }

    public static void onJumpPressed(Context ctx) {
        if (ctx != null) appCtx = ctx.getApplicationContext();
        if (state == STATE_TITLE || state == STATE_GAME_OVER) {
            beginNewRun();
            return;
        }
        if (state == STATE_SECTOR_CLEAR) return;
        jumpBufferTimer = 0.12f;
        tryExecuteJump();
    }

    public static void onJumpReleased() {
        if (state == STATE_PLAYING && vy < -45f) {
            vy *= 0.56f;
        }
    }

    private static void beginNewRun() {
        sector = 1;
        score = 0;
        lives = 3;
        tapesCollected = 0;
        state = STATE_PLAYING;
        generateSector(1);
        lastStepMs = SystemClock.uptimeMillis();
        if (appCtx != null) RetroSound.hapticMenu(appCtx);
    }

    private static void tryExecuteJump() {
        if (onGround || coyoteTimer > 0f) {
            vy = -124f;
            onGround = false;
            coyoteTimer = 0f;
            jumpBufferTimer = 0f;
            airJumpsLeft = 1;
            spawnSparks(px + PW * 0.5f, py + PH, 0xFF33FF66, 4);
            if (appCtx != null) RetroSound.hapticTick(appCtx);
        } else if (airJumpsLeft > 0) {
            vy = -108f;
            airJumpsLeft--;
            jumpBufferTimer = 0f;
            spawnSparks(px + PW * 0.5f, py + PH, 0xFFFACC15, 6);
            if (appCtx != null) RetroSound.hapticTick(appCtx);
        }
    }

    private static void generateSector(int sec) {
        Random rnd = new Random(sec * 7919L + 1997L);
        platCount = 0; spkCount = 0; tapeCount = 0; drCount = 0;
        worldTime = 0f;

        addPlat(0f, 98f, 62f, 30f, 0f, 0f);
        float curX = 62f, curY = 98f;
        int roofSegments = 9 + Math.min(8, sec * 2);

        for (int i = 0; i < roofSegments && platCount < MAX_PLATS - 2; i++) {
            float gap = 16f + rnd.nextFloat() * Math.min(24f, 12f + sec * 2.5f);
            float nextX = curX + gap;
            float dy = (rnd.nextFloat() - 0.48f) * 34f;
            float nextY = Math.max(46f, Math.min(106f, curY + dy));
            float w = 34f + rnd.nextFloat() * 34f;

            boolean moving = (sec >= 2 && i > 1 && i < roofSegments - 1 && rnd.nextFloat() < Math.min(0.42f, 0.14f + sec * 0.06f));
            if (moving) {
                w = 24f + rnd.nextFloat() * 12f;
                float amp = 10f + rnd.nextFloat() * 10f;
                addPlat(nextX + amp, nextY, w, 6f, amp, 1.4f + sec * 0.22f);
                nextX += amp * 2f;
            } else {
                addPlat(nextX, nextY, w, 128f - nextY, 0f, 0f);
                if (tapeCount < MAX_TAPES && rnd.nextFloat() < 0.72f) {
                    addTape(nextX + w * 0.5f, nextY - 14f - rnd.nextFloat() * 10f);
                }
                if (w >= 46f && spkCount < MAX_SPIKES && rnd.nextFloat() < Math.min(0.65f, 0.28f + sec * 0.08f)) {
                    addSpike(nextX + w * 0.5f - 4f, nextY - 5f);
                } else if (w >= 44f && drCount < MAX_DRONES && rnd.nextFloat() < Math.min(0.68f, 0.25f + sec * 0.09f)) {
                    addDrone(nextX + 10f, nextY - 7f, nextX + 4f, nextX + w - 11f, (rnd.nextBoolean() ? 1f : -1f));
                }
            }
            if (tapeCount < MAX_TAPES && rnd.nextFloat() < 0.45f) {
                addTape(curX + gap * 0.5f, Math.min(curY, nextY) - 16f);
            }
            curX = nextX + w;
            curY = nextY;
        }

        float endX = curX + 18f;
        float endY = Math.max(66f, Math.min(96f, curY));
        addPlat(endX, endY, 54f, 128f - endY, 0f, 0f);
        levelEndX = endX + 26f;
        resetPlayerToStart();
    }

    private static void resetPlayerToStart() {
        px = 14f; py = 82f; vx = 0f; vy = 0f;
        onGround = false; facing = 1; airJumpsLeft = 1;
        coyoteTimer = 0f; jumpBufferTimer = 0f; invulnTimer = 1.0f; camX = 0f;
    }

    private static void addPlat(float x, float y, float w, float h, float amp, float spd) {
        if (platCount >= MAX_PLATS) return;
        platX[platCount] = x; platBaseX[platCount] = x;
        platY[platCount] = y; platW[platCount] = w; platH[platCount] = h;
        platAmp[platCount] = amp; platSpd[platCount] = spd; platCount++;
    }

    private static void addSpike(float x, float y) {
        if (spkCount >= MAX_SPIKES) return;
        spkX[spkCount] = x; spkY[spkCount] = y; spkCount++;
    }

    private static void addTape(float x, float y) {
        if (tapeCount >= MAX_TAPES) return;
        tapeX[tapeCount] = x; tapeY[tapeCount] = y; tapeTaken[tapeCount] = false; tapeCount++;
    }

    private static void addDrone(float x, float y, float minX, float maxX, float dir) {
        if (drCount >= MAX_DRONES) return;
        drX[drCount] = x; drY[drCount] = y; drMin[drCount] = minX; drMax[drCount] = maxX;
        drDir[drCount] = dir; drAlive[drCount] = true; drCount++;
    }

    private static void spawnSparks(float x, float y, int col, int count) {
        int spawned = 0;
        for (int i = 0; i < MAX_PARTS && spawned < count; i++) {
            if (ptLife[i] <= 0f) {
                ptX[i] = x; ptY[i] = y;
                double ang = (spawned / (double) Math.max(1, count)) * Math.PI * 2.0 + (worldTime * 3.1);
                float spd = 18f + (spawned % 3) * 14f;
                ptVx[i] = (float) Math.cos(ang) * spd;
                ptVy[i] = (float) Math.sin(ang) * spd - 12f;
                ptLife[i] = 0.28f + (spawned % 2) * 0.14f;
                ptCol[i] = col; spawned++;
            }
        }
    }

    public static void step() {
        long now = SystemClock.uptimeMillis();
        if (lastStepMs == 0L) lastStepMs = now;
        float dt = Math.min(0.05f, Math.max(0.008f, (now - lastStepMs) / 1000f));
        lastStepMs = now;
        worldTime += dt;

        for (int i = 0; i < MAX_PARTS; i++) {
            if (ptLife[i] > 0f) {
                ptLife[i] -= dt;
                ptX[i] += ptVx[i] * dt;
                ptY[i] += ptVy[i] * dt;
                ptVy[i] += 140f * dt;
            }
        }

        if (state == STATE_SECTOR_CLEAR) {
            stateTimer -= dt;
            if (stateTimer <= 0f) {
                sector++; state = STATE_PLAYING; generateSector(sector);
            }
            return;
        }
        if (state != STATE_PLAYING) return;

        if (invulnTimer > 0f) invulnTimer -= dt;
        if (coyoteTimer > 0f) coyoteTimer -= dt;
        if (jumpBufferTimer > 0f) jumpBufferTimer -= dt;

        float[] platDx = new float[platCount];
        for (int i = 0; i < platCount; i++) {
            if (platAmp[i] > 0.1f) {
                float oldX = platX[i];
                platX[i] = platBaseX[i] + (float) Math.sin(worldTime * platSpd[i]) * platAmp[i];
                platDx[i] = platX[i] - oldX;
            }
        }

        final float maxRun = 66f;
        if (leftHeld && !rightHeld) {
            vx -= 420f * dt;
            if (vx < -maxRun) vx = -maxRun;
            facing = -1; animPhase += dt * 11f;
        } else if (rightHeld && !leftHeld) {
            vx += 420f * dt;
            if (vx > maxRun) vx = maxRun;
            facing = 1; animPhase += dt * 11f;
        } else {
            if (vx > 0f) vx = Math.max(0f, vx - 520f * dt);
            else if (vx < 0f) vx = Math.min(0f, vx + 520f * dt);
        }

        vy += 315f * dt;
        if (vy > 190f) vy = 190f;

        px += vx * dt;
        if (px < 0f) { px = 0f; vx = 0f; }

        float prevBottom = py + PH;
        py += vy * dt;
        boolean wasOnGround = onGround;
        onGround = false;

        if (vy >= 0f) {
            float newBottom = py + PH;
            for (int i = 0; i < platCount; i++) {
                float rx = platX[i], ry = platY[i], rw = platW[i];
                if (px + PW - 1f > rx && px + 1f < rx + rw) {
                    if (prevBottom <= ry + 4.5f && newBottom >= ry) {
                        py = ry - PH; vy = 0f; onGround = true;
                        airJumpsLeft = 1; coyoteTimer = 0.095f;
                        if (platDx[i] != 0f) px += platDx[i];
                        break;
                    }
                }
            }
        }
        if (wasOnGround && !onGround && vy >= 0f) coyoteTimer = 0.095f;
        if (jumpBufferTimer > 0f && (onGround || coyoteTimer > 0f)) tryExecuteJump();

        if (py > 132f) { hurtPlayer(true); return; }

        for (int i = 0; i < tapeCount; i++) {
            if (tapeTaken[i]) continue;
            if (Math.abs((px + PW * 0.5f) - tapeX[i]) < 7.5f && Math.abs((py + PH * 0.5f) - tapeY[i]) < 8.5f) {
                tapeTaken[i] = true; tapesCollected++; addScore(25);
                spawnSparks(tapeX[i], tapeY[i], 0xFFFACC15, 6);
                if (appCtx != null) RetroSound.hapticTick(appCtx);
            }
        }

        if (invulnTimer <= 0f) {
            for (int i = 0; i < spkCount; i++) {
                if (px + PW - 1f > spkX[i] && px + 1f < spkX[i] + 8f
                        && py + PH > spkY[i] + 1f && py < spkY[i] + 5f) {
                    hurtPlayer(false); break;
                }
            }
        }

        float droneSpeed = 19f + sector * 3.5f;
        for (int i = 0; i < drCount; i++) {
            if (!drAlive[i]) continue;
            drX[i] += drDir[i] * droneSpeed * dt;
            if (drX[i] <= drMin[i]) { drX[i] = drMin[i]; drDir[i] = 1f; }
            else if (drX[i] >= drMax[i]) { drX[i] = drMax[i]; drDir[i] = -1f; }

            if (px + PW > drX[i] && px < drX[i] + 7f && py + PH > drY[i] && py < drY[i] + 7f) {
                if (vy > 0f && prevBottom <= drY[i] + 4.5f) {
                    drAlive[i] = false; vy = -96f; airJumpsLeft = 1; addScore(50);
                    spawnSparks(drX[i] + 3.5f, drY[i] + 3.5f, 0xFFFF2A2A, 8);
                    if (appCtx != null) RetroSound.hapticDismiss(appCtx);
                } else if (invulnTimer <= 0f) {
                    hurtPlayer(false);
                }
            }
        }

        if (px + PW >= levelEndX - 6f && Math.abs(py - (platY[platCount - 1] - PH)) < 22f) {
            addScore(100 + sector * 25);
            state = STATE_SECTOR_CLEAR; stateTimer = 1.45f;
            spawnSparks(levelEndX, py, 0xFF33FF66, 12);
            if (appCtx != null) RetroSound.hapticMenu(appCtx);
            return;
        }

        float targetCam = Math.max(0f, px - 42f);
        camX += (targetCam - camX) * Math.min(1f, dt * 8.5f);
    }

    private static void hurtPlayer(boolean fell) {
        lives--;
        spawnSparks(px + PW * 0.5f, Math.min(120f, py + PH * 0.5f), 0xFFFF2A2A, 10);
        if (appCtx != null) RetroSound.hapticDismiss(appCtx);
        if (lives <= 0) {
            state = STATE_GAME_OVER; saveBest(); return;
        }
        if (fell) {
            int bestIdx = 0;
            for (int i = 0; i < platCount; i++) {
                if (platX[i] <= px + 8f) bestIdx = i;
            }
            px = platX[bestIdx] + 6f; py = platY[bestIdx] - PH - 4f;
            vx = 0f; vy = 0f; invulnTimer = 1.3f;
        } else {
            vy = -78f; vx = -facing * 45f; invulnTimer = 1.25f;
        }
    }

    private static void addScore(int pts) {
        score += pts;
        if (score > highScore) { highScore = score; saveBest(); }
    }

    private static void saveBest() {
        if (appCtx == null) return;
        try {
            appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_BEST, highScore).apply();
        } catch (Exception ignored) {
        }
    }

    public static void render(Canvas c, Paint fillP, Paint strokeP, TextPaint monoP) {
        final int BG = 0xFF000603, GRID = 0xFF061E0F, GREEN = 0xFF33FF66,
                BRIGHT = 0xFFC8FFD8, DIM = 0xFF105C28, RED = 0xFFFF2A2A, AMBER = 0xFFFACC15;
        boolean en = AppConfig.isEn(appCtx);

        c.save();
        c.rotate(-90f, 64f, 64f);

        fillP.setColor(BG); c.drawRect(0, 0, 128, 128, fillP);

        strokeP.setColor(GRID); strokeP.setStrokeWidth(1f);
        float para = (camX * 0.25f) % 48f;
        for (int b = -1; b < 5; b++) {
            float bx = b * 48f - para;
            c.drawRect(bx + 2f, 54f, bx + 16f, 128f, strokeP);
            c.drawRect(bx + 19f, 36f, bx + 33f, 128f, strokeP);
            c.drawRect(bx + 36f, 62f, bx + 46f, 128f, strokeP);
        }

        for (int i = 0; i < platCount; i++) {
            float sx = platX[i] - camX;
            if (sx + platW[i] < -4f || sx > 132f) continue;
            boolean moving = platAmp[i] > 0.1f;
            fillP.setColor(moving ? 0xFF122E1A : 0xFF041C0E);
            c.drawRect(sx, platY[i], sx + platW[i], platY[i] + platH[i], fillP);
            fillP.setColor(moving ? AMBER : GREEN);
            c.drawRect(sx, platY[i], sx + platW[i], platY[i] + 2f, fillP);
            strokeP.setColor(moving ? 0xFF8C6D0A : DIM); strokeP.setStrokeWidth(1f);
            c.drawRect(sx, platY[i], sx + platW[i], platY[i] + platH[i], strokeP);
        }

        float gx = levelEndX - camX;
        if (gx > -16f && gx < 140f && platCount > 0) {
            float gy = platY[platCount - 1];
            boolean blink = ((SystemClock.uptimeMillis() / 300L) & 1L) == 0;
            fillP.setColor(blink ? BRIGHT : GREEN); c.drawRect(gx - 8f, gy - 2f, gx + 8f, gy, fillP);
            strokeP.setColor(blink ? AMBER : GREEN); strokeP.setStrokeWidth(1.2f);
            c.drawLine(gx, gy - 2f, gx, gy - 18f, strokeP);
            c.drawRect(gx - 6f, gy - 26f, gx + 6f, gy - 17f, strokeP);
            monoP.setTextSize(7.5f); monoP.setFakeBoldText(true); monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setColor(blink ? AMBER : BRIGHT); c.drawText("H", gx, gy - 19f, monoP);
        }

        for (int i = 0; i < spkCount; i++) {
            float sx = spkX[i] - camX;
            if (sx < -10f || sx > 134f) continue;
            strokeP.setColor(RED); strokeP.setStrokeWidth(1.4f);
            c.drawLine(sx, spkY[i] + 5f, sx + 2f, spkY[i], strokeP);
            c.drawLine(sx + 2f, spkY[i], sx + 4f, spkY[i] + 5f, strokeP);
            c.drawLine(sx + 4f, spkY[i] + 5f, sx + 6f, spkY[i], strokeP);
            c.drawLine(sx + 6f, spkY[i], sx + 8f, spkY[i] + 5f, strokeP);
        }

        float bob = (float) Math.sin(worldTime * 6f) * 1.6f;
        for (int i = 0; i < tapeCount; i++) {
            if (tapeTaken[i]) continue;
            float sx = tapeX[i] - camX;
            if (sx < -8f || sx > 134f) continue;
            float sy = tapeY[i] + bob;
            fillP.setColor(AMBER); c.drawRect(sx - 2.5f, sy - 2.5f, sx + 2.5f, sy + 2.5f, fillP);
            fillP.setColor(0xFFFFFFFF); c.drawRect(sx - 1f, sy - 1f, sx + 1f, sy + 1f, fillP);
        }

        for (int i = 0; i < drCount; i++) {
            if (!drAlive[i]) continue;
            float sx = drX[i] - camX;
            if (sx < -10f || sx > 134f) continue;
            fillP.setColor(0xFF42090C); c.drawRect(sx, drY[i], sx + 7f, drY[i] + 7f, fillP);
            strokeP.setColor(RED); strokeP.setStrokeWidth(1.1f); c.drawRect(sx, drY[i], sx + 7f, drY[i] + 7f, strokeP);
            fillP.setColor(AMBER);
            float eyeX = drDir[i] > 0 ? (sx + 4f) : (sx + 1f);
            c.drawRect(eyeX, drY[i] + 2f, eyeX + 2f, drY[i] + 4f, fillP);
        }

        boolean showPlayer = invulnTimer <= 0f || ((SystemClock.uptimeMillis() / 80L) & 1L) == 0;
        if (showPlayer) {
            float sx = px - camX;
            fillP.setColor(BRIGHT); c.drawRect(sx + 1f, py, sx + 6f, py + 3.5f, fillP);
            fillP.setColor(RED);
            float visorX = (facing > 0) ? (sx + 4f) : (sx + 1f);
            c.drawRect(visorX, py + 1f, visorX + 2f, py + 2.3f, fillP);
            fillP.setColor(GREEN); c.drawRect(sx + 1f, py + 3.5f, sx + 6f, py + 7f, fillP);
            float legOff = (onGround && Math.abs(vx) > 8f) ? (float) Math.sin(animPhase) * 1.6f : 0f;
            fillP.setColor(BRIGHT);
            c.drawRect(sx + 1f + legOff, py + 7f, sx + 3f + legOff, py + 9f, fillP);
            c.drawRect(sx + 4f - legOff, py + 7f, sx + 6f - legOff, py + 9f, fillP);
        }

        for (int i = 0; i < MAX_PARTS; i++) {
            if (ptLife[i] <= 0f) continue;
            float sx = ptX[i] - camX;
            fillP.setColor(ptCol[i]); c.drawRect(sx - 1f, ptY[i] - 1f, sx + 1.2f, ptY[i] + 1.2f, fillP);
        }

        fillP.setColor(0xDD000804); c.drawRect(0, 0, 128, 13, fillP);
        fillP.setColor(DIM); c.drawRect(0, 13, 128, 14, fillP);

        monoP.setFakeBoldText(true); monoP.setTextSize(8f);
        monoP.setTextAlign(Paint.Align.LEFT); monoP.setColor(GREEN);
        c.drawText("S" + sector, 3, 10, monoP);
        monoP.setColor(RED);
        StringBuilder hearts = new StringBuilder();
        for (int i = 0; i < lives; i++) hearts.append("♥");
        c.drawText(hearts.toString(), 20, 10, monoP);
        monoP.setTextAlign(Paint.Align.RIGHT); monoP.setColor(AMBER);
        c.drawText(String.format(Locale.US, "%04d", score), 125, 10, monoP);

        if (state == STATE_TITLE) {
            fillP.setColor(0xD9000804); c.drawRect(6, 22, 122, 114, fillP);
            strokeP.setColor(GREEN); strokeP.setStrokeWidth(1.2f); c.drawRect(6, 22, 122, 114, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setTextSize(12f); monoP.setColor(BRIGHT); c.drawText("ESCAPE '97", 64, 40, monoP);
            monoP.setTextSize(7.8f); monoP.setColor(AMBER);
            c.drawText(en ? "ROTATE RIGHT ↻" : "OBRÓĆ W PRAWO ↻", 64, 54, monoP);
            monoP.setColor(GREEN); monoP.setTextSize(8f);
            c.drawText("← V− (L)    (R) V+ →", 64, 70, monoP);
            c.drawText(en ? "● YELLOW = JUMP ×2" : "● ŻÓŁTY = SKOK ×2", 64, 83, monoP);
            monoP.setColor(DIM); monoP.setTextSize(7.2f);
            c.drawText(en ? "hold ● = MENU" : "przytrzymaj ● = MENU", 64, 96, monoP);
            monoP.setColor(BRIGHT); monoP.setTextSize(8.5f);
            c.drawText(en ? "PRESS ● START" : "KLIKNIJ ● START", 64, 109, monoP);
        } else if (state == STATE_SECTOR_CLEAR) {
            fillP.setColor(0xD9001408); c.drawRect(14, 42, 114, 86, fillP);
            strokeP.setColor(AMBER); strokeP.setStrokeWidth(1.3f); c.drawRect(14, 42, 114, 86, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setTextSize(10.5f); monoP.setColor(BRIGHT);
            c.drawText((en ? "SECTOR " : "SEKTOR ") + sector + " OK!", 64, 62, monoP);
            monoP.setTextSize(8.5f); monoP.setColor(AMBER);
            c.drawText(en ? "NEXT SECTOR..." : "NASTĘPNY SEKTOR...", 64, 77, monoP);
        } else if (state == STATE_GAME_OVER) {
            fillP.setColor(0xE0140204); c.drawRect(10, 30, 118, 104, fillP);
            strokeP.setColor(RED); strokeP.setStrokeWidth(1.3f); c.drawRect(10, 30, 118, 104, strokeP);
            monoP.setTextAlign(Paint.Align.CENTER);
            monoP.setTextSize(11f); monoP.setColor(RED);
            c.drawText(en ? "GAME OVER" : "KONIEC GRY", 64, 49, monoP);
            monoP.setTextSize(8.5f); monoP.setColor(BRIGHT);
            c.drawText((en ? "SCORE: " : "WYNIK: ") + score, 64, 65, monoP);
            monoP.setColor(AMBER);
            c.drawText((en ? "BEST: " : "REKORD: ") + highScore, 64, 78, monoP);
            monoP.setColor(GREEN); monoP.setTextSize(8f);
            c.drawText(en ? "● PLAY AGAIN" : "● ZAGRAJ PONOWNIE", 64, 95, monoP);
        }

        fillP.setColor(0x1E000000);
        for (int y = 0; y < 128; y += 2) c.drawRect(0, y, 128, y + 1, fillP);

        c.restore();
    }
}
