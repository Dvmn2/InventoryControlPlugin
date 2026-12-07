package net.dvmn2.inventorycontrolplugin.api;

import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/**
 * Fired on the main thread before the restrictions of a player change, whatever the source: an administrator
 * command, the overview window or the {@link InventoryControlApi}. Cancelling it leaves the restrictions as they are.
 * <p>
 * The event is not fired when the change would not alter anything. The player may be offline.
 */
public final class PlayerLimitsChangeEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerId;
    private final SlotRestrictions oldRestrictions;
    private final SlotRestrictions newRestrictions;
    private final Cause cause;

    private boolean cancelled;

    public PlayerLimitsChangeEvent(UUID playerId, SlotRestrictions oldRestrictions,
                                   SlotRestrictions newRestrictions, Cause cause) {
        this.playerId = playerId;
        this.oldRestrictions = oldRestrictions;
        this.newRestrictions = newRestrictions;
        this.cause = cause;
    }

    /** Returns the UUID of the player whose restrictions change. */
    public UUID getPlayerId() {
        return playerId;
    }

    /** Returns the restrictions before the change. */
    public SlotRestrictions getOldRestrictions() {
        return oldRestrictions;
    }

    /** Returns the restrictions after the change. */
    public SlotRestrictions getNewRestrictions() {
        return newRestrictions;
    }

    /** Returns what initiated the change. */
    public Cause getCause() {
        return cause;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** What initiated a change of restrictions. */
    public enum Cause {

        /** An administrator command. */
        COMMAND,

        /** A click in the overview window. */
        GUI,

        /** A call of the {@link InventoryControlApi}. */
        API
    }
}
