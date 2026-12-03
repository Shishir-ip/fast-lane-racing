package com.example.racinggame;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A simple top-down lane-based car racing game.
 * The player controls a car at the bottom of the screen, dodges oncoming
 * traffic, and tries to survive as long as possible. Score increases over time.
 */
public class GameView extends View {

    private enum State { MENU, RUNNING, GAME_OVER }

    // Game state
    private State state = State.MENU;
    private long lastTick;
    private long elapsedMs;
    private int score;
    private float speed;

    // Layout geometry (updated on layout / resize)
    private float roadLeft;
    private float roadRight;
    private float roadWidth;
    private int laneCount = 4;
    private float laneWidth;

    // Player
    private RectF player;
    private float playerWidth;
    private float playerHeight;
    private int playerLane;
    private int prevLane;

    // Obstacles
    private List<RectF> obstacles = new ArrayList<>();
    private List<Integer> obstacleLanes = new ArrayList<>();
    private Random rng = new Random();
    private long lastSpawn;
    private final long spawnIntervalBase = 900;

    // Frame loop
    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            update();
            invalidate();
            Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private boolean loopRunning = false;

    // Paints
    private Paint roadPaint = new Paint();
    private Paint lanePaint = new Paint();
    private Paint carPaint = new Paint();
    private Paint textPaint = new Paint();
    private Paint overlayPaint = new Paint();

