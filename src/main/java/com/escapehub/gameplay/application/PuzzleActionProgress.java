package com.escapehub.gameplay.application;

/** The authoritative result of attempting one action in a puzzle sequence. */
public record PuzzleActionProgress(
        int completedActions,
        int totalActions,
        boolean actionAccepted,
        boolean completed,
        boolean alreadySolved,
        boolean waitingForPlayers) {
}