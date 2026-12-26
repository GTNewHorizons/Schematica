## Welcome to Schematica GTNH!

Changes from Original:
- Store Coordinates & rotation of schematics per world/server. No more re-entering coordinates for large builds!
- Fix heavy lag when having lotr armor stands/weapon racks in loaded schematic
- Updated Chinese translation

### Optional server placement cube

Set `server.placementRadius` to **4–16** and leave `server.printerEnabled` enabled. Reconnect to negotiate a cube centered on the player's feet (radius 8 means 17×17×17). The default **3**, an older peer or no server mod keeps the original printer behavior. Client settings cannot grant extra reach.

**Server owners:** anti-cheat plugins may flag, cancel or punish placements beyond normal reach. Test yours, or exempt these placements, before raising the radius. At 3 the printer only sends ordinary clicks, but `Place Instantly` can still send many of them at once.

Beyond normal reach the printer sends its usual clicks through Schematica. The server checks the cube and its own `server.placementsPerTick` limit (1–255 per player, default 64), then handles each click like any other, so claims, placement rules and survival consumption still apply. The printer waits for the server's answers before its next pass.

Mining, tools and opening or using blocks keep their normal reach, so some multi-step blocks (e.g. Carpenter's covers) are finished when you get closer.

### Schematic compatibility

- Schematica reads `.schematic` and `.schemplus` files automatically. New saves use classic block ID encoding up to 4095 and support IDs up to 24 bits when needed. Older readers may truncate wide IDs or extended metadata.
- Schematic downloads require matching download protocol versions on the client and server.
