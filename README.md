## Welcome to Schematica GTNH!

Changes from Original:
- Store Coordinates & rotation of schematics per world/server. No more re-entering coordinates for large builds!
- Fix heavy lag when having lotr armor stands/weapon racks in loaded schematic
- Updated Chinese translation

### Optional server placement cube

Set `server.placementRadius` to **4–16** and leave `server.printerEnabled` enabled. Reconnect to negotiate a cube centered on the player's feet (radius 8 means 17×17×17). The default **3**, an older peer or no server mod keeps the original printer behavior. Client settings cannot grant extra reach.

The extended area accepts at most one placement per server tick. Both the support and destination must be loaded, permitted and in the cube. The printer waits for the server's inventory update before reusing a slot. Forge still handles placement, claims and survival consumption.

Only known single-cell building blocks (e.g. stone, wood, glass, wool) qualify. The extension excludes blocks with unverified placement callbacks, chests, pumpkins, slabs, tools, mining and activation. Normal printer actions keep their original scan area.

### Schematic compatibility

- Schematica reads `.schematic` and `.schemplus` files automatically. New saves use classic block ID encoding up to 4095 and support IDs up to 24 bits when needed. Older readers may truncate wide IDs or extended metadata.
- Schematic downloads require matching download protocol versions on the client and server.
