package kr.ac.jbnu.se.tetris.battle;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import kr.ac.jbnu.se.tetris.core.GameState;
import kr.ac.jbnu.se.tetris.support.SampleSnapshots;

/** Locks participant snapshot validation and its public rejection contract. */
public final class BattleSnapshotValidationTest {
    public static void main(String[] args) {
        GameState state = SampleSnapshots.running("self", "other").getParticipant("self").getGameState();
        ParticipantState valid = participant("self", 100, 100, state,
                Arrays.asList("heal"), Arrays.asList(1), 0);
        check(valid.getItems().equals(Arrays.asList("heal"))
                && valid.getItemCharges().equals(Arrays.asList(1)), "Valid item snapshot retained");

        reject("Invalid participant snapshot", () -> participant(" ", 100, 100, state,
                Collections.<String>emptyList(), Collections.<Integer>emptyList(), 0));
        reject("Invalid participant snapshot", () -> participant("self", 101, 100, state,
                Collections.<String>emptyList(), Collections.<Integer>emptyList(), 0));
        reject("Invalid participant snapshot", () -> participant("other", 100, 100, state,
                Collections.<String>emptyList(), Collections.<Integer>emptyList(), 0));
        reject("Invalid participant snapshot", () -> participant("self", 100, 100, state,
                null, Collections.<Integer>emptyList(), 0));
        reject("Invalid participant snapshot", () -> participant("self", 100, 100, state,
                Arrays.asList("heal"), Collections.<Integer>emptyList(), 0));
        reject("Invalid participant snapshot", () -> participant("self", 100, 100, state,
                Collections.<String>emptyList(), Collections.<Integer>emptyList(), 101));
        reject("Invalid item snapshot", () -> participant("self", 100, 100, state,
                Arrays.asList(" "), Arrays.asList(1), 0));
        reject("Invalid item charges", () -> participant("self", 100, 100, state,
                Arrays.asList("heal"), Arrays.asList(0), 0));

        BattleState running = SampleSnapshots.running("self", "other");
        check(BattleSnapshots.battle(BattleState.Status.RUNNING, 1,
                running.getParticipants(), null, null).getStatus() == BattleState.Status.RUNNING,
                "Valid unfinished battle retained");
        reject("Unfinished battle cannot have a result", () -> BattleSnapshots.battle(
                BattleState.Status.RUNNING, 1, running.getParticipants(), "self", null));
        reject("Finished battle needs a reason", () -> BattleSnapshots.battle(
                BattleState.Status.FINISHED, 1, running.getParticipants(), null, null));
        reject("Invalid winner", () -> BattleSnapshots.battle(
                BattleState.Status.FINISHED, 1, running.getParticipants(), "missing", "done"));
    }

    private static ParticipantState participant(String id, int hp, int maxHp, GameState state,
            List<String> items, List<Integer> charges, int fever) {
        return BattleSnapshots.participant(id, "Player", hp, maxHp, state, false, "student", 3,
                items, charges, fever, 0, 0, 0, 0, 500, 0, 0);
    }

    private static void reject(String message, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            check(message.equals(expected.getMessage()), "Rejection reason: " + expected.getMessage());
            return;
        }
        throw new AssertionError("Expected rejection: " + message);
    }

    private static void check(boolean value, String reason) {
        if (!value) throw new AssertionError(reason);
    }
}
