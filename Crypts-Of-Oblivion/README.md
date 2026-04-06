# Crypts of Oblivion 🗡️

A roguelike dungeon crawler for Android. Procedurally generated floors, permadeath, monsters, loot, and a final boss.

---

## Gameplay

- **7 floors** of randomly generated dungeons using BSP room splitting
- **6 monster types** — Rat, Goblin, Orc, Troll, Demon, Lich boss
- **6 item types** — Health Potion, Power Potion, Armor Shard, Sword, Bomb, Gold
- **Fog of war** — raycasting visibility
- **XP & leveling** — gain stats on level up
- **Permadeath** — when you die, you start over

### Controls
| Action | Gesture |
|--------|---------|
| Move | Swipe in any direction |
| Attack | Swipe into a monster, or tap adjacent monster |
| Pick up item | Walk over it |
| Open inventory | Long-press anywhere |
| Use item | Tap item in inventory |
| Close inventory | Long-press |

---

## Setup in Android Studio (first time)

### 1. Install Android Studio
Download from [developer.android.com/studio](https://developer.android.com/studio)  
Drag to your Applications folder and open it.  
Let it install the Android SDK when prompted — takes ~5 minutes.

### 2. Open the project
- File → Open
- Navigate to this `dungeon/` folder
- Click OK
- Wait for Gradle to sync (bottom progress bar) — takes 1–2 minutes first time

### 3. Run on the emulator
- Tools → Device Manager → Create Device
- Choose "Pixel 6" → Next → download a system image (API 34) → Finish
- Click the green ▶ Run button
- The emulator boots and the game launches automatically

### 4. Run on a real phone (optional)
- On your Android phone: Settings → About Phone → tap "Build Number" 7 times
- Settings → Developer Options → enable "USB Debugging"
- Plug in via USB → trust the connection
- Select your phone in the device dropdown → click ▶ Run

---

## Project Structure

```
dungeon/
├── app/src/main/
│   ├── java/com/dungeon/
│   │   ├── MainActivity.java      # App entry point
│   │   ├── GameView.java          # Game loop, rendering, input (SurfaceView)
│   │   ├── DungeonGenerator.java  # BSP procedural map generation
│   │   └── GameData.java          # Player, Monster, Item, enums
│   └── AndroidManifest.xml
├── app/build.gradle
├── build.gradle
├── settings.gradle
└── gradle.properties
```

---

## How it works

**Map generation** uses Binary Space Partitioning (BSP):
1. Split the map area recursively into sub-rectangles
2. Carve a room in each leaf node
3. Connect sibling rooms with L-shaped corridors
4. Place stairs, monsters, and items in room centers

**Fog of war** uses 360-degree raycasting from the player position — walls block vision.

**Monster AI** is simple chase: if the player is within 10 tiles, move toward them each other tick. Attack on contact.

**Permadeath** — no save system. Die and it's over.

---

## License
MIT
