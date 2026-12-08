package net.dvmn2.inventorycontrolplugin.api;

import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * API for other plugins. Obtain with:
 * <pre>
 * InventoryControlApi api = Bukkit.getServicesManager().load(InventoryControlApi.class);
 * </pre>
 * All methods MUST be called from the server main thread. Restrictions are stored by UUID, so the player of
 * the query and change methods may be offline. Every change fires a cancellable {@link PlayerLimitsChangeEvent}
 * with the cause {@link PlayerLimitsChangeEvent.Cause#API} and is applied to an online player immediately.
 */
public interface InventoryControlApi {

    /**
     * Returns the stored restrictions of a player, whatever the player's game mode or permissions.
     *
     * @param playerId UUID of the player
     * @return the restrictions; {@link SlotRestrictions#none()} if there are none
     */
    SlotRestrictions getRestrictions(UUID playerId);

    /**
     * Returns the number of open storage slots (hotbar and main inventory) of a player.
     *
     * @param playerId UUID of the player
     * @return the number of open slots, 0..36
     */
    int getOpenStorageSlots(UUID playerId);

    /**
     * Returns the equipment parts that are closed for a player.
     *
     * @param playerId UUID of the player
     * @return the closed parts; an empty set if all are open
     */
    Set<EquipmentPart> getClosedParts(UUID playerId);

    /**
     * Returns true if the player may currently use the slot. Unlike {@link #getRestrictions}, this accounts for
     * the exemptions of creative mode and the bypass permission.
     *
     * @param player an online player
     * @param slot   a {@link org.bukkit.inventory.PlayerInventory} slot, 0..40
     * @return true if the slot is usable
     */
    boolean isSlotUnlocked(Player player, int slot);

    /**
     * Returns true if the player has the client mod installed.
     *
     * @param player an online player
     * @return true if the mod handshake was received
     */
    boolean hasMod(Player player);

    /**
     * Replaces all restrictions of a player.
     *
     * @param playerId     UUID of the player
     * @param restrictions the new restrictions
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     */
    ChangeResult setRestrictions(UUID playerId, SlotRestrictions restrictions);

    /**
     * Opens the first {@code amount} storage slots (hotbar first, then the main inventory from the bottom row up)
     * and locks the rest. Armor, offhand and crafting are not touched.
     *
     * @param playerId UUID of the player
     * @param amount   the number of slots to open, 0..36
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     * @throws IllegalArgumentException if {@code amount} is outside 0..36
     */
    ChangeResult setOpenStorageSlots(UUID playerId, int amount);

    /**
     * Opens or closes equipment parts.
     *
     * @param playerId UUID of the player
     * @param parts    the parts to change
     * @param open     true to open, false to close
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     */
    ChangeResult setPartsOpen(UUID playerId, Collection<EquipmentPart> parts, boolean open);

    /**
     * Locks or unlocks one inventory slot.
     *
     * @param playerId UUID of the player
     * @param slot     a {@link org.bukkit.inventory.PlayerInventory} slot, 0..40
     * @param locked   true to lock, false to unlock
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     * @throws IllegalArgumentException if {@code slot} is outside 0..40
     */
    ChangeResult setCellLocked(UUID playerId, int slot, boolean locked);

    /**
     * Locks or unlocks one cell of the personal crafting grid.
     *
     * @param playerId UUID of the player
     * @param cellId   cell id, 1..5 (see {@link SlotRestrictions})
     * @param locked   true to lock, false to unlock
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     * @throws IllegalArgumentException if {@code cellId} is outside 1..5
     */
    ChangeResult setCraftingCellLocked(UUID playerId, int cellId, boolean locked);

    /**
     * Removes every restriction of a player.
     *
     * @param playerId UUID of the player
     * @return {@link ChangeResult#SUCCESS} or {@link ChangeResult#CANCELLED}
     */
    ChangeResult reset(UUID playerId);

    /**
     * Returns the stored restrictions united with the layers of every source: what the player actually cannot use.
     * Unlike {@link #isSlotUnlocked}, game mode and permissions are not considered.
     *
     * @param playerId UUID of the player
     * @return the effective restrictions; {@link SlotRestrictions#none()} if there are none
     */
    SlotRestrictions getEffectiveRestrictions(UUID playerId);

    /**
     * Sets the restrictions of one source. A layer is united with the stored restrictions and with the layers of
     * other sources, so a plugin can lock slots without overwriting what an administrator or another plugin set.
     * Layers are kept in memory only and fire no {@link PlayerLimitsChangeEvent}; the owner must set its layer
     * again after a restart and when the player joins. Empty restrictions remove the layer. Applied to an online
     * player immediately.
     *
     * @param playerId     UUID of the player
     * @param source       id of the layer owner, {@code [a-z0-9_-]{1,32}}, e.g. the plugin name in lowercase
     * @param restrictions the slots and crafting cells the source locks
     * @throws IllegalArgumentException if the source id has an invalid format
     */
    void setLayer(UUID playerId, String source, SlotRestrictions restrictions);

    /**
     * Removes the layer of one source. Does nothing if there is none.
     *
     * @param playerId UUID of the player
     * @param source   id of the layer owner, {@code [a-z0-9_-]{1,32}}
     * @throws IllegalArgumentException if the source id has an invalid format
     */
    void clearLayer(UUID playerId, String source);
}
