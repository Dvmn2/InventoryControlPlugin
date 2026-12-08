# InventoryControlPlugin

Paper plugin that locks individual player inventory slots (hotbar, main inventory, armor, offhand and the personal 2x2 crafting grid) and tells the client mod which slots to draw as locked. Type: Paper plugin. Companion client mod: `InventoryControl`.

## Requirements
- Minecraft 1.21.11, Paper, Java 21
- Companion mod `InventoryControl` >= 2.0.0 (optional; protocol 1)

## Build and run
```bash
./gradlew build      # build/libs/InventoryControlPlugin-<version>.jar
./gradlew runServer  # Paper 1.21.11 test server
```

## Architecture
Package root: `net.dvmn2.inventorycontrolplugin`.

```text
InventoryControlPlugin        composition root
InventoryControlApiImpl       implementation of the public API
InventoryControlSettings      record: parsed config.yml
InventoryManager              enforcement and mod sync
LimitsManager                 per-player restrictions and persistence
InventoryListener             Bukkit events that block locked slots
Lang                          RU/EN MiniMessage messages
Permissions                   permission node constants
command/InventoryControlCommand
gui/SlotOverviewGui, SlotOverviewGuiListener, SlotOverviewHolder
api/InventoryControlApi, ChangeResult, EquipmentPart, SlotRestrictions, PlayerLimitsChangeEvent
model/CraftingCell, SlotLayout, LockedSlotsPacket
storage/LimitsStore
util/Wire
```

| Class | Responsibility |
|---|---|
| `InventoryControlPlugin` | wiring, enable/disable order, `reloadAll()` |
| `InventoryControlSettings` | immutable settings; `parse` validates ranges and falls back to defaults |
| `LimitsManager` | owns `SlotRestrictions` per UUID, fires `PlayerLimitsChangeEvent` before every change, dirty flag, periodic asynchronous save |
| `InventoryControlApiImpl` | thin layer over the managers; applies a successful change to an online player |
| `InventoryManager` | `enforce(Player)`: moves items out of locked slots, clears locked crafting cells, keeps the held slot open, sends `LockedSlotsPacket`; periodic task; mod check |
| `InventoryListener` | click, drag, hand swap, hotbar selection, pickup, armor right-click, dispenser, join/quit, mod channel registration, game mode change |
| `SlotOverviewGui` | 54-slot overview window; static `open`, `render`, `toggle`, `closeAll` |
| `SlotOverviewGuiListener` | makes the overview window read-only; a click on a pane toggles the cell |
| `LimitsStore` | reads and writes `players.yml` |
| `LockedSlotsPacket` | S2C packet record and its encoder |
| `SlotLayout` | slot numbering and the storage opening order |

Threading:
- All Bukkit API calls, `LimitsManager` and `InventoryManager` run on the main thread only.
- `LimitsManager` copies the immutable state into a snapshot on the main thread; `LimitsStore.write` runs asynchronously and drops snapshots older than the last one written.
- The only static mutable state is the language in `Lang` (volatile).

Lifecycle:
1. Enable: `saveDefaultConfig`, parse settings and set the `Lang` language, `LimitsManager.load`, create `InventoryManager`, register `SlotOverviewGuiListener` then `InventoryListener`, register the command, register the API service, `LimitsManager.start` (30 s save task), `InventoryManager.start` (register the outgoing channel, start the periodic enforcement task).
2. Disable: close every open overview window, `InventoryManager.shutdown` (cancel task, unregister channel), `LimitsManager.shutdown` (cancel task, synchronous final save if dirty).
3. Reload (`/inventorycontrol reload`): re-read `config.yml`; the enforcement task is rescheduled with the new interval.

## Public API
Package `net.dvmn2.inventorycontrolplugin.api`. Obtain the service on the main thread:

```java
InventoryControlApi api = Bukkit.getServicesManager().load(InventoryControlApi.class);
```

| Type | Purpose |
|---|---|
| `InventoryControlApi` | queries and changes of restrictions, by UUID (offline players are allowed) |
| `SlotRestrictions` | immutable record of locked inventory slots (0..40) and crafting cells (1..5); `none()`, `withLockedCells`, `withLockedCraftingCells` |
| `EquipmentPart` | helmet, chestplate, leggings, boots, offhand |
| `ChangeResult` | `SUCCESS` or `CANCELLED` |
| `PlayerLimitsChangeEvent` | cancellable, fired before every change with the old and new restrictions and a `Cause` (`COMMAND`, `GUI`, `API`) |

