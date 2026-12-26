## Welcome to Schematica GTNH!

Changes from Original:
- Store Coordinates & rotation of schematics per world/server. No more re-entering coordinates for large builds!
- Fix heavy lag when having lotr armor stands/weapon racks in loaded schematic
- Updated Chinese translation

### Optional AE2 materials

With AE2 installed, enable `server.allowAE2` and `server.printerEnabled` on the server, and `printer.useAE2` on the client. Reconnect after changing server settings. Carry a charged, linked AE2 wireless terminal in a Baubles slot, your main inventory or your hotbar. Baubles slots are checked first, and the first accessible terminal is used. The terminal must be able to reach its network as usual, and you need extract permission.

In survival the printer uses carried stock first. `printer.ae2BatchSize` (1–64, default 64) limits each pull to one type of ordinary untagged block needed in the current scan. Set it to 1 for single-item pulls. Leave a printer swap slot enabled and space in your inventory. Each block withdrawn costs one AE. If you move or placement fails, unused blocks stay in your inventory.

Materials shows carried and simulated extractable AE2 stock separately for visible rows. Required is the amount left after placed blocks, inventory and available wireless stock. Counts refresh about once per second and do not reserve items or use power. Only ordinary block placements can use wireless stock. Attachments such as Carpenter’s covers still require carried items, even when they share a row with an ordinary block. Unsupported items (including tagged items), missing server support or lost access show AE2 as unavailable.

### Schematic compatibility

- Schematica reads `.schematic` and `.schemplus` files automatically. New saves use classic block ID encoding up to 4095 and support IDs up to 24 bits when needed. Older readers may truncate wide IDs or extended metadata.
- Schematic downloads require matching download protocol versions on the client and server.
