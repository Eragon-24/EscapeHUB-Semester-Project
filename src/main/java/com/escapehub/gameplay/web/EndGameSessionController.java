package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.EndGameSessionService;
import com.escapehub.gameplay.application.GameSessionNotFoundException;
import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Handles ending an active game session from the UI.
 */
@Controller
public class EndGameSessionController {

    private final EndGameSessionService endGameSessionService;

    /**
     * Creates the controller for terminating active sessions.
     *
     * @param endGameSessionService service responsible for deactivating sessions
     */
    public EndGameSessionController(final EndGameSessionService endGameSessionService) {
        this.endGameSessionService = endGameSessionService;
    }

    /**
     * Terminates an active session and redirects back to the multiplayer room view.
     *
     * @param joinCode           session join code
     * @param principal          authenticated user
     * @param redirectAttributes flash attributes for confirmation or error feedback
     * @return redirect target
     */
    @PostMapping("/game-sessions/{joinCode}/end")
    public String endGameSession(
            @PathVariable("joinCode") final String joinCode,
            final Principal principal,
            final RedirectAttributes redirectAttributes) {
        if (!isAuthenticated(principal)) {
            return "redirect:/login";
        }

        try {
            endGameSessionService.endSession(joinCode, principal.getName());
            redirectAttributes.addFlashAttribute(
                    "endSessionMessage",
                    "Η συνεδρία τερματίστηκε επιτυχώς."
            );
            redirectAttributes.addFlashAttribute("sessionLeft", true);
        } catch (final IllegalArgumentException | IllegalStateException | SecurityException
                       | GameSessionNotFoundException exception) {
            redirectAttributes.addFlashAttribute("endSessionErrorMessage", exception.getMessage());
        }
        return "redirect:/multiplayer-room";
    }

    private boolean isAuthenticated(final Principal principal) {
        return principal != null && !"anonymousUser".equals(principal.getName());
    }
}