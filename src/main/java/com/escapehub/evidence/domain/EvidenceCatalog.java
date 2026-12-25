package com.escapehub.evidence.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * US-020: Registry of eligible clues that can be discovered and added to a session's
 * shared evidence journal.
 */
public final class EvidenceCatalog {

    /**
     * Metadata template for an eligible discoverable clue.
     *
     * @param evidenceId unique clue identifier
     * @param defaultTitle default display title
     * @param defaultDescription default clue description
     * @param defaultSource in-room object or location where the clue is found
     */
    public record ClueDefinition(
            String evidenceId,
            String defaultTitle,
            String defaultDescription,
            String defaultSource) {
    }

    private static final Map<String, ClueDefinition> ELIGIBLE_CLUES = Map.of(
            "LAB_NOTEBOOK",
            new ClueDefinition(
                    "LAB_NOTEBOOK",
                    "Σημειωματάριο Εργαστηρίου",
                    "Χειρόγραφες σημειώσεις με τον κωδικό πρόσβασης του σεντουκιού.",
                    "Πάγκος Εργαστηρίου"
            ),
            "CHEMICAL_FORMULA",
            new ClueDefinition(
                    "CHEMICAL_FORMULA",
                    "Χημικός Τύπος",
                    "Αναλογία αντιδραστηρίων σημειωμένη στο περιθώριο του πίνακα.",
                    "Πίνακας Εργαστηρίου"
            ),
            "CHEST_INSCRIPTION",
            new ClueDefinition(
                    "CHEST_INSCRIPTION",
                    "Χάραγμα Σεντουκιού",
                    "Τρία σύμβολα χαραγμένα δίπλα στην κλειδαριά του σεντουκιού.",
                    "Σεντούκι"
            ),
            "EXIT_SCHEMATIC",
            new ClueDefinition(
                    "EXIT_SCHEMATIC",
                    "Σχεδιάγραμμα Εξόδου",
                    "Διάγραμμα που δείχνει τον μηχανισμό απασφάλισης της πόρτας.",
                    "Έξοδος"
            ),
            "ROOM2_ELEMENT_SEQUENCE_CLUE",
            new ClueDefinition(
                    "ROOM2_ELEMENT_SEQUENCE_CLUE",
                    "Λίστα Χημικών Στοιχείων (Δωμάτιο 2)",
                    "Σειρά στοιχείων για το Δωμάτιο 1 (element-sequence): Hydrogen -> Carbon -> "
                            + "Nitrogen -> Oxygen. Αναζητήστε τους ατομικούς αριθμούς τους στο Wikidata.",
                    "Δωμάτιο 2 - Ντουλάπι στοιχείων"
            ),
            "ROOM2_HISTORICAL_IMAGES_CLUE",
            new ClueDefinition(
                    "ROOM2_HISTORICAL_IMAGES_CLUE",
                    "Ιστορικές Εφευρέσεις (Δωμάτιο 2)",
                    "Τέσσερις συσκευές για το Δωμάτιο 1 (historical-images): Hans Lippershey telescope "
                            + "(1608), Newcomen atmospheric engine (1712), Babbage Difference Engine (1822), "
                            + "ENIAC (1946). Ταξινομήστε από την παλαιότερη στη νεότερη.",
                    "Δωμάτιο 2 - Γραφείο αρχείου"
            ),
            "ROOM2_SWITCH_SEQUENCE_CLUE",
            new ClueDefinition(
                    "ROOM2_SWITCH_SEQUENCE_CLUE",
                    "Σειρά Συμβόλων Διακοπτών (Δωμάτιο 2)",
                    "Σειρά συμβόλων για το Δωμάτιο 1 (switch-sequence): Sun -> Star -> Moon -> "
                            + "Lightning. Υπόμνημα: Sun=1, Moon=2, Star=3, Lightning=4.",
                    "Δωμάτιο 2 - Πίνακας συμβόλων"
            ),
            "ROOM2_CAESAR_SECRET_CLUE",
            new ClueDefinition(
                    "ROOM2_CAESAR_SECRET_CLUE",
                    "Κρυπτογραφημένη Σημείωση (Δωμάτιο 2)",
                    "Κρυπτοκείμενο για το Δωμάτιο 1 (caesar-secret): VHFUHW. "
                            + "Υπόδειξη: μετατόπιση Καίσαρα 3 γράμματα προς τα πίσω.",
                    "Δωμάτιο 2 - Πίνακας σημειώσεων"
            ),
            "ROOM2_ROOM3_ARCHIVE_LINK",
            new ClueDefinition(
                    "ROOM2_ROOM3_ARCHIVE_LINK",
                    "Δελτίο Μεταφοράς Αρχείου (Δωμάτιο 2 -> Δωμάτιο 3)",
                    "Τα κιβώτια δειγμάτων παραπέμπουν στα ράφια αρχείου της Αίθουσας Δεδομένων "
                            + "(Δωμάτιο 3): ελέγξτε τον κωδικό παρτίδας SPEC-204 στο archive-shelves.",
                    "Δωμάτιο 2 - Κιβώτια δειγμάτων"
            )
    );

    private EvidenceCatalog() {
    }

    /**
     * Looks up an eligible clue definition by its identifier.
     *
     * @param evidenceId candidate clue identifier
     * @return matching clue definition when eligible
     */
    public static Optional<ClueDefinition> findEligible(final String evidenceId) {
        if (evidenceId == null || evidenceId.isBlank()) {
            return Optional.empty();
        }
        final String normalized = evidenceId.trim().toUpperCase(Locale.ROOT);
        return Optional.ofNullable(ELIGIBLE_CLUES.get(normalized));
    }
}