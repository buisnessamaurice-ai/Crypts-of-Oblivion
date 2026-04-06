package com.dungeon;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

public class GameView extends SurfaceView implements Runnable {

    // ─── Game states ─────────────────────────────────────────────────────────
    enum State { TITLE, PLAYING, INVENTORY, GAME_OVER, WIN }

    // ─── Constants ───────────────────────────────────────────────────────────
    static final int TILE = 36;          // tile size in px (scaled by density)
    static final int CAM_W = 11;         // visible tiles wide
    static final int CAM_H = 15;         // visible tiles tall
    static final long TICK_MS = 100;     // game logic tick

    // ─── Core fields ─────────────────────────────────────────────────────────
    private Thread thread;
    private volatile boolean running = false;
    private SurfaceHolder holder;
    private int screenW, screenH;
    private float density;
    private int tileSize;

    // ─── Game state ──────────────────────────────────────────────────────────
    private State state = State.TITLE;
    private Player player;
    private Tile[][] map;
    private List<Monster> monsters;
    private List<Item> items;
    private Random rng = new Random();
    private List<String> log = new ArrayList<>();
    private int camX, camY;
    private boolean[][] visible;
    private boolean[][] explored;
    private int invSelected = 0;
    private int highScore = 0;

    // ─── Input ───────────────────────────────────────────────────────────────
    private float touchStartX, touchStartY;
    private long touchStartTime;

    // ─── Paints ──────────────────────────────────────────────────────────────
    private Paint pWall, pFloor, pStairs, pPlayer, pHpBar, pXpBar;
    private Paint pText, pTextSmall, pTextTiny, pDim, pOverlay;
    private Paint pLog, pInvBg, pInvSel;
    private HashMap<Integer, Paint> monsterPaints = new HashMap<>();

