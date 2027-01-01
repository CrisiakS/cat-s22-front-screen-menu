package com.cats22.covernotifier;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.text.TextPaint;

import java.util.Random;

/**
 * Authentic 1981 Escape-from-New-York CRT Tetris for the 128x128 Cat S22 Flip cover screen!
 * - 3-button controls: Vol+ = Left, Vol- = Right, Short Yellow = Rotate (with wall-kick!)
 * - 10x18 well with 6x6 glowing CRT blocks, ghost landing preview, NEXT piece box,
 *   line-clear flash, levels, and persistent High Score.
 */
public class CoverTetrisEngine {
    public static final int COLS = 10;
    public static final int ROWS = 18;

    private static final int[][][][] SHAPES = {
            // 0: I
            {{{0,1},{1,1},{2,1},{3,1}}, {{2,0},{2,1},{2,2},{2,3}}, {{0,2},{1,2},{2,2},{3,2}}, {{1,0},{1,1},{1,2},{1,3}}},
            // 1: O
            {{{1,0},{2,0},{1,1},{2,1}}, {{1,0},{2,0},{1,1},{2,1}}, {{1,0},{2,0},{1,1},{2,1}}, {{1,0},{2,0},{1,1},{2,1}}},
            // 2: T
            {{{1,0},{0,1},{1,1},{2,1}}, {{1,0},{1,1},{2,1},{1,2}}, {{0,1},{1,1},{2,1},{1,2}}, {{1,0},{0,1},{1,1},{1,2}}},
            // 3: S
            {{{1,0},{2,0},{0,1},{1,1}}, {{1,0},{1,1},{2,1},{2,2}}, {{1,1},{2,1},{0,2},{1,2}}, {{0,0},{0,1},{1,1},{1,2}}},
            // 4: Z
            {{{0,0},{1,0},{1,1},{2,1}}, {{2,0},{1,1},{2,1},{1,2}}, {{0,1},{1,1},{1,2},{2,2}}, {{1,0},{0,1},{1,1},{0,2}}},
            // 5: J
            {{{0,0},{0,1},{1,1},{2,1}}, {{1,0},{2,0},{1,1},{1,2}}, {{0,1},{1,1},{2,1},{2,2}}, {{1,0},{1,1},{0,2},{1,2}}},
            // 6: L
            {{{2,0},{0,1},{1,1},{2,1}}, {{1,0},{1,1},{1,2},{2,2}}, {{0,1},{1,1},{2,1},{0,2}}, {{0,0},{1,0},{1,1},{1,2}}}
    };

    private static final int[] PIECE_COLORS_ESC = {
            0xFF38E8FF, // I: CRT cyan
            0xFFFACC15, // O: amber
            0xFF33FF66, // T: phosphor green
            0xFF4ADE80, // S: bright emerald
            0xFFFF2A2A, // Z: Plissken red
            0xFF60A5FA, // J: tactical blue
            0xFFFB923C  // L: signal orange
    };

    private static final int[][] board = new int[ROWS][COLS]; // 0 = empty, 1..7 = piece type + 1
    private static final Random rng = new Random();

    public static volatile boolean running = false;
    public static volatile boolean gameOver = false;
    public static volatile int score = 0;
    public static volatile int highScore = 0;
    public static volatile int lines = 0;
    public static volatile int level = 1;

    private static int curType = 0, curRot = 0, curX = 3, curY = 0;
    private static int nextType = 1;
    private static long lastFallMs = 0L;
    private static long clearFlashUntilMs = 0L;
    private static Context appCtxRef = null;

    private static final String PREFS = "cover_tetris_prefs";

    public static void startOrResume(Context ctx) {
        appCtxRef = ctx.getApplicationContext();
        highScore = appCtxRef.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("hi", 0);
        if (!running || gameOver) {
            resetGame();
        }
        running = true;
        lastFallMs = SystemClock.uptimeMillis();
    }

    public static void pause() {
        running = false;
    }

