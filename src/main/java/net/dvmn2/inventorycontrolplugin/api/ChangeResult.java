package net.dvmn2.inventorycontrolplugin.api;

/**
 * Outcome of an operation that changes the restrictions of a player.
 */
public enum ChangeResult {

    /** The restrictions were changed, or were already in the requested state. */
    SUCCESS,

    /** A {@link PlayerLimitsChangeEvent} listener cancelled the change; nothing was modified. */
    CANCELLED
}
