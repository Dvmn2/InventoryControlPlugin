package net.dvmn2.inventorycontrolplugin;

import net.dvmn2.inventorycontrolplugin.api.ChangeResult;
import net.dvmn2.inventorycontrolplugin.api.EquipmentPart;
import net.dvmn2.inventorycontrolplugin.api.PlayerLimitsChangeEvent.Cause;
import net.dvmn2.inventorycontrolplugin.api.PlayerLimitsChangeEvent;
import net.dvmn2.inventorycontrolplugin.api.SlotRestrictions;
import net.dvmn2.inventorycontrolplugin.model.SlotLayout;
import net.dvmn2.inventorycontrolplugin.storage.LimitsStore;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Owns the per-player restrictions and their persistence, plus the in-memory layers of other plugins.
 * <p>
 * Must be used from the server main thread only. Changes mark the state dirty; a periodic task writes a
 * snapshot asynchronously, and {@link #shutdown()} writes the final state synchronously.
 * <p>
 * There is no separate "slot limit N": {@link #setSlots} is a bulk edit of the same locked-cell set that
 * {@link #setCellLocked} edits one cell at a time.
 */
public final class LimitsManager {

    private static final long TICKS_PER_SECOND = 20L;

    /** Allowed layer source ids: a short lowercase token, e.g. the name of the calling plugin. */
    private static final Pattern SOURCE_ID = Pattern.compile("[a-z0-9_-]{1,32}");

    /** Period of the dirty-flag check, ticks. */
    private static final long SAVE_INTERVAL_TICKS = 30L * TICKS_PER_SECOND;

    private final JavaPlugin plugin;
    private final LimitsStore store;
    private final Map<UUID, SlotRestrictions> values = new HashMap<>();
    private final Map<UUID, Map<String, SlotRestrictions>> layers = new HashMap<>();

    private boolean dirty;
    private long snapshotVersion;
    private BukkitTask saveTask;

    public LimitsManager(JavaPlugin plugin, LimitsStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    // ---------- Lifecycle ----------

    /** Loads the stored restrictions. Call once before {@link #start()}. */
    public void load() {
        values.clear();
        values.putAll(store.load());
    }

    /** Starts the periodic save task. */
    public void start() {
        saveTask = plugin.getServer().getScheduler()
                .runTaskTimer(plugin, this::saveIfDirty, SAVE_INTERVAL_TICKS, SAVE_INTERVAL_TICKS);
    }

    /** Stops the save task and writes the final state synchronously. */
    public void shutdown() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        if (dirty) {
            dirty = false;
            store.write(++snapshotVersion, Map.copyOf(values));
        }
    }

    /** Returns the number of players that have any restriction. */
    public int getRestrictedPlayerCount() {
        return values.size();
    }

    // ---------- Queries ----------

    /** Returns the stored restrictions of the player; {@link SlotRestrictions#none()} if there are none. */
    public SlotRestrictions getRestrictions(UUID uuid) {
        return restrictionsOf(uuid);
    }

    /** Returns the stored restrictions united with every layer of the player. */
    public SlotRestrictions getEffectiveRestrictions(UUID uuid) {
        SlotRestrictions base = restrictionsOf(uuid);
        Map<String, SlotRestrictions> own = layers.get(uuid);
        if (own == null) {
            return base;
        }
        Set<Integer> cells = new HashSet<>(base.lockedCells());
        Set<Integer> crafting = new HashSet<>(base.lockedCraftingCells());
        for (SlotRestrictions layer : own.values()) {
            cells.addAll(layer.lockedCells());
            crafting.addAll(layer.lockedCraftingCells());
        }
        return new SlotRestrictions(cells, crafting);
    }

    /** Returns the effective locked PlayerInventory slots (0..40) of the player. The set is immutable. */
    public Set<Integer> getLockedCells(UUID uuid) {
        return getEffectiveRestrictions(uuid).lockedCells();
    }

    /** Returns the effective locked crafting cell ids (1..5) of the player. The set is immutable. */
    public Set<Integer> getLockedCraftingCells(UUID uuid) {
        return getEffectiveRestrictions(uuid).lockedCraftingCells();
    }

    /** Returns the number of currently open storage slots (hotbar + main inventory). */
    public int getOpenStorageSlots(UUID uuid) {
        Set<Integer> locked = getLockedCells(uuid);
        int open = 0;
        for (int slot : SlotLayout.storageOrder()) {
            if (!locked.contains(slot)) {
                open++;
            }
        }
        return open;
    }

    /** Returns the equipment parts that are currently closed. */
    public Set<EquipmentPart> getClosedParts(UUID uuid) {
        Set<Integer> locked = getLockedCells(uuid);
        Set<EquipmentPart> closed = EnumSet.noneOf(EquipmentPart.class);
        for (EquipmentPart part : EquipmentPart.values()) {
            if (locked.contains(part.getSlot())) {
                closed.add(part);
            }
        }
        return closed;
    }

    // ---------- Changes ----------

    /** Replaces all restrictions of the player. */
    public ChangeResult setRestrictions(UUID uuid, SlotRestrictions restrictions, Cause cause) {
        return update(uuid, cause, current -> restrictions);
    }

    /**
     * Opens the first {@code amount} storage slots (in {@link SlotLayout#storageOrder()} order) and locks the rest.
     * Armor, offhand and crafting are not touched.
     *
     * @return the outcome; {@link ChangeResult#CANCELLED} if a {@link PlayerLimitsChangeEvent} listener vetoed it
     */
    public ChangeResult setSlots(UUID uuid, int amount, Cause cause) {
        int open = SlotLayout.clamp(amount);
        return update(uuid, cause, limits -> {
            Set<Integer> cells = new HashSet<>(limits.lockedCells());
            List<Integer> order = SlotLayout.storageOrder();
            for (int i = 0; i < order.size(); i++) {
                if (i < open) {
                    cells.remove(order.get(i));
                } else {
                    cells.add(order.get(i));
                }
            }
            return limits.withLockedCells(cells);
        });
    }

    /** Opens or closes the given equipment parts. */
    public ChangeResult setPartsOpen(UUID uuid, Collection<EquipmentPart> parts, boolean open, Cause cause) {
        return update(uuid, cause, limits -> {
            Set<Integer> cells = new HashSet<>(limits.lockedCells());
            for (EquipmentPart part : parts) {
                if (open) {
                    cells.remove(part.getSlot());
                } else {
                    cells.add(part.getSlot());
                }
            }
            return limits.withLockedCells(cells);
        });
    }

    /**
     * Locks or unlocks one PlayerInventory slot.
     *
     * @throws IllegalArgumentException if the slot is outside 0..40
     */
    public ChangeResult setCellLocked(UUID uuid, int slot, boolean locked, Cause cause) {
        return update(uuid, cause, limits -> {
            Set<Integer> cells = new HashSet<>(limits.lockedCells());
            if (locked) {
                cells.add(slot);
            } else {
                cells.remove(slot);
            }
            return limits.withLockedCells(cells);
        });
    }

    /**
     * Locks or unlocks one personal crafting cell.
     *
     * @throws IllegalArgumentException if the id is outside 1..5
     */
    public ChangeResult setCraftingCellLocked(UUID uuid, int cellId, boolean locked, Cause cause) {
        return update(uuid, cause, limits -> {
            Set<Integer> cells = new HashSet<>(limits.lockedCraftingCells());
            if (locked) {
                cells.add(cellId);
            } else {
                cells.remove(cellId);
            }
            return limits.withLockedCraftingCells(cells);
        });
    }

    /**
     * Sets the layer of one source. A layer is united with the stored restrictions and with the layers of other
     * sources; it is kept in memory only, so its owner must set it again after a restart. Empty restrictions
     * remove the layer.
     *
     * @return true if the effective state may have changed
     * @throws IllegalArgumentException if the source id is not {@code [a-z0-9_-]{1,32}}
     */
    public boolean setLayer(UUID uuid, String source, SlotRestrictions restrictions) {
        checkSource(source);
        if (restrictions.isNone()) {
            return clearLayer(uuid, source);
        }
        SlotRestrictions previous = layers.computeIfAbsent(uuid, key -> new HashMap<>()).put(source, restrictions);
        return !restrictions.equals(previous);
    }

    /**
     * Removes the layer of one source.
     *
     * @return true if there was a layer to remove
     * @throws IllegalArgumentException if the source id is not {@code [a-z0-9_-]{1,32}}
     */
    public boolean clearLayer(UUID uuid, String source) {
        checkSource(source);
        Map<String, SlotRestrictions> own = layers.get(uuid);
        if (own == null) {
            return false;
        }
        boolean removed = own.remove(source) != null;
        if (own.isEmpty()) {
            layers.remove(uuid);
        }
        return removed;
    }

    /** Removes every restriction of the player. */
    public ChangeResult reset(UUID uuid, Cause cause) {
        return update(uuid, cause, limits -> SlotRestrictions.none());
    }

    // ---------- Internals ----------

    private static void checkSource(String source) {
        if (!SOURCE_ID.matcher(source).matches()) {
            throw new IllegalArgumentException("Layer source must match [a-z0-9_-]{1,32}: " + source);
        }
    }

    private SlotRestrictions restrictionsOf(UUID uuid) {
        return values.getOrDefault(uuid, SlotRestrictions.none());
    }

    /** Computes the new state, lets listeners veto it and only then stores it. */
    private ChangeResult update(UUID uuid, Cause cause, UnaryOperator<SlotRestrictions> change) {
        SlotRestrictions current = restrictionsOf(uuid);
        SlotRestrictions updated = change.apply(current);
        if (updated.equals(current)) {
            return ChangeResult.SUCCESS;
        }
        PlayerLimitsChangeEvent event = new PlayerLimitsChangeEvent(uuid, current, updated, cause);
        plugin.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return ChangeResult.CANCELLED;
        }
        if (updated.isNone()) {
            values.remove(uuid);
        } else {
            values.put(uuid, updated);
        }
        dirty = true;
        return ChangeResult.SUCCESS;
    }

    private void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        long version = ++snapshotVersion;
        // SlotRestrictions is immutable, so the copy is a consistent snapshot that is safe to hand to another thread.
        Map<UUID, SlotRestrictions> snapshot = Map.copyOf(values);
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            if (!store.write(version, snapshot) && plugin.isEnabled()) {
                plugin.getServer().getScheduler().runTask(plugin, () -> dirty = true);
            }
        });
    }
}