    public GameView(Context context) {
        super(context);
        roadPaint.setColor(Color.parseColor("#2C3E50"));
        lanePaint.setColor(Color.parseColor("#ECF0F1"));
        lanePaint.setStrokeWidth(8);
        carPaint.setColor(Color.parseColor("#E74C3C"));
        carPaint.setStyle(Paint.Style.FILL);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.DEFAULT_BOLD);
        overlayPaint.setColor(Color.argb(150, 0, 0, 0));
        playerLane = 1;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        roadWidth = w * 0.86f;
        roadLeft = (w - roadWidth) / 2f;
        roadRight = roadLeft + roadWidth;
        laneWidth = roadWidth / laneCount;
        playerWidth = laneWidth * 0.72f;
        playerHeight = playerWidth * 1.7f;
        player = new RectF(0, h - playerHeight - 60, 0, h - 60);
        placePlayer();
    }

    private void placePlayer() {
        float cx = roadLeft + playerLane * laneWidth + laneWidth / 2f;
        player.left = cx - playerWidth / 2f;
        player.right = cx + playerWidth / 2f;
    }

    private void resetGame() {
        state = State.RUNNING;
        elapsedMs = 0;
        score = 0;
        speed = 300f;
        obstacles.clear();
        obstacleLanes.clear();
        playerLane = 1;
        prevLane = 1;
        placePlayer();
        lastTick = SystemClock.elapsedRealtime();
        lastSpawn = -1000;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (state == State.MENU) {
                    resetGame();
                } else if (state == State.GAME_OVER) {
                    resetGame();
                } else if (state == State.RUNNING) {
                    setLaneFromX(x);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (state == State.RUNNING) {
                    setLaneFromX(x);
                }
                return true;
            default:
                return true;
        }
    }

    private void setLaneFromX(float x) {
        int lane = (int) Math.floor((x - roadLeft) / laneWidth);
        if (lane < 0) lane = 0;
        if (lane >= laneCount) lane = laneCount - 1;
        if (lane != playerLane) {
            prevLane = playerLane;
            playerLane = lane;
            placePlayer();
        }
    }

    private void update() {
        long now = SystemClock.elapsedRealtime();
        long dt = now - lastTick;
        lastTick = now;
        if (state != State.RUNNING) {
            return;
        }

        float dtSec = dt / 1000f;
        elapsedMs += dt;
        score = (int) (elapsedMs / 100);
        speed = 300f + elapsedMs / 5000f;

        // Move obstacles down
        for (int i = obstacles.size() - 1; i >= 0; i--) {
            RectF o = obstacles.get(i);
            o.top += speed * dtSec;
            o.bottom += speed * dtSec;
            if (o.top > getHeight() + 100) {
                obstacles.remove(i);
                obstacleLanes.remove(i);
            }
        }

        // Spawn new obstacle
        if (now - lastSpawn > spawnIntervalBase - Math.min(elapsedMs / 40, 450)) {
            spawnObstacle();
            lastSpawn = now;
        }

        // Collision detection
        for (RectF o : obstacles) {
            if (o.intersect(player)) {
                state = State.GAME_OVER;
                lastTick = now;
                return;
            }
        }
        invalidate();
    }

    private void spawnObstacle() {
        // Pick a lane different from player lane sometimes
        int lane = rng.nextInt(laneCount);
        boolean canSpawn = true;
        for (int l : obstacleLanes) {
            if (l == lane) {
                canSpawn = false;
                break;
            }
        }
        if (!canSpawn) return;

        float carW = laneWidth * 0.72f;
        float carH = carW * 1.7f;
        float cx = roadLeft + lane * laneWidth + laneWidth / 2f;
        RectF o = new RectF(cx - carW / 2f, -carH, cx + carW / 2f, 0);
        obstacles.add(o);
        obstacleLanes.add(lane);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();

        // Background
        canvas.drawColor(Color.parseColor("#1A1A2E"));

        // Road
        canvas.drawRect(roadLeft, 0, roadRight, h, roadPaint);

        // Lane dividers (dashed)
        for (int i = 1; i < laneCount; i++) {
            float x = roadLeft + i * laneWidth;
            float y = 0;
            // animate dash based on elapsed time
            float offset = (elapsedMs / 6f) % 60;
            while (y < h) {
                canvas.drawLine(x, y + offset, x, Math.min(y + offset + 32, h), lanePaint);
                y += 80;
            }
        }

        // Obstacles (other cars)
        carPaint.setColor(Color.parseColor("#F39C12"));
        for (RectF o : obstacles) {
            canvas.drawRoundRect(o, 14, 14, carPaint);
        }

        // Player car
        carPaint.setColor(Color.parseColor("#E74C3C"));
        canvas.drawRoundRect(player, 14, 14, carPaint);
        carPaint.setColor(Color.parseColor("#FFFFFF"));
        canvas.drawRect(player.left + playerWidth * 0.32f, player.top + playerHeight * 0.2f,
                player.left + playerWidth * 0.68f, player.top + playerHeight * 0.4f, carPaint);
        canvas.drawRect(player.left + playerWidth * 0.32f, player.top + playerHeight * 0.55f,
                player.left + playerWidth * 0.68f, player.top + playerHeight * 0.75f, carPaint);

        if (state == State.RUNNING || state == State.GAME_OVER) {
            // Score
            textPaint.setTextSize(48);
            textPaint.setColor(Color.WHITE);
            canvas.drawText("Score: " + score, w / 2f, 120, textPaint);
        }

        if (state == State.MENU) {
            drawOverlay(canvas, "Fast Lane Racing",
                    "Tap anywhere to start.\nTilt or tap to steer.\nDodge the traffic!",
                    Color.parseColor("#27AE60"));
        } else if (state == State.GAME_OVER) {
            drawOverlay(canvas, "Game Over",
                    "Score: " + score + "\nTap to play again.",
                    Color.parseColor("#E74C3C"));
        }
    }

    private void drawOverlay(Canvas canvas, String title, String subtitle, int buttonColor) {
        int w = getWidth();
        int h = getHeight();
        canvas.drawRect(0, 0, w, h, overlayPaint);

        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(64);
        canvas.drawText(title, w / 2f, h * 0.35f, textPaint);

        textPaint.setTextSize(32);
        textPaint.setColor(Color.parseColor("#DDDDDD"));
        String[] lines = subtitle.split("\n");
        float y = h * 0.45f;
        for (String line : lines) {
            canvas.drawText(line, w / 2f, y, textPaint);
            y += 44;
        }
    }

    public void resume() {
        lastTick = SystemClock.elapsedRealtime();
        if (!loopRunning) {
            loopRunning = true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    public void pause() {
        if (loopRunning) {
            loopRunning = false;
            Choreographer.getInstance().removeFrameCallback(frameCallback);
        }
    }
}
