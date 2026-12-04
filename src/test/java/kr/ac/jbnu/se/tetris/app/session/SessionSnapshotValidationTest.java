package kr.ac.jbnu.se.tetris.app.session;

import java.util.LinkedHashMap;
import java.util.Map;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.network.RoomState;
import kr.ac.jbnu.se.tetris.support.SampleSnapshots;

/** Locks the accepted and rejected snapshot shapes before validation is reorganized. */
public final class SessionSnapshotValidationTest {
    private static final SessionCapabilities CAPABILITIES =
            new SessionCapabilities(true, true, true, true);

    public static void main(String[] args) {
        BattleState running = SampleSnapshots.running("self", "other");
        RoomState room = room("self");

        SessionSnapshot active = snapshot("session", SessionMode.ONLINE_PVP,
                SessionPhase.RUNNING, "self", "match", running, room);
        check(active.getBattleState() != running && active.getRoomState() == room,
                "Active battle is copied and approved room remains attached");
        check(snapshot("session", SessionMode.STORY_PVE, SessionPhase.WAITING,
                null, null, null, null).getBattleState() == null,
                "Waiting session without battle is accepted");
        check(snapshot("session", SessionMode.STORY_PVE, SessionPhase.CLOSED,
                null, null, null, null).getPhase() == SessionPhase.CLOSED,
                "Closed session without battle is accepted");

        reject("Invalid session snapshot", () -> snapshot(" ", SessionMode.ONLINE_PVP,
                SessionPhase.RUNNING, "self", "match", running, room));
        reject("Invalid session snapshot", () -> snapshot("session", null,
                SessionPhase.RUNNING, "self", "match", running, room));
        reject("Invalid session snapshot", () -> snapshot("session", SessionMode.ONLINE_PVP,
                null, "self", "match", running, room));
        reject("Invalid session snapshot", () -> snapshot("session", SessionMode.ONLINE_PVP,
                SessionPhase.RUNNING, "self", " ", running, room));
        reject("Invalid session snapshot", () -> snapshot("session", SessionMode.STORY_PVE,
                SessionPhase.RUNNING, "self", "match", running, room));
        reject("Invalid session snapshot", () -> snapshot("session", SessionMode.ONLINE_PVP,
                SessionPhase.RUNNING, "other", "match", running, room));
        reject("Active session needs a local battle participant", () -> snapshot("session",
                SessionMode.ONLINE_PVP, SessionPhase.RUNNING, "self", "match", null, room));
        reject("Active session needs a local battle participant", () -> snapshot("session",
                SessionMode.STORY_PVE, SessionPhase.RUNNING, "missing", "match", running, null));
        reject("Session phase and battle status disagree", () -> snapshot("session",
                SessionMode.STORY_PVE, SessionPhase.PAUSED, "self", "match", running, null));
        reject("Inactive session cannot carry a battle state", () -> snapshot("session",
                SessionMode.STORY_PVE, SessionPhase.FAILED, "self", "match", running, null));
    }

    private static SessionSnapshot snapshot(String id, SessionMode mode, SessionPhase phase,
            String localId, String matchId, BattleState battle, RoomState room) {
        return new SessionSnapshot(id, mode, phase, localId, matchId, battle, CAPABILITIES, room);
    }

    private static RoomState room(String localId) {
        Map<String, Boolean> ready = new LinkedHashMap<String, Boolean>();
        ready.put(localId, Boolean.TRUE);
        ready.put("other", Boolean.FALSE);
        return new RoomState("room", 1L, RoomState.Phase.IN_MATCH, localId, ready);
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
