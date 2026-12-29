package com.escapehub.gameplay.web;

import com.escapehub.gameplay.domain.Room;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Controller for displaying the initial demo room (US-001).
 */
@Controller
public class RoomController {

    /**
     * Displays the abandoned laboratory room with its initial selectable object.
     *
     * @param model the Spring MVC model
     * @return the room template name
     */
    @GetMapping("/room")
    public String showRoom(final Model model) {
        model.addAttribute("roomName", "Εγκαταλελειμμένο Εργαστήριο");
        model.addAttribute(
                "roomDescription",
                " βρίσκεσαι σε ένα σκοτεινό, σκονισμένο εργαστήριο ερευνών. "
                        + "Πάνω στον κεντρικό πάγκο διακρίνεται ένα αντικείμενο που "
                        + "φαίνεται να κρύβει την πρώτη σου ένδειξη."
        );
        model.addAttribute("objectId", "lab-notebook");
        model.addAttribute("objectName", "Παλιό Σημειωματάριο Ερευνών");
        model.addAttribute(
                "objectSummary",
                "Δερματόδετο σημειωματάριο με χειρόγραφες σημειώσεις."
        );
        model.addAttribute("objectClue", Room.NOTEBOOK_CLUE);
        return "room";
    }

    /** Displays the connected Room 2 interaction preview. */
    @GetMapping("/room2-preview.html")
    public String showRoom2Preview() {
        return "room2-preview";
    }

    @GetMapping("/final-room")
    public String showFinalRoom(final Model model) {
        model.addAttribute("roomName", "Τελικό Δωμάτιο");
        model.addAttribute(
                "roomDescription",
                "Ένας ευρύχωρος, τετράγωνος χώρος με έναν διάδρομο εισόδου στο κάτω μέρος."
        );
        return "final-room";
    }

    @GetMapping("/right-room")
    public String showRightRoom(final Model model) {
        model.addAttribute("roomName", "Δεξιός Θάλαμος");
        model.addAttribute(
                "roomDescription",
                "Ένας στενός, ορθογώνιος χώρος με διάδρομο στην κορυφή, συνδεδεμένο από αριστερά."
        );
        return "right-room";
    }

    @GetMapping("/left-room")
    public String showLeftRoom(final Model model) {
        model.addAttribute("roomName", "Αριστερός Θάλαμος");
        model.addAttribute(
                "roomDescription",
                "Ένας στενός, ορθογώνιος χώρος με διάδρομο χαμηλά, συνδεδεμένο από δεξιά."
        );
        return "left-room";
    }
}
