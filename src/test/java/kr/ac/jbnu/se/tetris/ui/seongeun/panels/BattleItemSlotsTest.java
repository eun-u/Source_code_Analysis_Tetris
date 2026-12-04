package kr.ac.jbnu.se.tetris.ui.seongeun.panels;

import java.util.Arrays;
import java.util.List;
import javax.swing.SwingUtilities;
import kr.ac.jbnu.se.tetris.battle.BattleManager;
import kr.ac.jbnu.se.tetris.battle.BattleSnapshots;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.battle.ParticipantSpec;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;

/** Both layouts must obey the same item ordering, automatic-use and paused-battle rules. */
public final class BattleItemSlotsTest {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(BattleItemSlotsTest::verifyInteraction);
        System.out.println("BattleItemSlotsTest: PASS");
    }

    private static void verifyInteraction() {
        int[] feedback = {0};
        int[] selected = {-1};
        BattleItemSlots slots = new BattleItemSlots(text -> feedback[0]++);
        slots.setAction(index -> selected[0] = index);
        BattleManager manager = BattleManager.pve(Arrays.asList(
                new ParticipantSpec("local", "Player", 100),
                new ParticipantSpec("enemy", "Enemy", 100)), 17L, 450, 3500, 0);
        manager.start();
        BattleState running = manager.getState();
        ParticipantState local = withItems(running.getParticipant("local"),
                Arrays.asList("shield", "heal", "heal"), Arrays.asList(2, 2, 1));
        slots.update(running, local);
        slots.story(0).doClick(0);
        check(feedback[0] == 1 && selected[0] == -1, "automatic item explains without submitting");
        slots.normal(1).doClick(0);
        check(selected[0] == 1, "manual item submits its displayed slot");
        check(!slots.normal(2).isEnabled() && !slots.story(2).isEnabled(), "later duplicate disabled");
        check(!slots.story(3).isEnabled() && slots.normal(3).getText().contains("잠김"), "capacity locked");
        check(Integer.valueOf(2).equals(slots.story(1).getClientProperty("hudCharges")), "charge count preserved");
        check(slots.normal(1).getToolTipText().equals(slots.story(1).getToolTipText()), "paired descriptions agree");

        BattleState paused = BattleSnapshots.battle(BattleState.Status.PAUSED, running.getVersion(),
                running.getParticipants(), null, null, running.getElapsedMillis());
        slots.update(paused, local);
        for (int i = 0; i < slots.size(); i++)
            check(!slots.normal(i).isEnabled() && !slots.story(i).isEnabled(), "paused slot " + i);

        slots.update(running, withItems(local, Arrays.asList("heal"), Arrays.asList(1)));
        slots.story(0).doClick(0);
        check(selected[0] == 0 && feedback[0] == 1, "compaction clears the previous automatic flag");
        check(slots.story(1).getIcon() == null && !slots.story(1).isEnabled(), "removed item is cleared");
    }

    private static ParticipantState withItems(ParticipantState source, List<String> items, List<Integer> charges) {
        return BattleSnapshots.participant(source.getId(), source.getName(), source.getHp(), source.getMaxHp(),
                source.getGameState(), false, source.getCharacterId(), 3, items, charges,
                0, 0, 0, 0, 0, 500, 0, 0);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
