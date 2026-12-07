package net.dvmn2.inventorycontrolplugin.api;

import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

/**
 * Equipment parts whose availability can be controlled. Slots use the
 * {@link org.bukkit.inventory.PlayerInventory} numbering.
 */
public enum EquipmentPart {
    HELMET("helmet", 39),
    CHESTPLATE("chestplate", 38),
    LEGGINGS("leggings", 37),
    BOOTS("boots", 36),
    OFFHAND("offhand", 40);

    private final String id;
    private final int slot;

    EquipmentPart(String id, int slot) {
        this.id = id;
        this.slot = slot;
    }

    /** Returns the lowercase name used in commands. */
    public String getId() {
        return id;
    }

    /** Returns the {@link org.bukkit.inventory.PlayerInventory} slot of the part, 36..40. */
    public int getSlot() {
        return slot;
    }

    /**
     * Returns the part an item with the given equipment slot is worn in.
     *
     * @param slot equipment slot of an item
     * @return the part, or {@code null} if items of that slot are not worn in a controlled part
     */
    public static @Nullable EquipmentPart fromEquipmentSlot(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> HELMET;
            case CHEST -> CHESTPLATE;
            case LEGS -> LEGGINGS;
            case FEET -> BOOTS;
            default -> null;
        };
    }
}
