package kr.ac.jbnu.se.tetris.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 전투 관리자 명령 한 건의 원자적 결과와 확정 스냅샷 */
public final class BattleResult {
    private final boolean accepted;
    private final String reason;
    private final BattleState state;
    private final List<BattleEvent> events;

    BattleResult(boolean accepted, String reason, BattleState state, List<BattleEvent> events) {
        this.accepted = accepted;
        this.reason = reason;
        this.state = state;
        this.events = Collections.unmodifiableList(new ArrayList<BattleEvent>(events));
    }

    /**
     * 연속으로 처리한 여러 명령의 결과를 하나로 합친다.
     * 이벤트는 처리 순서대로 모두 보존하고, 수락 여부·사유·상태는 마지막 명령의 값을 따른다.
     */
    public static BattleResult combine(List<BattleResult> steps) {
        if (steps == null || steps.isEmpty()) throw new IllegalArgumentException("At least one result is required");
        List<BattleEvent> merged = new ArrayList<BattleEvent>();
        for (BattleResult step : steps) merged.addAll(step.events);
        BattleResult last = steps.get(steps.size() - 1);
        return new BattleResult(last.accepted, last.reason, last.state, merged);
    }

    public boolean isAccepted() { return accepted; }
    public String getReason() { return reason; }
    public BattleState getState() { return state; }
    public List<BattleEvent> getEvents() { return events; }
}
