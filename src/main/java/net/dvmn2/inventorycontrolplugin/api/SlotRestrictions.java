package net.dvmn2.inventorycontrolplugin.api;

import java.util.Collection;
import java.util.Set;

/**
 * Immutable set of restrictions of one player. A player without restrictions has {@link #none()}.
 * <p>
 * Locked cells use the {@link org.bukkit.inventory.PlayerInventory} numbering: 0..8 hotbar, 9..35 main
 * inventory, 36..39 armor (36 boots, 39 helmet), 40 offhand. Crafting cells are the personal 2x2 grid of the
 * player's own inventory: 1..4 are the grid (left to right, top to bottom), 5 is the result.
 *
 * @param lockedCells         locked inventory slots, each in {@code 0..MAX_SLOT}
 * @param lockedCraftingCells locked crafting cells, each in {@code MIN_CRAFTING_CELL..MAX_CRAFTING_CELL}
 * @throws IllegalArgumentException if a cell is outside its range
 */
public record SlotRestrictions(Set<Integer> lockedCells, Set<Integer> lockedCraftingCells) {

    /** The highest inventory slot that can be locked (the offhand). */
    public static final int MAX_SLOT = 40;

    /** The lowest crafting cell id. */
    public static final int MIN_CRAFTING_CELL = 1;

    /** The highest crafting cell id (the crafting result). */
    public static final int MAX_CRAFTING_CELL = 5;

    private static final SlotRestrictions NONE = new SlotRestrictions(Set.of(), Set.of());

    public SlotRestrictions {
        lockedCells = Set.copyOf(lockedCells);
        lockedCraftingCells = Set.copyOf(lockedCraftingCells);
        for (int slot : lockedCells) {
            if (slot < 0 || slot > MAX_SLOT) {
                throw new IllegalArgumentException("Slot out of range 0.." + MAX_SLOT + ": " + slot);
            }
        }
        for (int cell : lockedCraftingCells) {
            if (cell < MIN_CRAFTING_CELL || cell > MAX_CRAFTING_CELL) {
                throw new IllegalArgumentException("Crafting cell out of range " + MIN_CRAFTING_CELL + ".."
                        + MAX_CRAFTING_CELL + ": " + cell);
            }
        }
    }

    /** Returns the value without any restriction. */
    public static SlotRestrictions none() {
        return NONE;
    }

    /** Returns true if nothing is restricted. */
    public boolean isNone() {
        return lockedCells.isEmpty() && lockedCraftingCells.isEmpty();
    }

    /** Returns a copy with the given locked inventory slots; throws {@link IllegalArgumentException} if invalid. */
    public SlotRestrictions withLockedCells(Collection<Integer> cells) {
        return new SlotRestrictions(Set.copyOf(cells), lockedCraftingCells);
    }

    /** Returns a copy with the given locked crafting cells; throws {@link IllegalArgumentException} if invalid. */
    public SlotRestrictions withLockedCraftingCells(Collection<Integer> cells) {
        return new SlotRestrictions(lockedCells, Set.copyOf(cells));
    }
}