    public GameView(Context ctx) {
        super(ctx);
        holder = getHolder();
        density = ctx.getResources().getDisplayMetrics().density;
        tileSize = (int)(TILE * density * 0.85f);
        initPaints();
        getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            screenW = getWidth(); screenH = getHeight();
        });
    }

    void initPaints() {
        pWall    = solid(0xFF1a1a2e);
        pFloor   = solid(0xFF2d2d44);
        pStairs  = solid(0xFF00ccff);
        pPlayer  = solid(0xFFf0e040);
        pHpBar   = solid(0xFFdd3333);
        pXpBar   = solid(0xFF44aaff);
        pDim     = solid(0xFF000000);
        pDim.setAlpha(160);

        pOverlay = new Paint(); pOverlay.setColor(0xCC000000);

        pText = new Paint();
        pText.setColor(0xFFe8e8f0); pText.setAntiAlias(true);
        pText.setTypeface(Typeface.MONOSPACE);
        pText.setTextSize(dp(16));

        pTextSmall = new Paint(pText); pTextSmall.setTextSize(dp(13));
        pTextTiny  = new Paint(pText); pTextTiny.setTextSize(dp(11));

        pLog = new Paint(pTextTiny); pLog.setColor(0xFFaaaacc);

        pInvBg  = solid(0xFF1e1e2e);
        pInvSel = solid(0xFF3333aa);

        for (MonsterType mt : MonsterType.values())
            monsterPaints.put(mt.ordinal(), solid(mt.color));
    }

    Paint solid(int color) { Paint p = new Paint(); p.setColor(color); return p; }
    float dp(float v) { return v * density; }

    // ─── Game loop ────────────────────────────────────────────────────────────
    @Override
    public void run() {
        while (running) {
            long start = System.currentTimeMillis();
            if (state == State.PLAYING) tickGame();
            draw();
            long elapsed = System.currentTimeMillis() - start;
            long sleep = TICK_MS - elapsed;
            if (sleep > 0) try { Thread.sleep(sleep); } catch (InterruptedException e) { break; }
        }
    }

    void tickGame() {
        if (player == null) return;
        // Monster AI
        for (Monster m : monsters)
            m.tryMove(player.x, player.y, map, monsters, rng);

        // Monster attacks player
        for (Monster m : monsters) {
            if (m.alive && m.x == player.x && m.y == player.y) {
                int dmg = Math.max(1, m.type.atk - player.def);
                player.hp -= dmg;
                addLog(m.type.name + " hits you for " + dmg + "!");
                if (player.hp <= 0) { gameOver(); return; }
            }
        }
        updateFov();
    }

    // ─── Drawing ──────────────────────────────────────────────────────────────
    void draw() {
        if (!holder.getSurface().isValid()) return;
        Canvas c = holder.lockCanvas();
        if (c == null) return;
        try {
            c.drawColor(0xFF0a0a12);
            switch (state) {
                case TITLE:     drawTitle(c);     break;
                case PLAYING:   drawGame(c);      break;
                case INVENTORY: drawGame(c); drawInventory(c); break;
                case GAME_OVER: drawGame(c); drawGameOver(c);  break;
                case WIN:       drawGame(c); drawWin(c);       break;
            }
        } finally { holder.unlockCanvasAndPost(c); }
    }

    void drawTitle(Canvas c) {
        int cx = screenW/2;
        pText.setTextSize(dp(40)); pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(0xFFf0e040);
        c.drawText("CRYPTS", cx, screenH/2 - dp(80), pText);
        pText.setTextSize(dp(20)); pText.setColor(0xFFaa88ff);
        c.drawText("OF OBLIVION", cx, screenH/2 - dp(40), pText);
        pText.setTextSize(dp(13)); pText.setColor(0xFF8888aa);
        c.drawText("A Roguelike", cx, screenH/2 - dp(10), pText);

        pText.setTextSize(dp(15)); pText.setColor(0xFFdddddd);
        c.drawText("Tap to Begin", cx, screenH/2 + dp(40), pText);
        c.drawText("Survive as long as you can.", cx, screenH/2 + dp(65), pText);

        pText.setTextSize(dp(11)); pText.setColor(0xFF666688);
        c.drawText("Swipe to move  ·  Tap monster to attack", cx, screenH/2 + dp(100), pText);
        c.drawText("Tap items to pick up  ·  Long-press = inventory", cx, screenH/2 + dp(118), pText);

        if (highScore > 0) {
            pText.setTextSize(dp(12)); pText.setColor(0xFF888844);
            c.drawText("Best: " + highScore, cx, screenH/2 + dp(145), pText);
        }
        pText.setTextAlign(Paint.Align.LEFT);
    }

    void drawGame(Canvas c) {
        if (map == null) return;
        updateCamera();

        // Draw tiles
        for (int ty = 0; ty < CAM_H; ty++) {
            for (int tx = 0; tx < CAM_W; tx++) {
                int wx = camX + tx, wy = camY + ty;
                if (wx < 0 || wy < 0 || wx >= DungeonGenerator.W || wy >= DungeonGenerator.H) continue;
                int sx = tx * tileSize, sy = ty * tileSize + dp(6);

                boolean vis = visible[wy][wx], exp = explored[wy][wx];
                if (!exp) continue;

                Tile tile = map[wy][wx];
                Paint p = tile == Tile.WALL   ? pWall
                        : tile == Tile.STAIRS_DOWN ? pStairs
                        : pFloor;

                c.drawRect(sx, sy, sx+tileSize, sy+tileSize, p);

                // Fog of war
                if (!vis) { pDim.setAlpha(180); c.drawRect(sx, sy, sx+tileSize, sy+tileSize, pDim); }

                // Tile symbol
                if (vis) {
                    pTextSmall.setTextAlign(Paint.Align.CENTER);
                    pTextSmall.setColor(tileGlyph(tile).second);
                    c.drawText(tileGlyph(tile).first, sx+tileSize/2f, sy+tileSize*0.72f, pTextSmall);
                }
            }
        }

        // Items
        for (Item item : items) {
            if (item.collected) continue;
            int tx = item.x - camX, ty2 = item.y - camY;
            if (tx < 0 || ty2 < 0 || tx >= CAM_W || ty2 >= CAM_H) continue;
            if (!visible[item.y][item.x]) continue;
            int sx = tx*tileSize + tileSize/2, sy = ty2*tileSize + (int)dp(6) + (int)(tileSize*0.72f);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(dp(14)); pText.setColor(itemColor(item.type));
            c.drawText(itemGlyph(item.type), sx, sy, pText);
        }

        // Monsters
        for (Monster m : monsters) {
            if (!m.alive) continue;
            int tx = m.x - camX, ty2 = m.y - camY;
            if (tx < 0 || ty2 < 0 || tx >= CAM_W || ty2 >= CAM_H) continue;
            if (!visible[m.y][m.x]) continue;
            int sx = tx*tileSize, sy = ty2*tileSize + (int)dp(6);
            Paint mp = monsterPaints.get(m.type.ordinal());
            if (mp == null) mp = pWall;
            // HP bar
            float hpFrac = (float) m.hp / m.type.maxHp;
            Paint barBg = solid(0xFF440000), barFg = solid(0xFFdd3333);
            c.drawRect(sx+2, sy+2, sx+tileSize-2, sy+6, barBg);
            c.drawRect(sx+2, sy+2, sx+2+(tileSize-4)*hpFrac, sy+6, barFg);
            // Glyph
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(dp(16)); pText.setColor(m.type.color);
            c.drawText(monsterGlyph(m.type), sx+tileSize/2f, sy+tileSize*0.75f, pText);
        }

        // Player
        {
            int tx = player.x - camX, ty2 = player.y - camY;
            int sx = tx*tileSize, sy = ty2*tileSize + (int)dp(6);
            c.drawRect(sx+3, sy+3, sx+tileSize-3, sy+tileSize-3, pPlayer);
            pText.setColor(0xFF111111); pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(dp(16));
            c.drawText("@", sx+tileSize/2f, sy+tileSize*0.75f, pText);
        }

        drawHUD(c);
        drawLog(c);
        drawDpad(c);
    }

    void drawHUD(Canvas c) {
        int hudY = CAM_H * tileSize + (int)dp(10);
        int w = screenW;

        // Background strip
        c.drawRect(0, hudY - dp(4), w, hudY + dp(54), solid(0xFF0d0d1a));

        // HP bar
        float hpFrac = Math.max(0, (float)player.hp / player.maxHp);
        c.drawRect(dp(8), hudY, dp(8)+dp(130)*hpFrac, hudY+dp(10), pHpBar);
        pTextTiny.setColor(0xFFffffff); pTextTiny.setTextAlign(Paint.Align.LEFT);
        c.drawText("HP " + player.hp + "/" + player.maxHp, dp(8), hudY + dp(22), pTextTiny);

        // XP bar
        float xpFrac = (float)player.xp / player.xpNext;
        c.drawRect(dp(8), hudY+dp(26), dp(8)+dp(130)*xpFrac, hudY+dp(34), pXpBar);
        c.drawText("LV" + player.level + "  XP " + player.xp+"/"+player.xpNext, dp(8), hudY+dp(46), pTextTiny);

        // Right side stats
        pTextTiny.setTextAlign(Paint.Align.RIGHT);
        c.drawText("Floor " + player.floor, w - dp(8), hudY + dp(12), pTextTiny);
        c.drawText("ATK " + player.totalAtk() + (player.tempAtk>0?" (+"+player.tempAtk+")":""), w-dp(8), hudY+dp(26), pTextTiny);
        c.drawText("DEF " + player.def + "  Score " + player.score, w-dp(8), hudY+dp(40), pTextTiny);
        pTextTiny.setTextAlign(Paint.Align.LEFT);
    }

    void drawLog(Canvas c) {
        int baseY = (int)(CAM_H * tileSize + dp(68));
        int shown = Math.min(3, log.size());
        for (int i = 0; i < shown; i++) {
            String entry = log.get(log.size()-1-i);
            pLog.setAlpha(255 - i*70);
            c.drawText(entry, dp(8), baseY + i * dp(14), pLog);
        }
        pLog.setAlpha(255);
    }

    void drawDpad(Canvas c) {
        // Small visual hint for d-pad area at bottom
        int bx = screenW/2, by = screenH - (int)dp(50);
        pTextTiny.setTextAlign(Paint.Align.CENTER);
        pTextTiny.setColor(0x44ffffff);
        c.drawText("swipe to move · long-press = bag", bx, by, pTextTiny);
        pTextTiny.setTextAlign(Paint.Align.LEFT);
    }

    void drawInventory(Canvas c) {
        int iw = (int)dp(260), ih = (int)dp(320);
        int ix = (screenW-iw)/2, iy = (screenH-ih)/2;

        c.drawRect(0,0,screenW,screenH, pOverlay);
        c.drawRect(ix, iy, ix+iw, iy+ih, pInvBg);

        Paint border = new Paint(); border.setColor(0xFF5555aa);
        border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(2);
        c.drawRect(ix, iy, ix+iw, iy+ih, border);

        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(dp(15)); pText.setColor(0xFFccccff);
        c.drawText("─ INVENTORY ─", screenW/2f, iy+dp(24), pText);

        List<Item> inv = player.inventory;
        if (inv.isEmpty()) {
            pTextSmall.setTextAlign(Paint.Align.CENTER);
            pTextSmall.setColor(0xFF666688);
            c.drawText("Empty", screenW/2f, iy+dp(80), pTextSmall);
        } else {
            for (int i = 0; i < inv.size(); i++) {
                Item item = inv.get(i);
                int ry = iy + (int)dp(40) + i*(int)dp(36);
                if (i == invSelected)
                    c.drawRect(ix+dp(4), ry-dp(2), ix+iw-dp(4), ry+dp(30), pInvSel);
                pText.setTextAlign(Paint.Align.LEFT);
                pText.setTextSize(dp(13)); pText.setColor(itemColor(item.type));
                c.drawText(itemGlyph(item.type) + " " + item.type.name, ix+dp(12), ry+dp(16), pText);
                pTextTiny.setColor(0xFF8888aa);
                c.drawText(item.type.desc, ix+dp(14), ry+dp(28), pTextTiny);
            }
        }

        pTextTiny.setTextAlign(Paint.Align.CENTER);
        pTextTiny.setColor(0xFF555577);
        c.drawText("tap item to use · long-press to close", screenW/2f, iy+ih-dp(10), pTextTiny);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    void drawGameOver(Canvas c) {
        c.drawRect(0,0,screenW,screenH, pOverlay);
        int cx = screenW/2;
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(dp(36)); pText.setColor(0xFFdd2222);
        c.drawText("YOU DIED", cx, screenH/2 - dp(60), pText);
        pText.setTextSize(dp(16)); pText.setColor(0xFFcccccc);
        c.drawText("Floor " + player.floor + "  ·  Score " + player.score, cx, screenH/2-dp(20), pText);
        c.drawText("Level " + player.level, cx, screenH/2+dp(10), pText);
        pText.setTextSize(dp(14)); pText.setColor(0xFF888888);
        c.drawText("Tap to play again", cx, screenH/2+dp(55), pText);
        if (player.score >= highScore && player.score > 0) {
            pText.setTextSize(dp(13)); pText.setColor(0xFFaaaa44);
            c.drawText("New High Score!", cx, screenH/2+dp(75), pText);
        }
        pText.setTextAlign(Paint.Align.LEFT);
    }

    void drawWin(Canvas c) {
        c.drawRect(0,0,screenW,screenH, pOverlay);
        int cx = screenW/2;
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(dp(30)); pText.setColor(0xFFf0e040);
        c.drawText("VICTORY!", cx, screenH/2-dp(60), pText);
        pText.setTextSize(dp(15)); pText.setColor(0xFFcccccc);
        c.drawText("You escaped the crypts!", cx, screenH/2-dp(20), pText);
        c.drawText("Score: " + player.score, cx, screenH/2+dp(10), pText);
        pText.setTextSize(dp(14)); pText.setColor(0xFF888888);
        c.drawText("Tap to play again", cx, screenH/2+dp(55), pText);
        pText.setTextAlign(Paint.Align.LEFT);
    }

    // ─── Touch input ──────────────────────────────────────────────────────────
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = x; touchStartY = y; touchStartTime = System.currentTimeMillis();
                break;
            case MotionEvent.ACTION_UP:
                handleTouchUp(x, y);
                break;
        }
        return true;
    }

    void handleTouchUp(float x, float y) {
        float dx = x - touchStartX, dy = y - touchStartY;
        float dist = (float)Math.sqrt(dx*dx + dy*dy);
        long held = System.currentTimeMillis() - touchStartTime;

        switch (state) {
            case TITLE:
                startNewGame(); break;

            case GAME_OVER: case WIN:
                state = State.TITLE; break;

            case PLAYING:
                if (held > 500) { // long press = inventory
                    state = State.INVENTORY; invSelected = 0;
                } else if (dist > dp(20)) {
                    // Swipe to move
                    if (Math.abs(dx) > Math.abs(dy))
                        movePlayer(dx > 0 ? Dir.RIGHT : Dir.LEFT);
                    else
                        movePlayer(dy > 0 ? Dir.DOWN : Dir.UP);
                } else {
                    // Tap — check if tapping a visible tile to pick up item or attack
                    handleTap((int)x, (int)y);
                }
                break;

            case INVENTORY:
                if (held > 500) {
                    state = State.PLAYING;
                } else {
                    // Select item by tap position
                    int iy = (screenH - (int)dp(320))/2 + (int)dp(40);
                    int idx = (int)((y - iy) / dp(36));
                    if (idx >= 0 && idx < player.inventory.size()) {
                        invSelected = idx;
                        useSelectedItem();
                    }
                }
                break;
        }
    }

    void handleTap(int sx, int sy) {
        // Convert screen to world coords
        int ty = (sy - (int)dp(6)) / tileSize;
        int tx = sx / tileSize;
        int wx = camX + tx, wy = camY + ty;

        // Attack adjacent monster?
        for (Monster m : monsters) {
            if (m.alive && m.x == wx && m.y == wy) {
                if (Math.abs(m.x - player.x) <= 1 && Math.abs(m.y - player.y) <= 1) {
                    attackMonster(m); return;
                }
            }
        }
    }

    // ─── Game logic ───────────────────────────────────────────────────────────
    void startNewGame() {
        player = new Player();
        loadFloor();
        state = State.PLAYING;
    }

    void loadFloor() {
        DungeonGenerator.DungeonResult result = DungeonGenerator.generate(player.floor, rng);
        map      = result.map;
        monsters = new ArrayList<>();
        items    = new ArrayList<>();
        visible  = new boolean[DungeonGenerator.H][DungeonGenerator.W];
        explored = new boolean[DungeonGenerator.H][DungeonGenerator.W];

        player.x = result.startX;
        player.y = result.startY;
        player.tempAtk = 0; // reset temp buffs

        for (int[] ms : result.monsterSpawns) {
            MonsterType mt = MonsterType.values()[Math.min(ms[2], MonsterType.values().length-1)];
            // Boss on floor 5+
            if (player.floor >= 5 && rng.nextInt(5) == 0) mt = MonsterType.BOSS;
            monsters.add(new Monster(ms[0], ms[1], mt));
        }
        for (int[] is : result.itemSpawns) {
            ItemType it = ItemType.values()[Math.min(is[2], ItemType.values().length-1)];
            items.add(new Item(is[0], is[1], it));
        }

        updateFov();
        addLog("Floor " + player.floor + " — find the stairs >");
        player.score += player.floor * 5;
    }

    void movePlayer(Dir dir) {
        int nx = player.x + (dir==Dir.RIGHT?1:dir==Dir.LEFT?-1:0);
        int ny = player.y + (dir==Dir.DOWN ?1:dir==Dir.UP  ?-1:0);

        if (nx < 0 || ny < 0 || nx >= DungeonGenerator.W || ny >= DungeonGenerator.H) return;
        Tile target = map[ny][nx];
        if (target == Tile.WALL) return;

        // Attack monster in target cell
        for (Monster m : monsters) {
            if (m.alive && m.x == nx && m.y == ny) { attackMonster(m); return; }
        }

        // Move
        player.x = nx; player.y = ny;

        // Pick up items
        for (Item item : items) {
            if (!item.collected && item.x == nx && item.y == ny) {
                pickupItem(item);
            }
        }

        // Stairs
        if (target == Tile.STAIRS_DOWN) {
            if (player.floor >= 7) { victory(); return; }
            player.floor++;
            addLog("Descending to floor " + player.floor + "...");
            loadFloor();
            return;
        }

        updateFov();
    }

    void attackMonster(Monster m) {
        int dmg = Math.max(1, player.totalAtk() - m.type.def + rng.nextInt(4));
        m.hp -= dmg;
        addLog("You hit " + m.type.name + " for " + dmg + ".");
        player.score += dmg;
        if (m.hp <= 0) {
            m.alive = false;
            int xpGain = m.type.maxHp / 2;
            player.gainXp(xpGain);
            player.score += m.type.maxHp * 2;
            addLog(m.type.name + " slain! +" + xpGain + " XP");
        }
    }

    void pickupItem(Item item) {
        item.collected = true;
        if (item.type == ItemType.GOLD_COIN) {
            player.score += 10;
            addLog("Found gold! +10 score.");
            return;
        }
        player.inventory.add(item);
        addLog("Picked up: " + item.type.name);
        if (player.inventory.size() > 6) {
            Item dropped = player.inventory.remove(0);
            addLog("Inventory full — dropped " + dropped.type.name);
        }
    }

    void useSelectedItem() {
        if (player.inventory.isEmpty()) return;
        Item item = player.inventory.get(invSelected);
        if (item.type == ItemType.BOMB) {
            // Destroy walls around player
            for (int dy = -2; dy <= 2; dy++)
                for (int dx = -2; dx <= 2; dx++) {
                    int bx = player.x+dx, by = player.y+dy;
                    if (bx>0&&by>0&&bx<DungeonGenerator.W-1&&by<DungeonGenerator.H-1)
                        if (map[by][bx] == Tile.WALL) map[by][bx] = Tile.FLOOR;
                }
            addLog("BOOM! Walls destroyed.");
        } else {
            player.useItem(item);
            addLog("Used: " + item.type.name + " — " + item.type.desc);
        }
        player.inventory.remove(invSelected);
        invSelected = Math.max(0, Math.min(invSelected, player.inventory.size()-1));
        if (player.inventory.isEmpty()) state = State.PLAYING;
    }

    void gameOver() {
        if (player.score > highScore) highScore = player.score;
        state = State.GAME_OVER;
    }

    void victory() {
        player.score += 500;
        if (player.score > highScore) highScore = player.score;
        state = State.WIN;
    }

    // ─── FOV (simple raycasting) ──────────────────────────────────────────────
    void updateFov() {
        for (boolean[] row : visible) Arrays.fill(row, false);
        int range = 6;
        for (int angle = 0; angle < 360; angle++) {
            float rad = (float)(angle * Math.PI / 180);
            float rx = player.x, ry = player.y;
            for (int r = 0; r < range; r++) {
                int cx = (int)rx, cy = (int)ry;
                if (cx<0||cy<0||cx>=DungeonGenerator.W||cy>=DungeonGenerator.H) break;
                visible[cy][cx]  = true;
                explored[cy][cx] = true;
                if (map[cy][cx] == Tile.WALL) break;
                rx += (float)Math.cos(rad) * 0.5f;
                ry += (float)Math.sin(rad) * 0.5f;
            }
        }
    }

    void updateCamera() {
        camX = player.x - CAM_W/2;
        camY = player.y - CAM_H/2;
        camX = Math.max(0, Math.min(camX, DungeonGenerator.W - CAM_W));
        camY = Math.max(0, Math.min(camY, DungeonGenerator.H - CAM_H));
    }

    void addLog(String msg) {
        log.add(msg);
        if (log.size() > 20) log.remove(0);
    }

    // ─── Glyphs ───────────────────────────────────────────────────────────────
    Pair<String,Integer> tileGlyph(Tile t) {
        switch (t) {
            case WALL:        return new Pair<>("#", 0xFF334466);
            case STAIRS_DOWN: return new Pair<>(">", 0xFF00ccff);
            default:          return new Pair<>("·", 0xFF3a3a55);
        }
    }

    String monsterGlyph(MonsterType t) {
        switch (t) {
            case RAT:    return "r"; case GOBLIN: return "g"; case ORC:   return "o";
            case TROLL:  return "T"; case DEMON:  return "D"; case BOSS:  return "L";
            default:     return "?";
        }
    }

    String itemGlyph(ItemType t) {
        switch (t) {
            case HEALTH_POTION: return "!"; case POWER_POTION: return "~";
            case ARMOR_SHARD:   return "]"; case SWORD:        return "/";
            case BOMB:          return "*"; case GOLD_COIN:    return "$";
            default:            return "?";
        }
    }

    int itemColor(ItemType t) {
        switch (t) {
            case HEALTH_POTION: return 0xFFff4466; case POWER_POTION: return 0xFF44aaff;
            case ARMOR_SHARD:   return 0xFF88ccff; case SWORD:        return 0xFFffffaa;
            case BOMB:          return 0xFFff8800; case GOLD_COIN:    return 0xFFffdd00;
            default:            return 0xFFffffff;
        }
    }

    // ─── Thread control ───────────────────────────────────────────────────────
    public void pause()  { running = false; try { thread.join(); } catch (InterruptedException e) {} }
    public void resume() { running = true; thread = new Thread(this); thread.start(); }
}
