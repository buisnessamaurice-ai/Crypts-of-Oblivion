package com.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// ─── Tile types ───────────────────────────────────────────────────────────────
enum Tile { WALL, FLOOR, STAIRS_DOWN, DOOR }

// ─── Direction ────────────────────────────────────────────────────────────────
enum Dir { UP, DOWN, LEFT, RIGHT }

// ─── Item types ───────────────────────────────────────────────────────────────
enum ItemType {
    HEALTH_POTION("Health Potion", "+20 HP", 0),
    POWER_POTION("Power Potion", "+5 ATK for floor", 1),
    ARMOR_SHARD("Armor Shard", "+3 DEF permanent", 2),
    SWORD("Sharp Sword", "+8 ATK permanent", 3),
    BOMB("Bomb", "Destroys nearby walls", 4),
    GOLD_COIN("Gold", "+10 score", 5);

    final String name;
    final String desc;
    final int iconIndex;

    ItemType(String name, String desc, int iconIndex) {
        this.name = name; this.desc = desc; this.iconIndex = iconIndex;
    }
}

// ─── Item ─────────────────────────────────────────────────────────────────────
class Item {
    int x, y;
    ItemType type;
    boolean collected = false;

    Item(int x, int y, ItemType type) { this.x = x; this.y = y; this.type = type; }
}

// ─── Monster ──────────────────────────────────────────────────────────────────
enum MonsterType {
    RAT    ("Rat",     3,  1, 0,  0xFF886644),
    GOBLIN ("Goblin",  8,  3, 1,  0xFF44AA44),
    ORC    ("Orc",    15,  6, 2,  0xFF228822),
    TROLL  ("Troll",  25, 10, 3,  0xFF116611),
    DEMON  ("Demon",  40, 15, 5,  0xFFCC2222),
    BOSS   ("Lich",   80, 20, 8,  0xFF8800CC);

    final String name;
    final int maxHp, atk, def;
    final int color;

    MonsterType(String name, int maxHp, int atk, int def, int color) {
        this.name = name; this.maxHp = maxHp;
        this.atk = atk; this.def = def; this.color = color;
    }
}

class Monster {
    int x, y;
    int hp;
    MonsterType type;
    boolean alive = true;
    int moveTimer = 0;

    Monster(int x, int y, MonsterType type) {
        this.x = x; this.y = y; this.type = type; this.hp = type.maxHp;
    }

    // Simple chase AI — move toward player if in range
    void tryMove(int px, int py, Tile[][] map, List<Monster> others, Random rng) {
        if (!alive) return;
        moveTimer++;
        if (moveTimer < 2) return; // move every 2 ticks
        moveTimer = 0;

        int dx = Integer.signum(px - x);
        int dy = Integer.signum(py - y);
        int dist = Math.abs(px - x) + Math.abs(py - y);

        if (dist > 10) return; // only chase if close

        // Try direct then perpendicular
        int[][] tries = dist > 1
            ? new int[][]{{dx, 0}, {0, dy}, {-dy, dx}, {dy, -dx}}
            : new int[][]{{dx, 0}, {0, dy}};

        for (int[] d : tries) {
            int nx = x + d[0], ny = y + d[1];
            if (nx < 0 || ny < 0 || nx >= map[0].length || ny >= map.length) continue;
            Tile t = map[ny][nx];
            if (t == Tile.WALL) continue;
            boolean blocked = false;
            for (Monster m : others) {
                if (m != this && m.alive && m.x == nx && m.y == ny) { blocked = true; break; }
            }
            if (!blocked && !(nx == px && ny == py)) { x = nx; y = ny; return; }
        }
    }
}

// ─── Player ───────────────────────────────────────────────────────────────────
class Player {
    int x, y;
    int hp = 30, maxHp = 30;
    int atk = 5, def = 1;
    int tempAtk = 0;   // from power potion
    int score = 0;
    int floor = 1;
    int xp = 0, xpNext = 10, level = 1;
    List<Item> inventory = new ArrayList<>();

    int totalAtk() { return atk + tempAtk; }

    void gainXp(int amount) {
        xp += amount;
        while (xp >= xpNext) {
            xp -= xpNext;
            level++;
            xpNext = level * 12;
            maxHp += 5;
            hp = Math.min(hp + 10, maxHp);
            atk++;
        }
    }

    boolean useItem(Item item) {
        switch (item.type) {
            case HEALTH_POTION: hp = Math.min(hp + 20, maxHp); return true;
            case POWER_POTION:  tempAtk += 5; return true;
            case ARMOR_SHARD:   def += 3; return true;
            case SWORD:         atk += 8; return true;
            case GOLD_COIN:     score += 10; return true;
            case BOMB:          return true; // handled in game
        }
        return false;
    }
}
