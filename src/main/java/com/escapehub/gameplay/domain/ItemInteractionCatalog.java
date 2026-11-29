package com.escapehub.gameplay.domain;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Authoritative catalog mapping interaction points to the items they accept and consume (US-029).
 */
public final class ItemInteractionCatalog {

    private static final Map<String, ItemInteractionRule> RULES = buildRules();

    private ItemInteractionCatalog() {
    }

    private static Map<String, ItemInteractionRule> buildRules() {
        final Map<String, ItemInteractionRule> rules = new LinkedHashMap<>();
        register(rules, new ItemInteractionRule(
                "storage-cabinet",
                "Κλειδωμένο ντουλάπι αποθήκης στο εργαστήριο",
                ItemType.STORAGE_KEY,
                "storage-lock",
                false));
        register(rules, new ItemInteractionRule(
                "office-safe",
                "Κλειδωμένο συρτάρι γραφείου ασφαλείας",
                ItemType.OFFICE_KEY,
                "office-terminal",
                false));
        register(rules, new ItemInteractionRule(
                "lab-exit-door",
                "Κεντρική θύρα εξόδου του εργαστηρίου",
                ItemType.LAB_KEY,
                null,
                true));
        return Collections.unmodifiableMap(rules);
    }

    private static void register(
            final Map<String, ItemInteractionRule> rules, final ItemInteractionRule rule) {
        rules.put(rule.interactionId().toLowerCase(Locale.ROOT), rule);
    }

    /**
     * Finds an interaction rule by its identifier (case-insensitive).
     *
     * @param interactionId interaction identifier
     * @return matching rule if configured
     */
    public static Optional<ItemInteractionRule> findById(final String interactionId) {
        if (interactionId == null || interactionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(RULES.get(interactionId.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Returns all configured item interaction rules.
     *
     * @return collection of all interaction rules
     */
    public static Collection<ItemInteractionRule> findAll() {
        return RULES.values();
    }
}