package kr.ac.jbnu.se.tetris.ui.seongeun;

import java.awt.Component;
import java.awt.Rectangle;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelArena;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.OnlineBattleGuideBar;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.BattlePanel;

/** Online reference layout: independent character lanes, readable boards and live HUD. */
public final class OnlineBattleReferenceLayoutTest {
    private OnlineBattleReferenceLayoutTest() { }

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            BattlePanel panel = new BattlePanel();
            try {
                panel.setMode(true);
                verify(panel, 1764, 1370);
                verify(panel, 1450, 1068);
                verify(panel, 1160, 780);
                verify(panel, 820, 650);
                panel.setMode(false);
                panel.setSize(1160, 780);
                panel.doLayout();
                check(!field(panel, "onlineGuideBar", OnlineBattleGuideBar.class).isVisible(),
                        "Online control guide leaked into story mode");
            } catch (Exception exception) {
                throw new AssertionError("PvP reference layout regression", exception);
            } finally {
                panel.removeAll();
            }
        });
    }

    private static void verify(BattlePanel panel, int width, int height) throws Exception {
        panel.setSize(width, height);
        panel.doLayout();
        Rectangle local = inPanel(panel.getPlayerBoard(), panel);
        Rectangle rival = inPanel(panel.getEnemyBoard(), panel);
        Rectangle hold = field(panel, "pveHoldPanel", JPanel.class).getBounds();
        Rectangle next = field(panel, "pveNextPanel", JPanel.class).getBounds();
        Rectangle footer = field(panel, "pveFooter", JPanel.class).getBounds();
        OnlineBattleGuideBar guide = field(panel, "onlineGuideBar", OnlineBattleGuideBar.class);
        check(local.width > rival.width && local.height > rival.height,
                "Own board must be larger than the rival board");
        check(hold.x < local.x && local.x + local.width < next.x
                        && next.x + next.width < rival.x,
                "HOLD, own board, NEXT and rival board must be ordered with clear gaps");
        check(local.y > 0 && rival.y > 0 && local.y + local.height < footer.y
                        && rival.y + rival.height < footer.y,
                "Boards overlap bottom FEVER/items");
        check(footer.y + footer.height <= guide.getY() && guide.getY() + guide.getHeight() <= height,
                "The footer overlaps the shortcut and statistics guide");
        check(guide.isVisible() && field(panel, "pveFeverPanel", JPanel.class).isVisible(),
                "Online FEVER and guide must both be visible");
        check(rival.x + rival.width < width, "Rival board is clipped");

        PixelArena arena = field(panel, "arena", PixelArena.class);
        int laneStart = field(arena, "storyRightLaneStart", Integer.class);
        Class<?> stageClass = Class.forName("kr.ac.jbnu.se.tetris.ui.seongeun.components.ArenaStage");
        Constructor<?> constructor = stageClass.getDeclaredConstructor(
                int.class, int.class, boolean.class, boolean.class, int.class, boolean.class);
        constructor.setAccessible(true);
        Object stage = constructor.newInstance(arena.getWidth(), arena.getHeight(), true, true,
                laneStart, field(arena, "PLAYER_IDLE", Object.class) != null);
        int x = field(stage, "monsterX", Integer.class);
        int size = field(stage, "monsterSize", Integer.class);
        check(x - size / 2 > laneStart && x + size / 2 < arena.getWidth(),
                "Online rival avatar is hidden by the board or clipped by the window");
    }

    private static Rectangle inPanel(Component component, BattlePanel panel) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), panel);
    }

    private static <T> T field(Object owner, String name, Class<T> type) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return type.cast(field.get(owner));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Missing layout field: " + name, exception);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