Rules:
- All methods MUST be called from the main thread.
- A change that would not alter anything returns `SUCCESS` and fires no event.
- A change fires the event first; if a listener cancels it nothing is stored and the result is `CANCELLED`. This also applies to the command and the overview window, which tell the administrator that another plugin vetoed the change.
- `getRestrictions` returns the stored state. `getEffectiveRestrictions` returns the stored state united with every layer. `isSlotUnlocked(Player, slot)` is the effective state: creative mode and `inventorycontrol.bypass` always unlock.
- Layers (`setLayer`, `clearLayer`) let a plugin lock slots without overwriting the stored state or the layers of other plugins. A layer is identified by a source id (`[a-z0-9_-]{1,32}`), lives in memory only and fires no `PlayerLimitsChangeEvent`; its owner sets it again after a restart and on join. The enforcement, the mod packet, `/inventorycontrol get` and the overview window use the effective state.
- A slot outside 0..40, a crafting cell outside 1..5 or a slot count outside 0..36 throws `IllegalArgumentException`.

## Protocol
| Channel | Direction | Protocol | Format |
|---|---|---|---|
| `dvmn2:ic_locked` | S2C | 1 | `LockedSlotsPacket` Javadoc |

Rules:
- The packet always carries the full state (locked inventory slots 0..40, locked crafting cells 1..5) and replaces the previous state on the client.
- Any change of the wire format MUST increase `LockedSlotsPacket.PROTOCOL`; a client that does not support the received protocol ignores the packet.
- A client has the mod if it registered the channel (`Player#getListeningPluginChannels`). There is no client-to-server packet.
- Plugin 2.x and mod 2.x use protocol 1; adding the public API did not change the protocol or the data format. Mod 1.x used the channel `dvmn2:locked_slots` without a protocol field and is not compatible.

## Data and files
| File | Format | Notes |
|---|---|---|
| `plugins/InventoryControlPlugin/config.yml` | YAML | settings, see `MODRINTH.md` |
| `plugins/InventoryControlPlugin/players.yml` | YAML, `version: 1` | per-player restrictions |

```yaml
version: 1
players:
  123e4567-e89b-12d3-a456-426614174000:
    locked-cells: [36, 5]         # PlayerInventory slots 0..40
    locked-crafting-cells: [1, 5] # crafting cell ids 1..5
```

- Players without restrictions have no entry.
- Writes go to `players.yml.tmp` and are moved over the target atomically.
- Invalid entries are skipped with a warning when loading. Unknown fields are ignored; a newer `version` only logs a warning.
- A file without `version` (the pre-2.0 flat format) is renamed to `players.yml.bak` and ignored. There is no migration.

## Conventions and constraints
- `SlotOverviewGuiListener` is registered before `InventoryListener`. Both use `HIGH` priority; the first one cancels clicks in the overview window so that `ignoreCancelled` handlers of the second one skip them.
- Locked slots are always empty. Items that get there anyway are moved on the next tick to open storage slots (hotbar first, then the main inventory from the bottom row up) and the remainder is dropped with a 40 tick pickup delay.
- `onPickup` cancels the pickup when there is no open slot at all; otherwise the item would be picked up and dropped in a loop.
- `onInteract` deliberately does not filter by hand: the event is idempotent (it only denies item use) and filtering would allow wearing armor from the offhand into a closed part.
- Creative mode and `inventorycontrol.bypass` bypass every restriction; the mod receives an empty state for them.
- `/inventorycontrol set` is a bulk edit of the same locked-cell set that `cell` edits; there is no separate limit value.
- Command arguments use `ArgumentTypes.players()`, so selectors such as `@a` work; `gui` takes a single player and uses the command executor as the viewer.
- The overview window shows effective locks but edits only the stored state: opening a cell that a layer locks does not unlock it. `LimitsManager` keeps layers in a separate map and never writes them to `players.yml`.
- Messages with dynamic values MUST use `TagResolver` placeholders, never string concatenation.

## License
All rights reserved.
