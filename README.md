## Welcome to Schematica GTNH!

Changes from Original:
- Store Coordinates & rotation of schematics per world/server. No more re-entering coordinates for large builds!
- Fix heavy lag when having lotr armor stands/weapon racks in loaded schematic
- Updated Chinese translation

### Optional AE2 materials

With AE2 installed, enable `server.allowAE2` and `server.printerEnabled` on the server, and `printer.useAE2` on the client. Reconnect after changing server settings. Carry a charged, linked AE2 wireless terminal in your main inventory or hotbar. The first accessible terminal is used. You must be within range of an active access point in your dimension and have both extract and inject permission on a powered grid.

In survival, the printer uses carried stock first. For ordinary untagged block items it can request **one** exact item at a time into an empty swap-enabled hotbar slot or main inventory slot. Leave a printer swap slot enabled. Placement still uses the normal printer; if it fails, the item stays in your inventory. Each pull costs one AE from the terminal. If the slot fills during extraction, the item waits for inventory space. If the terminal could not pay, the next authorized pull pays for that item instead of extracting another.

Materials shows carried and simulated extractable AE2 stock separately for visible rows. Required is the amount left after placed blocks, inventory and available wireless stock. Counts refresh about once per second and do not reserve items or use power. Only ordinary block placements can use wireless stock. Attachments such as Carpenter’s covers still require carried items, even when they share a row with an ordinary block. Unsupported items (including tagged items), missing server support or lost access show AE2 as unavailable.

### Schematic compatibility

- Schematica reads `.schematic` and `.schemplus` files automatically. New saves use classic block ID encoding up to 4095 and support IDs up to 24 bits when needed. Older readers may truncate wide IDs or extended metadata.
- Schematic downloads require matching download protocol versions on the client and server.
