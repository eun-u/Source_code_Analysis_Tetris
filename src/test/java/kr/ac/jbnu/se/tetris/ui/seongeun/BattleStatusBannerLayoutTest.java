package kr.ac.jbnu.se.tetris.ui.seongeun;

import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import kr.ac.jbnu.se.tetris.ui.seongeun.panels.BattlePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelMeter;
import kr.ac.jbnu.se.tetris.battle.BattleSnapshots;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;
import kr.ac.jbnu.se.tetris.support.SampleSnapshots;

/** Ensures story notifications remain readable above the FEVER footer. */
public final class BattleStatusBannerLayoutTest {
    private BattleStatusBannerLayoutTest() { }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            BattlePanel panel = new BattlePanel();
            try {
                panel.setFeedback("공격 차단 · 보호막 발동");
                checkStory(panel, 1764, 1370);
                checkStory(panel, 1160, 780);
                checkStory(panel, 820, 650);

                panel.setMode(true);
                panel.setSize(1160, 780);
                panel.doLayout();
                JLabel status = field(panel, "status", JLabel.class);
                require(status.getY() >= 0 && status.getY() + status.getHeight() <= panel.getHeight(),
                        "Online notification must remain inside the viewport");
                checkFeverTransitions(panel);
            } finally {
                panel.removeAll();
            }
        });
    }

    private static void checkFeverTransitions(BattlePanel panel) {
        BattleState initial = SampleSnapshots.running("local", "opponent");
        ParticipantState local = initial.getParticipant("local");
        Map<String, ParticipantState> participants = new LinkedHashMap<>(initial.getParticipants());
        for (boolean online : new boolean[] { false, true }) {
            panel.setMode(online);
            int[] feverValues = { 0, 37, 100, 22 };
            long[] remaining = { 0, 0, 1500, 0 };
            for (int i = 0; i < feverValues.length; i++) {
                participants.put("local", BattleSnapshots.participant(local.getId(), local.getName(),
                        local.getHp(), local.getMaxHp(), local.getGameState(), false, local.getCharacterId(),
                        local.getItemSlots(), local.getItems(), local.getItemCharges(), feverValues[i], remaining[i],
                        local.getTimeWarpRemainingMillis(), local.getPendingGarbageLines(),
                        local.getGarbageWaitRemainingMillis(), local.getGravityMillis(), local.getMaxCombo(),
                        local.getTotalDamage()));
                panel.setState(BattleSnapshots.battle(BattleState.Status.RUNNING, i, participants, null, null), "local");
                int shown = remaining[i] > 0 ? 100 : feverValues[i];
                require(field(panel, "feverBar", PixelMeter.class).getValue() == shown, "Legacy FEVER value changed");
                require(field(panel, "pveFeverBar", PixelMeter.class).getValue() == shown, "Illustrated FEVER value changed");
                require(field(panel, "pveFeverPercent", JLabel.class).getText().equals(shown + "%"), "FEVER percentage changed");
                String expected = remaining[i] > 0 ? String.format("FEVER %.1fs", remaining[i] / 1000.0) : "FEVER " + shown + "%";
                require(field(panel, "gauge", JLabel.class).getText().equals(expected), "FEVER label changed");
                panel.resetFeedback();
                panel.setState(BattleSnapshots.battle(BattleState.Status.RUNNING, i, participants, null, null), "local");
                require(field(panel, "status", JLabel.class).getText().isEmpty(), "Running banner should be empty in both modes");
                panel.setState(BattleSnapshots.battle(BattleState.Status.PAUSED, i, participants, null, null), "local");
                require(field(panel, "status", JLabel.class).getText().equals("일시정지 · P 키로 계속"), "Paused banner changed");
            }
        }
    }

    private static void checkStory(BattlePanel panel, int width, int height) {
        panel.setSize(width, height);
        panel.doLayout();
        JLabel status = field(panel, "status", JLabel.class);
        JPanel footer = field(panel, "pveFooter", JPanel.class);
        JPanel fever = field(panel, "pveFeverPanel", JPanel.class);
        Rectangle notification = status.getBounds();
        Rectangle feverOnPanel = SwingUtilities.convertRectangle(fever.getParent(), fever.getBounds(), panel);

        require(status.isVisible(), "Story notification must be visible");
        require(notification.y >= 0 && notification.y + notification.height <= footer.getY() - 5,
                "Story notification is hidden behind the FEVER footer");
        require(!notification.intersects(feverOnPanel), "Story notification overlaps FEVER");
        require(notification.x + notification.width <= panel.getPlayerBoard().getX() - 8,
                "Story notification covers the playable board");
        require(panel.getComponentZOrder(status) < panel.getComponentZOrder(footer),
                "Story notification must be painted in front of the HUD");
    }

    private static <T> T field(BattlePanel panel, String name, Class<T> type) {
        try {
            Field field = BattlePanel.class.getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(panel));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Missing battle HUD field: " + name, exception);
        }
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