    public static void resetGame() {
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) board[r][c] = 0;
        }
        score = 0;
        lines = 0;
        level = 1;
        gameOver = false;
        nextType = rng.nextInt(7);
        spawnNext();
        lastFallMs = SystemClock.uptimeMillis();
    }

    private static void spawnNext() {
        curType = nextType;
        nextType = rng.nextInt(7);
        curRot = 0;
        curX = 3;
        curY = 0;
        if (!fits(curType, curRot, curX, curY)) {
            gameOver = true;
            saveHighScore();
            if (appCtxRef != null) RetroSound.hapticMenu(appCtxRef);
        }
    }

    public static void moveHorizontal(int dx) {
        if (gameOver) return;
        if (fits(curType, curRot, curX + dx, curY)) {
            curX += dx;
        }
    }

    public static void hardDrop(Context ctx) {
        appCtxRef = ctx.getApplicationContext();
        if (gameOver) {
            resetGame();
            RetroSound.hapticDismiss(appCtxRef);
            return;
        }
        int dropped = 0;
        while (fits(curType, curRot, curX, curY + 1)) {
            curY++;
            dropped++;
        }
        if (dropped > 0) {
            score += dropped * 2;
        }
        RetroSound.hapticDismiss(appCtxRef);
        lockPiece();
        lastFallMs = SystemClock.uptimeMillis();
    }

    public static void rotateOrRestart(Context ctx) {
        appCtxRef = ctx.getApplicationContext();
        if (gameOver) {
            resetGame();
            RetroSound.hapticDismiss(appCtxRef);
            return;
        }
        int nextRot = (curRot + 1) & 3;
        // Classic wall-kick offsets so rotating against walls feels responsive!
        int[] kicks = {0, -1, 1, -2, 2};
        for (int k : kicks) {
            if (fits(curType, nextRot, curX + k, curY)) {
                curRot = nextRot;
                curX += k;
                return;
            }
        }
    }

    public static void tick() {
        if (!running || gameOver) return;
        long now = SystemClock.uptimeMillis();
        long interval = Math.max(145L, 580L - (level - 1) * 45L);
        if (now - lastFallMs >= interval) {
            lastFallMs = now;
            if (fits(curType, curRot, curX, curY + 1)) {
                curY++;
            } else {
                lockPiece();
            }
        }
    }

    private static void lockPiece() {
        int[][] cells = SHAPES[curType][curRot];
        for (int[] cell : cells) {
            int x = curX + cell[0];
            int y = curY + cell[1];
            if (y >= 0 && y < ROWS && x >= 0 && x < COLS) {
                board[y][x] = curType + 1;
            }
        }
        int cleared = clearFullLines();
        if (cleared > 0) {
            int[] pts = {0, 100, 300, 500, 800};
            score += pts[Math.min(4, cleared)] * level;
            lines += cleared;
            level = 1 + (lines / 8);
            clearFlashUntilMs = SystemClock.uptimeMillis() + 180L;
            saveHighScore();
            if (appCtxRef != null) RetroSound.hapticDismiss(appCtxRef);
        } else {
            score += 4;
            if (score > highScore) saveHighScore();
        }
        spawnNext();
    }

    private static int clearFullLines() {
        int cleared = 0;
        for (int r = ROWS - 1; r >= 0; r--) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] == 0) { full = false; break; }
            }
            if (full) {
                cleared++;
                for (int rr = r; rr > 0; rr--) {
                    System.arraycopy(board[rr - 1], 0, board[rr], 0, COLS);
                }
                for (int c = 0; c < COLS; c++) board[0][c] = 0;
                r++; // re-check same row index
            }
        }
        return cleared;
    }

    private static void saveHighScore() {
        if (score > highScore) {
            highScore = score;
            if (appCtxRef != null) {
                appCtxRef.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putInt("hi", highScore).apply();
            }
        }
    }

    private static boolean fits(int type, int rot, int ox, int oy) {
        int[][] cells = SHAPES[type][rot];
        for (int[] cell : cells) {
            int x = ox + cell[0];
            int y = oy + cell[1];
            if (x < 0 || x >= COLS || y >= ROWS) return false;
            if (y >= 0 && board[y][x] != 0) return false;
        }
        return true;
    }

    /** Renders the 10x18 Tetris well + Escape '97 CRT HUD side panel on logical 128x128 Canvas. */
    public static void draw(Canvas c, Paint p, Paint strokeP, TextPaint monoP,
                            int theme, int bg, int ink, int acc, int muted) {
        final boolean isEsc = (theme == AppConfig.THEME_ESCAPE97);
        final boolean isDark = isEsc || theme == AppConfig.THEME_NOTHING || theme == AppConfig.THEME_PAGER
                || theme == AppConfig.THEME_LEICA || theme == AppConfig.THEME_KEITAI;

        final int cellSz = 6;
        final int wx = 4, wy = 18;
        final int ww = COLS * cellSz; // 60px (4..64)
        final int wh = ROWS * cellSz; // 108px (18..126)

        // Well background & subtle CRT grid
        p.setColor(isEsc ? 0xFF020C06 : (isDark ? 0xFF080A0C : bg));
        c.drawRect(wx, wy, wx + ww, wy + wh, p);
        p.setColor(isEsc ? 0xFF072111 : muted);
        p.setAlpha(isDark ? 90 : 40);
        for (int col = 1; col < COLS; col++) {
            c.drawRect(wx + col * cellSz, wy, wx + col * cellSz + 0.6f, wy + wh, p);
        }
        for (int row = 1; row < ROWS; row++) {
            c.drawRect(wx, wy + row * cellSz, wx + ww, wy + row * cellSz + 0.6f, p);
        }
        p.setAlpha(255);

        // Well border frame
        strokeP.setColor(ink); strokeP.setStrokeWidth(1.2f);
        c.drawRect(wx - 1, wy - 1, wx + ww + 1, wy + wh + 1, strokeP);

        // Line-clear flash effect
        if (SystemClock.uptimeMillis() < clearFlashUntilMs) {
            p.setColor(isEsc ? 0x4433FF66 : 0x44FFFFFF);
            c.drawRect(wx, wy, wx + ww, wy + wh, p);
        }

        // Settled blocks
        for (int r = 0; r < ROWS; r++) {
            for (int col = 0; col < COLS; col++) {
                int v = board[r][col];
                if (v != 0) {
                    int bCol = isDark ? PIECE_COLORS_ESC[(v - 1) % 7] : ink;
                    drawBlock(c, p, wx + col * cellSz, wy + r * cellSz, cellSz, bCol, isDark);
                }
            }
        }

        // Ghost landing preview + active falling piece
        if (!gameOver) {
            int ghostY = curY;
            while (fits(curType, curRot, curX, ghostY + 1)) ghostY++;
            int[][] cells = SHAPES[curType][curRot];
            if (ghostY > curY) {
                strokeP.setColor(isEsc ? 0xFF156E32 : muted);
                strokeP.setStrokeWidth(0.9f);
                for (int[] cell : cells) {
                    int gx = wx + (curX + cell[0]) * cellSz;
                    int gy = wy + (ghostY + cell[1]) * cellSz;
                    if (ghostY + cell[1] >= 0) {
                        c.drawRect(gx + 0.8f, gy + 0.8f, gx + cellSz - 0.8f, gy + cellSz - 0.8f, strokeP);
                    }
                }
            }
            int activeCol = isDark ? PIECE_COLORS_ESC[curType % 7] : acc;
            for (int[] cell : cells) {
                int px = wx + (curX + cell[0]) * cellSz;
                int py = wy + (curY + cell[1]) * cellSz;
                if (curY + cell[1] >= 0) {
                    drawBlock(c, p, px, py, cellSz, activeCol, isDark);
                }
            }
        }

        // --- RIGHT ESCAPE '97 SIDE TELEMETRY PANEL (x: 68..125) ---
        int sx = 68;
        // NEXT piece box (y: 18..48)
        strokeP.setColor(muted); strokeP.setStrokeWidth(1f);
        c.drawRect(sx, 18, 124, 48, strokeP);
        monoP.setColor(muted); monoP.setFakeBoldText(true); monoP.setTextSize(7.5f);
        monoP.setTextAlign(Paint.Align.LEFT);
        c.drawText("NEXT", sx + 3, 26, monoP);

        int nCol = isDark ? PIECE_COLORS_ESC[nextType % 7] : ink;
        int[][] nCells = SHAPES[nextType][0];
        for (int[] cell : nCells) {
            drawBlock(c, p, sx + 12 + cell[0] * 5, 29 + cell[1] * 5, 5, nCol, isDark);
        }

        // SCORE / HI / LVL readout
        monoP.setColor(muted); monoP.setTextSize(7.5f);
        c.drawText("SCORE", sx + 2, 60, monoP);
        monoP.setColor(isEsc ? 0xFFC8FFD8 : ink); monoP.setTextSize(10.5f);
        c.drawText(String.valueOf(score), sx + 2, 71, monoP);

        monoP.setColor(muted); monoP.setTextSize(7.5f);
        c.drawText("BEST", sx + 2, 83, monoP);
        monoP.setColor(acc); monoP.setTextSize(9.5f);
        c.drawText(String.valueOf(highScore), sx + 2, 93, monoP);

        monoP.setColor(ink); monoP.setTextSize(8f);
        c.drawText("L" + level + " · " + lines + "LN", sx + 2, 106, monoP);

        // Micro controls legend
        boolean en = AppConfig.isEn(appCtxRef);
        monoP.setColor(muted); monoP.setTextSize(7f);
        c.drawText("+◀ -▶ ●↻", sx + 1, 116, monoP);
        c.drawText(en ? "hold ●=⬇" : "przytr.●=⬇", sx + 1, 124, monoP);

        // GAME OVER overlay
        if (gameOver) {
            p.setColor(0xDD000804);
            c.drawRect(6, 46, 122, 90, p);
            strokeP.setColor(acc); strokeP.setStrokeWidth(1.5f);
            c.drawRect(6, 46, 122, 90, strokeP);
            monoP.setColor(acc); monoP.setTextSize(12f); monoP.setTextAlign(Paint.Align.CENTER);
            c.drawText("GAME OVER", 64, 63, monoP);
            monoP.setColor(isEsc ? 0xFF33FF66 : ink); monoP.setTextSize(8.5f);
            c.drawText((en ? "SCORE: " : "WYNIK: ") + score, 64, 75, monoP);
            monoP.setColor(0xFFFFFFFF); monoP.setTextSize(8f);
            c.drawText(en ? "● PLAY AGAIN" : "● NOWA GRA", 64, 86, monoP);
        }
    }

    private static void drawBlock(Canvas c, Paint p, int x, int y, int sz, int col, boolean dark) {
        p.setColor(col);
        c.drawRect(x + 0.5f, y + 0.5f, x + sz - 0.5f, y + sz - 0.5f, p);
        // Subtle 1px retro bevel inner highlight
        p.setColor(dark ? 0x55FFFFFF : 0x44FFFFFF);
        c.drawRect(x + 1f, y + 1f, x + sz - 1.5f, y + 2f, p);
        p.setColor(0x44000000);
        c.drawRect(x + 1f, y + sz - 1.5f, x + sz - 0.8f, y + sz - 0.5f, p);
    }
}
