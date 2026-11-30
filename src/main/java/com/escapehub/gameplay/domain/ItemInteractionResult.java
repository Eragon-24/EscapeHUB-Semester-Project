package com.escapehub.gameplay.domain;

/**
 * Result of attempting to use an inventory item on an interaction point (US-029).
 *
 * @param interactionId target interaction identifier
 * @param accepted      true if the item was valid, available, and applied to the game state
 * @param status        machine-readable outcome code
 * @param message       user-facing feedback message
 */
public record ItemInteractionResult(
        String interactionId,
        boolean accepted,
        String status,
        String message) {

    /**
     * Creates a successful result when the item was validly used.
     *
     * @param interactionId interaction identifier
     * @param message       feedback message
     * @return accepted result
     */
    public static ItemInteractionResult accepted(
            final String interactionId, final String message) {
        return new ItemInteractionResult(interactionId, true, "ACCEPTED", message);
    }

    /**
     * Creates an idempotent result when the interaction has already been completed.
     *
     * @param interactionId interaction identifier
     * @return already-completed result
     */
    public static ItemInteractionResult alreadyCompleted(final String interactionId) {
        return new ItemInteractionResult(
                interactionId,
                false,
                "ALREADY_COMPLETED",
                "Η αλληλεπίδραση έχει ήδη ολοκληρωθεί.");
    }

    /**
     * Creates a rejected result when the item is not in the current session's inventory.
     *
     * @param interactionId interaction identifier
     * @param item          attempted item
     * @return rejected missing-item result
     */
    public static ItemInteractionResult missingItem(
            final String interactionId, final ItemType item) {
        return new ItemInteractionResult(
                interactionId,
                false,
                "ITEM_NOT_IN_INVENTORY",
                "Το αντικείμενο " + item.name() + " δεν υπάρχει στο inventory της αποστολής.");
    }

    /**
     * Creates a rejected result when the item does not fit the target interaction.
     *
     * @param interactionId interaction identifier
     * @param item          attempted item
     * @return rejected incompatible-item result
     */
    public static ItemInteractionResult incompatibleItem(
            final String interactionId, final ItemType item) {
        return new ItemInteractionResult(
                interactionId,
                false,
                "INCOMPATIBLE_ITEM",
                "Το αντικείμενο " + item.name() + " δεν είναι κατάλληλο για αυτή την αλληλεπίδραση.");
    }
}