# InventoryControlPlugin

Paper plugin that lets administrators lock individual inventory slots of players: part of the hotbar and inventory, armor, the offhand and the personal 2x2 crafting grid.

## Features
- Open only the first N of the 36 hotbar and inventory slots, or lock single slots.
- Close or open helmet, chestplate, leggings, boots and offhand.
- Lock single cells of the personal crafting grid and the crafting result.
- A locked slot is always empty: items that end up there are moved to an open slot, and what does not fit is dropped next to the player.
- Visual overview of a player's cells with click-to-toggle.
- Optional client mod that draws locked slots and ignores clicks on them; can be required.
- Messages in Russian and English.

## Requirements
- Paper 1.21.11, Java 21
- No other plugins are required.

## Installation
1. Put `InventoryControlPlugin-<version>.jar` into the `plugins` folder.
2. Start the server; `plugins/InventoryControlPlugin/config.yml` is created.
3. Give administrators the `inventorycontrol.admin` permission.

## Commands
Everything below can be shortened with a player selector such as `@a`, except `gui`, which takes one player.

| Command | Permission | Description |
|---|---|---|
| `/inventorycontrol set <players> <0..36>` | `inventorycontrol.manage` | Open the first N hotbar and inventory slots, lock the rest |
| `/inventorycontrol cell <players> <0..35> lock\|unlock` | `inventorycontrol.manage` | Lock or unlock one hotbar or inventory slot |
| `/inventorycontrol equip <players> <part> open\|closed` | `inventorycontrol.manage` | Open or close equipment |
| `/inventorycontrol crafting <players> <1..5> lock\|unlock` | `inventorycontrol.manage` | Lock or unlock a personal crafting cell |
| `/inventorycontrol gui <player>` | `inventorycontrol.manage` | Open the overview window; click a pane to toggle a cell |
| `/inventorycontrol get <players>` | `inventorycontrol.manage` | Show the current restrictions |
| `/inventorycontrol reset <players>` | `inventorycontrol.manage` | Remove every restriction |
| `/inventorycontrol reload` | `inventorycontrol.reload` | Reload `config.yml` |

Slot numbers for `cell`: 0-8 is the hotbar, 9-35 is the main inventory (9-17 top row, 27-35 bottom row).

With `set`, slots open in this order: the hotbar left to right, then the bottom inventory row, then the middle row, then the top row, each left to right. `set` does not touch armor, offhand or crafting.

`equip` parts: `helmet`, `chestplate`, `leggings`, `boots`, `offhand`, `armor` (the four armor parts), `all` (armor and offhand).

`crafting` cells: `1` top left, `2` top right, `3` bottom left, `4` bottom right, `5` the result slot. These are the cells of the 2x2 grid in the player's own inventory, not a crafting table.

## Permissions
| Permission | Default | Description |
|---|---|---|
| `inventorycontrol.manage` | op | `set`, `cell`, `equip`, `crafting`, `gui`, `get` and `reset` |
| `inventorycontrol.reload` | op | `reload` |
| `inventorycontrol.admin` | op | All administrative permissions (`manage` and `reload`) |
| `inventorycontrol.bypass` | nobody | Ignore every restriction and the client mod requirement |

Players in creative mode are never restricted.

## Configuration
File: `plugins/InventoryControlPlugin/config.yml`. Apply changes with `/inventorycontrol reload`.

| Key | Type | Default | Range | Description |
|---|---|---|---|---|
| `settings.language` | string | `auto` | `ru`, `en`, `auto` | Message language. `auto` follows each player's client language; the console always gets English |
| `settings.require-client-mod` | boolean | `false` | `true`, `false` | Kick players that do not have the client mod. Applies to players who join after the change |
| `settings.mod-check-timeout-seconds` | int | `10` | `1..300` | Seconds a joining player has to report the mod before being kicked. Only used when `settings.require-client-mod` is `true` |
| `settings.enforce-interval-ticks` | int | `5` | `1..100` | How often every online player's inventory is re-checked, in ticks. Lower values react faster, higher values cost less |

```yaml
settings:
  language: auto
  require-client-mod: true
  mod-check-timeout-seconds: 15
  enforce-interval-ticks: 5
```

## Data
- `plugins/InventoryControlPlugin/players.yml` stores the restrictions of every player. It is saved about every 30 seconds after a change and when the server stops.
- Backup: copy `players.yml`; it is written atomically, so a copy is always consistent.
- Reset one player with `/inventorycontrol reset <player>`. Reset everything by stopping the server and deleting `players.yml`.
- A `players.yml` from plugin versions before 2.0 is not read. It is renamed to `players.yml.bak` on the first start.

## Companion mod
The client mod `InventoryControl` (version 2.x) draws locked slots on the hotbar and in inventory screens and ignores clicks on them. The plugin works without it: the limits are enforced by the server either way, but players see items jump out of locked slots instead of seeing the slots locked.

Related settings: `settings.require-client-mod`, `settings.mod-check-timeout-seconds` and the `inventorycontrol.bypass` permission.

## Troubleshooting
| Problem | Solution |
|---|---|
| Players are kicked on join | `settings.require-client-mod` is `true`. Install the mod 2.x on the client, or give the player `inventorycontrol.bypass`, or set the option to `false` |
| The mod is installed but slots are not shown | Mod and plugin must both be version 2.x. Mod 1.x is not compatible. Also check that the player is not in creative mode and has no `inventorycontrol.bypass` |
| Items appear on the ground when a slot gets locked | There was no free open slot for them; this is intended |
| `players.yml.bak` appeared | The old pre-2.0 file was set aside; restrictions from it must be set again |
| Commands are not shown | The player lacks `inventorycontrol.manage` or `inventorycontrol.reload` |

## License
All rights reserved.
