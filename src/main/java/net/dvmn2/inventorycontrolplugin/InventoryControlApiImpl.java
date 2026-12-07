package net.dvmn2.inventorycontrolplugin;

import net.dvmn2.inventorycontrolplugin.api.ChangeResult;
import net.dvmn2.inventorycontrolplugin.api.EquipmentPart;
import net.dvmn2.inventorycontrolplugin.api.InventoryControlApi;
import net.dvmn2.inventorycontrolplugin.api.PlayerLimitsChangeEvent.Cause;
import net.dvmn2.inventorycontrolplugin.api.SlotRestrictions;
import net.dvmn2.inventorycontrolplugin.model.SlotLayout;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;

/**
 * Implementation of {@link InventoryControlApi}. Delegates to the managers and applies every change to the
 * inventory of an online player. Main thread only.
 */
public final class InventoryControlApiImpl implements InventoryControlApi {

    private final LimitsManager limits;
    private final InventoryManager inventories;

    public InventoryControlApiImpl(LimitsManager limits, InventoryManager inventories) {
        this.limits = limits;
        this.inventories = inventories;
    }

    @Override
    public SlotRestrictions getRestrictions(UUID playerId) {
        return limits.getRestrictions(playerId);
    }

    @Override
    public int getOpenStorageSlots(UUID playerId) {
        return limits.getOpenStorageSlots(playerId);
    }

    @Override
    public Set<EquipmentPart> getClosedParts(UUID playerId) {
        return limits.getClosedParts(playerId);
    }

    @Override
    public boolean isSlotUnlocked(Player player, int slot) {
        return inventories.isSlotUnlocked(player, slot);
    }

    @Override
    public boolean hasMod(Player player) {
        return inventories.hasMod(player);
    }

    @Override
    public ChangeResult setRestrictions(UUID playerId, SlotRestrictions restrictions) {
        return applied(playerId, limits.setRestrictions(playerId, restrictions, Cause.API));
    }

    @Override
    public ChangeResult setOpenStorageSlots(UUID playerId, int amount) {
        if (amount < 0 || amount > SlotLayout.MAX_SLOTS) {
            throw new IllegalArgumentException("Amount out of range 0.." + SlotLayout.MAX_SLOTS + ": " + amount);
        }
        return applied(playerId, limits.setSlots(playerId, amount, Cause.API));
    }

    @Override
    public ChangeResult setPartsOpen(UUID playerId, Collection<EquipmentPart> parts, boolean open) {
        return applied(playerId, limits.setPartsOpen(playerId, parts, open, Cause.API));
    }

    @Override
    public ChangeResult setCellLocked(UUID playerId, int slot, boolean locked) {
        return applied(playerId, limits.setCellLocked(playerId, slot, locked, Cause.API));
    }

    @Override
    public ChangeResult setCraftingCellLocked(UUID playerId, int cellId, boolean locked) {
        return applied(playerId, limits.setCraftingCellLocked(playerId, cellId, locked, Cause.API));
    }

    @Override
    public ChangeResult reset(UUID playerId) {
        return applied(playerId, limits.reset(playerId, Cause.API));
    }

    /** Re-enforces the inventory of the player if the change went through and the player is online. */
    private ChangeResult applied(UUID playerId, ChangeResult result) {
        if (result != ChangeResult.SUCCESS) {
            return result;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            inventories.enforce(player);
        }
        return result;
    }
}
