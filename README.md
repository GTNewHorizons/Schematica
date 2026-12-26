## Welcome to Schematica GTNH!

Changes from Original:
- Store Coordinates & rotation of schematics per world/server. No more re-entering coordinates for large builds!
- Fix heavy lag when having lotr armor stands/weapon racks in loaded schematic
- Updated Chinese translation

### Optional server placement cube

Set `server.placementRadius` to **4–16** and leave `server.printerEnabled` enabled. Reconnect to negotiate a cube centered on the player's feet (radius 8 means 17×17×17). The default **3**, an older peer or no server mod keeps the original printer behavior. Client settings cannot grant extra reach.

The extended area accepts one supported, single-click block placement per tick. Both the support and the destination must be loaded, permitted and in the cube. It does not extend mining, activation, custom item actions, slabs or multi-step placements. The real held item goes through Forge placement, including claim events and survival consumption.

### Schematic compatibility

- Schematica reads `.schematic` and `.schemplus` files automatically. New saves use classic block ID encoding up to 4095 and support IDs up to 24 bits when needed. Older readers may truncate wide IDs or extended metadata.
- Schematic downloads require matching download protocol versions on the client and server.
