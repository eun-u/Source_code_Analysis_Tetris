package kr.ac.jbnu.se.tetris.ui.seongeun;

import java.awt.Rectangle;
import java.lang.reflect.Field;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import kr.ac.jbnu.se.tetris.ui.seongeun.panels.BattlePanel;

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
            } finally {
                panel.removeAll();
            }
        });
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
