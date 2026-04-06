package com.dungeon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class DungeonGenerator {

    public static final int W = 40;
    public static final int H = 28;

    // BSP node
    static class Node {
        int x, y, w, h;
        Node left, right;
        int[] room; // {rx, ry, rw, rh}

        Node(int x, int y, int w, int h) { this.x = x; this.y = y; this.w = w; this.h = h; }

        int[] center() {
            if (room != null) return new int[]{room[0] + room[2]/2, room[1] + room[3]/2};
            if (left != null && right != null) {
                int[] lc = left.center(), rc = right.center();
                return new int[]{(lc[0]+rc[0])/2, (lc[1]+rc[1])/2};
            }
            return new int[]{x + w/2, y + h/2};
        }
    }

    public static class DungeonResult {
        public Tile[][] map;
        public int startX, startY;
        public List<int[]> monsterSpawns = new ArrayList<>();
        public List<int[]> itemSpawns    = new ArrayList<>();
    }

    public static DungeonResult generate(int floor, Random rng) {
        Tile[][] map = new Tile[H][W];
        // Fill with walls
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
                map[y][x] = Tile.WALL;

        List<Node> leaves = new ArrayList<>();
        Node root = new Node(1, 1, W-2, H-2);
        split(root, rng, 0, leaves);
        carveRooms(root, map, rng);
        connectRooms(root, map);

        DungeonResult result = new DungeonResult();
        result.map = map;

        // Place stairs in a random leaf room far from start
        Node startLeaf = leaves.get(0);
        int[] startCenter = startLeaf.center();
        result.startX = startCenter[0];
        result.startY = startCenter[1];

        Node stairsLeaf = leaves.get(leaves.size()-1);
        int[] sc = stairsLeaf.center();
        map[sc[1]][sc[0]] = Tile.STAIRS_DOWN;

        // Spawn monsters
        int monsterCount = 4 + floor * 2;
        for (int i = 1; i < Math.min(leaves.size(), monsterCount+1); i++) {
            int[] c = leaves.get(i % leaves.size()).center();
            if (Math.abs(c[0]-result.startX) + Math.abs(c[1]-result.startY) > 3)
                result.monsterSpawns.add(new int[]{c[0], c[1], monsterTier(floor, rng)});
        }

        // Scatter extra monsters
        for (int i = 0; i < floor; i++) {
            for (int attempt = 0; attempt < 20; attempt++) {
                int rx = 1 + rng.nextInt(W-2), ry = 1 + rng.nextInt(H-2);
                if (map[ry][rx] == Tile.FLOOR
                    && Math.abs(rx-result.startX)+Math.abs(ry-result.startY) > 4) {
                    result.monsterSpawns.add(new int[]{rx, ry, monsterTier(floor, rng)});
                    break;
                }
            }
        }

        // Spawn items
        int itemCount = 3 + rng.nextInt(3);
        for (int i = 0; i < itemCount; i++) {
            for (int attempt = 0; attempt < 30; attempt++) {
                int rx = 1 + rng.nextInt(W-2), ry = 1 + rng.nextInt(H-2);
                if (map[ry][rx] == Tile.FLOOR) {
                    result.itemSpawns.add(new int[]{rx, ry, randomItem(floor, rng)});
                    break;
                }
            }
        }

        return result;
    }

    // BSP split
    static void split(Node node, Random rng, int depth, List<Node> leaves) {
        if (depth > 4 || node.w < 10 || node.h < 10) { leaves.add(node); return; }
        boolean horizontal = node.w > node.h ? false : node.h > node.w ? true : rng.nextBoolean();
        if (horizontal) {
            int split = node.h/3 + rng.nextInt(node.h/3);
            node.left  = new Node(node.x, node.y, node.w, split);
            node.right = new Node(node.x, node.y+split, node.w, node.h-split);
        } else {
            int split = node.w/3 + rng.nextInt(node.w/3);
            node.left  = new Node(node.x, node.y, split, node.h);
            node.right = new Node(node.x+split, node.y, node.w-split, node.h);
        }
        split(node.left,  rng, depth+1, leaves);
        split(node.right, rng, depth+1, leaves);
    }

    // Carve rooms in leaves
    static void carveRooms(Node node, Tile[][] map, Random rng) {
        if (node.left == null && node.right == null) {
            int rw = Math.max(4, node.w - 2 - rng.nextInt(3));
            int rh = Math.max(3, node.h - 2 - rng.nextInt(3));
            int rx = node.x + 1 + rng.nextInt(Math.max(1, node.w - rw - 1));
            int ry = node.y + 1 + rng.nextInt(Math.max(1, node.h - rh - 1));
            rw = Math.min(rw, W - rx - 1);
            rh = Math.min(rh, H - ry - 1);
            node.room = new int[]{rx, ry, rw, rh};
            for (int y = ry; y < ry+rh; y++)
                for (int x = rx; x < rx+rw; x++)
                    if (y > 0 && y < H-1 && x > 0 && x < W-1)
                        map[y][x] = Tile.FLOOR;
        } else {
            if (node.left  != null) carveRooms(node.left,  map, rng);
            if (node.right != null) carveRooms(node.right, map, rng);
        }
    }

    // Connect sibling rooms with L-shaped corridors
    static void connectRooms(Node node, Tile[][] map) {
        if (node.left == null || node.right == null) return;
        connectRooms(node.left,  map);
        connectRooms(node.right, map);
        int[] lc = node.left.center(), rc = node.right.center();
        // horizontal then vertical
        int x = Math.min(lc[0], rc[0]), ex = Math.max(lc[0], rc[0]);
        for (int i = x; i <= ex; i++) if (lc[1] > 0 && lc[1] < H-1) map[lc[1]][i] = Tile.FLOOR;
        int y = Math.min(lc[1], rc[1]), ey = Math.max(lc[1], rc[1]);
        for (int i = y; i <= ey; i++) if (rc[0] > 0 && rc[0] < W-1) map[i][rc[0]] = Tile.FLOOR;
    }

    static int monsterTier(int floor, Random rng) {
        int max = Math.min(floor, MonsterType.values().length - 1);
        return rng.nextInt(max + 1);
    }

    static int randomItem(int floor, Random rng) {
        // Weight toward useful items
        int roll = rng.nextInt(10);
        if (roll < 4) return 0; // health potion
        if (roll < 6) return 1; // power potion
        if (roll < 7) return 2; // armor shard
        if (roll < 8) return 3; // sword
        if (roll < 9) return 4; // bomb
        return 5; // gold
    }
}
