package com.escapehub.gameplay.application;

/**
 * US-038: thrown when something tries to change the gameplay state of a mission that is already completed.
 *
 * <p>It is an {@link IllegalStateException}, so the web layer answers it with 409 like every other state conflict.
 * Reading the state stays possible; only changes are refused.</p>
 */
public class MissionCompletedException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception with the standard message.
     */
    public MissionCompletedException() {
        super("Η αποστολή έχει ήδη ολοκληρωθεί και δεν επιτρέπονται άλλες αλλαγές.");
    }
}
