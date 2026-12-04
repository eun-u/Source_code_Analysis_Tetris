package kr.ac.jbnu.se.tetris.ui;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import kr.ac.jbnu.se.tetris.story.MonsterSpec;
import kr.ac.jbnu.se.tetris.story.Stage;
import kr.ac.jbnu.se.tetris.story.StageCatalog;
import kr.ac.jbnu.se.tetris.story.StoryProgressService;
import kr.ac.jbnu.se.tetris.ui.seongeun.model.PlayerData;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.ScenePanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.RoomListPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.StoryStageSelectPanel;
import kr.ac.jbnu.se.tetris.ui.seongeun.panels.WaitingRoomPanel;

/** 현재 스토리·온라인 화면의 잠금과 서버 상태 표시 계약. */
public final class SeongeunUiIntegrationTest {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            storyRespectsProgress();
            onlineControlsFollowConfirmedState();
        });
        sceneContinuesRepaintingForTimedChildEffects();
        System.out.println("PASS SeongeunUiIntegrationTest");
    }

    private static void sceneContinuesRepaintingForTimedChildEffects() throws Exception {
        FrameProbe[] holder = new FrameProbe[1];
        SwingUtilities.invokeAndWait(() -> {
            FrameProbe panel = new FrameProbe();
            panel.visibleForTest = true;
            holder[0] = panel;
            HierarchyEvent shown = new HierarchyEvent(panel, HierarchyEvent.HIERARCHY_CHANGED,
                    panel, panel, HierarchyEvent.SHOWING_CHANGED);
            for (HierarchyListener listener : panel.getHierarchyListeners()) {
                listener.hierarchyChanged(shown);
            }
            check(sceneTimer(panel).isRunning(), "visible scene starts its animation repaint timer");
        });
        boolean continuedAfterCounter = holder[0].frames.await(3, TimeUnit.SECONDS);
        SwingUtilities.invokeAndWait(() -> {
            FrameProbe panel = holder[0];
            panel.visibleForTest = false;
            HierarchyEvent hidden = new HierarchyEvent(panel, HierarchyEvent.HIERARCHY_CHANGED,
                    panel, panel, HierarchyEvent.SHOWING_CHANGED);
            for (HierarchyListener listener : panel.getHierarchyListeners()) {
                listener.hierarchyChanged(hidden);
            }
            check(!sceneTimer(panel).isRunning(), "hidden scene stops its animation repaint timer");
            panel.removeNotify();
            check(!sceneTimer(panel).isRunning(), "removed scene leaves no repaint timer running");
        });
        check(continuedAfterCounter,
                "visible scenes keep repainting beyond the result counter's 800ms duration");
    }

    private static Timer sceneTimer(ScenePanel panel) {
        try {
            Field field = ScenePanel.class.getDeclaredField("timer");
            field.setAccessible(true);
            return (Timer) field.get(panel);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Scene animation timer is unavailable", error);
        }
    }

    private static final class FrameProbe extends ScenePanel {
        private final CountDownLatch frames = new CountDownLatch(2);
        private final long afterCounter = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(900);
        private boolean visibleForTest;

        @Override public boolean isShowing() { return visibleForTest; }

        @Override public void repaint() {
            if (frames != null && System.nanoTime() >= afterCounter) frames.countDown();
        }
    }

    private static void storyRespectsProgress() {
        StageCatalog catalog = StageCatalog.loadDefault();
        StoryStageSelectPanel story = new StoryStageSelectPanel();
        List<String> started = new ArrayList<String>();
        String first = catalog.getStages().get(0).getEncounters().get(0).getId();
        story.setStageAction(first, event -> started.add(event.getActionCommand()));
        StoryProgressService progress = new StoryProgressService(catalog);
        story.updateProgress(progress.getCampaignProgress(), catalog);
        JButton start = buttonNamed(story, "storyStart");
        check(start.isEnabled(), "first encounter is available");
        check("NEXT".equals(storyBadge(story)), "first encounter is marked as next");
        start.doClick();
        check(started.size() == 1 && first.equals(started.get(0)),
                "start sends the selected stable encounter ID");

        progress.restoreCompletedEncounterIds(Collections.singleton(first));
        story.updateProgress(progress.getCampaignProgress(), catalog);
        check("NEXT".equals(storyBadge(story)), "next unlocked encounter is marked as next");
        selectStage(story, 0);
        check("CLEAR".equals(storyBadge(story)), "completed encounter remains selectable and marked clear");
        selectStage(story, 2);
        check("잠김".equals(storyBadge(story)) && !start.isEnabled(),
                "later encounter remains locked after only the first win");

        Set<String> completed = new LinkedHashSet<String>();
        for (Stage stage : catalog.getStages())
            for (MonsterSpec encounter : stage.getEncounters()) completed.add(encounter.getId());
        progress.restoreCompletedEncounterIds(completed);
        story.updateProgress(progress.getCampaignProgress(), catalog);
        check("CLEAR".equals(storyBadge(story)) && start.isEnabled(),
                "last encounter stays clear and replayable after campaign completion");
    }

    private static String storyBadge(StoryStageSelectPanel story) {
        try {
            Field field = StoryStageSelectPanel.class.getDeclaredField("detailState");
            field.setAccessible(true);
            return ((JLabel) field.get(story)).getText();
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Story state badge is unavailable", error);
        }
    }

    private static void selectStage(StoryStageSelectPanel story, int index) {
        try {
            Method select = StoryStageSelectPanel.class.getDeclaredMethod("select", int.class);
            select.setAccessible(true);
            select.invoke(story, index);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Story stage selection is unavailable", error);
        }
    }

    private static void onlineControlsFollowConfirmedState() {
        RoomListPanel rooms = new RoomListPanel();
        rooms.setConnected(false);
        JButton create = buttonText(rooms, "방 만들기");
        check(create != null && !create.isEnabled(),
                "room creation is disabled before connection");
        rooms.setConnectionFailed("연결 실패");
        check(buttonText(rooms, "다시 연결") != null && buttonText(rooms, "다시 연결").isVisible(),
                "failed connection offers retry");
        rooms.setConnected(true);
        check(create.isEnabled(),
                "confirmed connection enables room creation");

        WaitingRoomPanel waiting = new WaitingRoomPanel();
        List<String> actions = new ArrayList<String>();
        waiting.setReadyAction(event -> actions.add("ready"));
        waiting.setRoomId("123456");
        waiting.setPlayers(new PlayerData("나", 1, "student", false),
                new PlayerData("상대", 1, "student", true));
        JButton ready = buttonNamed(waiting, "waitingReady");
        check("준비 완료".equals(ready.getText()), "unready player sees ready action");
        ready.doClick();
        check(actions.size() == 1, "ready click sends one intent");
        waiting.setPlayers(new PlayerData("나", 1, "student", true),
                new PlayerData("상대", 1, "student", true));
        check("준비 취소".equals(ready.getText()), "confirmed ready state changes action");
    }

    private static JButton buttonNamed(Container root, String name) {
        for (Component child : root.getComponents()) {
            if (child instanceof JButton && name.equals(child.getName())) return (JButton) child;
            if (child instanceof Container) {
                JButton nested = buttonNamed((Container) child, name);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private static JButton buttonText(Container root, String text) {
        for (Component child : root.getComponents()) {
            if (child instanceof JButton && text.equals(((JButton) child).getText())) return (JButton) child;
            if (child instanceof Container) {
                JButton nested = buttonText((Container) child, text);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
