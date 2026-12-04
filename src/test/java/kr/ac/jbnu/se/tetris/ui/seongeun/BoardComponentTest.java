package kr.ac.jbnu.se.tetris.ui.seongeun;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import kr.ac.jbnu.se.tetris.core.GameAction;
import kr.ac.jbnu.se.tetris.core.GameEngine;
import kr.ac.jbnu.se.tetris.core.GameState;
import kr.ac.jbnu.se.tetris.core.Piece;
import kr.ac.jbnu.se.tetris.core.PieceType;

/**
 * 보드 화면 컴포넌트의 입력 차단 규칙, 상태 표시, 좌표 계산, 이펙트 수명을 화면 없이 검증한다.
 * 실제 창 포커스가 필요한 키 디스패처는 BoardKeyboardDesktopSmoke가 맡는다.
 */
public final class BoardComponentTest {
    private static final int W = 260;
    private static final int H = 572;

    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                verifyKeyBindingsFollowGameStatus();
                verifyPauseAndItemKeys();
                verifyHiddenBoardIgnoresKeys();
                verifyOpponentBoardHasNoKeys();
                verifyStatusBarText();
                verifyCellCenters();
                verifyOverlay();
                verifyEffectsAppearAndReset();
                verifyLineClearCallout();
                verifyAutomaticLineClearEffect();
                verifyNotSerializable();
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        });
        System.out.println("BoardComponentTest: PASS");
    }

    // ── 입력 ─────────────────────────────────────────────────────────────

    private static void verifyKeyBindingsFollowGameStatus() {
        ShownBoard board = new ShownBoard(true);
        List<GameAction.Type> received = new ArrayList<GameAction.Type>();
        board.setInputHandlers(received::add, null);

        press(board, KeyEvent.VK_LEFT);
        check(received.isEmpty(), "keys do nothing before a game state arrives");

        GameEngine engine = startedEngine();
        board.setState(engine.getState());
        int[] keys = { KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT, KeyEvent.VK_UP, KeyEvent.VK_DOWN,
            KeyEvent.VK_SPACE, KeyEvent.VK_D, KeyEvent.VK_C };
        for (int key : keys) press(board, key);
        check(received.equals(Arrays.asList(GameAction.Type.MOVE_LEFT, GameAction.Type.MOVE_RIGHT,
                GameAction.Type.ROTATE_LEFT, GameAction.Type.ROTATE_RIGHT, GameAction.Type.HARD_DROP,
                GameAction.Type.SOFT_DROP, GameAction.Type.HOLD)), "each key maps to its action, got " + received);

        received.clear();
        send(engine, GameAction.Type.PAUSE);
        board.setState(engine.getState());
        for (int key : keys) press(board, key);
        check(received.isEmpty(), "movement keys are blocked while paused");

        board.setState(gameOver());
        for (int key : keys) press(board, key);
        check(received.isEmpty(), "movement keys are blocked after game over");

        board.setState(new GameEngine(() -> PieceType.O).getState());
        press(board, KeyEvent.VK_SPACE);
        check(received.isEmpty(), "movement keys are blocked before the game starts");

        board.setState(startedEngine().getState());
        board.setInputHandlers(null, null);
        press(board, KeyEvent.VK_LEFT);
        check(received.isEmpty(), "a board without an input handler swallows the key safely");
    }

    private static void verifyPauseAndItemKeys() {
        ShownBoard board = new ShownBoard(true);
        int[] pauses = { 0 };
        List<Integer> items = new ArrayList<Integer>();
        board.setInputHandlers(type -> { }, () -> pauses[0]++);
        board.setItemHandler(items::add);

        press(board, KeyEvent.VK_P);
        press(board, KeyEvent.VK_1);
        check(pauses[0] == 0 && items.isEmpty(), "pause and item keys need a game state");

        GameEngine engine = startedEngine();
        board.setState(engine.getState());
        press(board, KeyEvent.VK_P);
        for (int slot = 0; slot < 4; slot++) press(board, KeyEvent.VK_1 + slot);
        check(pauses[0] == 1, "P pauses a running game");
        check(items.equals(Arrays.asList(0, 1, 2, 3)), "1-4 select item slots 0-3, got " + items);

        send(engine, GameAction.Type.PAUSE);
        board.setState(engine.getState());
        items.clear();
        press(board, KeyEvent.VK_P);
        press(board, KeyEvent.VK_2);
        check(pauses[0] == 2, "P also resumes a paused game");
        check(items.isEmpty(), "items cannot be used while paused");

        board.setState(gameOver());
        press(board, KeyEvent.VK_P);
        press(board, KeyEvent.VK_1);
        check(pauses[0] == 2 && items.isEmpty(), "pause and items are ignored after game over");

        board.setState(startedEngine().getState());
        board.setInputHandlers(type -> { }, null);
        board.setItemHandler(null);
        press(board, KeyEvent.VK_P);
        press(board, KeyEvent.VK_1);
        check(pauses[0] == 2 && items.isEmpty(), "missing handlers are tolerated");
    }

    private static void verifyHiddenBoardIgnoresKeys() {
        Board hidden = new Board(null, true);
        List<GameAction.Type> received = new ArrayList<GameAction.Type>();
        hidden.setInputHandlers(received::add, null);
        hidden.setState(startedEngine().getState());
        press(hidden, KeyEvent.VK_LEFT);
        check(received.isEmpty(), "a board that is not on screen ignores its key bindings");
    }

    private static void verifyOpponentBoardHasNoKeys() {
        Board opponent = new ShownBoard(false);
        Object binding = opponent.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .get(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0));
        check(binding == null, "the opponent's board registers no key bindings");
        check(opponent.getActionMap().size() == 0, "the opponent's board registers no actions");
    }

    // ── 상태 표시와 좌표 ──────────────────────────────────────────────────

    private static void verifyStatusBarText() {
        JLabel status = new JLabel();
        Board board = new Board(status, false);
        GameEngine engine = startedEngine();
        board.setState(engine.getState());
        check(status.getText().contains("LINES  0") && status.getText().contains("COMBO  0"),
                "running game shows lines and a non-negative combo, got " + status.getText());
        check(board.getGameState() == engine.getState() || board.getGameState().getVersion() == engine.getState().getVersion(),
                "board exposes the state it was given");
        send(engine, GameAction.Type.PAUSE);
        board.setState(engine.getState());
        check("일시정지".equals(status.getText()), "paused text");
        board.setState(gameOver());
        check("게임 종료".equals(status.getText()), "game over text");
        board.setState(null);
        check("게임 종료".equals(status.getText()), "clearing the state leaves the last status text");
        new Board(null, false).setState(startedEngine().getState());
    }

    private static void verifyCellCenters() {
        Board board = new Board(null, false);
        board.setSize(W, H);
        int cell = Math.min(W / 10, H / 22);
        Point bottomLeft = board.cellCenter(0, 0);
        Point topRight = board.cellCenter(9, 21);
        check(topRight.x - bottomLeft.x == 9 * cell, "columns are one cell apart");
        check(bottomLeft.y - topRight.y == 21 * cell, "row 0 is drawn at the bottom");
        check(bottomLeft.x + topRight.x == W, "the grid is centred horizontally");
        check(bottomLeft.y + topRight.y == H, "the grid is centred vertically");

        int[][] outside = { { -1, 0 }, { 10, 0 }, { 0, -1 }, { 0, 22 } };
        for (int[] point : outside) {
            try {
                board.cellCenter(point[0], point[1]);
                throw new AssertionError("cell " + point[0] + "," + point[1] + " should be rejected");
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("outside"), "outside cell message");
            }
        }
        Board unsized = new Board(null, false);
        check(unsized.cellCenter(0, 0) != null, "a zero-sized board still answers without dividing by zero");
    }

    private static void verifyOverlay() {
        Board board = sized(false);
        GameEngine engine = startedEngine();
        board.setState(engine.getState());
        BufferedImage running = render(board);

        send(engine, GameAction.Type.PAUSE);
        board.setState(engine.getState());
        BufferedImage paused = render(board);
        check(!same(running, paused), "paused game is dimmed with an overlay");

        board.setState(gameOver());
        BufferedImage over = render(board);
        board.setOverlayText("WAITING");
        BufferedImage custom = render(board);
        check(!same(over, custom), "custom overlay text replaces the default caption");

        Board empty = sized(false);
        BufferedImage blank = render(empty);
        empty.setOverlayText("READY");
        check(!same(blank, render(empty)), "overlay text is shown even without a game state");
        empty.setOverlayText(null);
        check(same(blank, render(empty)), "clearing the overlay restores the plain grid");

        check(!same(render(sized(true)), render(sized(false))), "the player's board has a thicker frame");
    }

    // ── 이펙트 ───────────────────────────────────────────────────────────

    private static void verifyEffectsAppearAndReset() {
        ShownBoard board = new ShownBoard(true);
        board.setSize(W, H);
        board.setState(startedEngine().getState());
        BufferedImage plain = render(board);

        board.showPlacement(new Piece(PieceType.O), 4, 2);
        check(!same(plain, render(board)), "placement flash is drawn");
        board.resetEffects();
        check(same(plain, render(board)), "reset removes the placement flash");

        board.showAttack();
        BufferedImage attack = render(board);
        check(!same(plain, attack), "attack glow is drawn");
        board.resetEffects();

        Board opponent = sized(false);
        opponent.setState(startedEngine().getState());
        BufferedImage opponentPlain = render(opponent);
        opponent.showAttack();
        BufferedImage opponentAttack = render(opponent);
        check(!same(opponentPlain, opponentAttack), "opponent attack glow is drawn");
        check(firstChangedColumn(plain, attack) < W / 2 && lastChangedColumn(opponentPlain, opponentAttack) > W / 2,
                "the glow sits on the edge facing the arena: left for the player, right for the opponent");
        opponent.resetEffects();

        board.showGarbage();
        check(!same(plain, render(board)), "incoming garbage outlines and shakes the board");
        board.resetEffects();
        board.showHit();
        check(!same(plain, render(board)), "a hit tints the board");
        board.resetEffects();
        check(same(plain, render(board)), "reset clears every effect at once");
    }

    private static void verifyLineClearCallout() {
        Board board = sized(true);
        board.setAutomaticEffects(false);
        board.setState(startedEngine().getState());
        BufferedImage plain = render(board);

        board.showLineClear(4, 2, false);
        BufferedImage withCallout = render(board);
        board.setLineClearCalloutEnabled(false);
        BufferedImage beamOnly = render(board);
        check(!same(plain, beamOnly), "line clear beam and particles stay when the callout is off");
        check(changed(plain, withCallout) > changed(plain, beamOnly), "the callout banner covers the board centre");
        board.setLineClearCalloutEnabled(true);

        board.resetEffects();
        board.showLineClear(0, 0, true);
        check(!same(plain, render(board)), "perfect clear is announced even for a zero count");
        board.resetEffects();
        board.showLineClear(2, 0, false);
        check(!same(plain, render(board)), "ordinary line clear is announced");
        board.resetEffects();
    }

    private static void verifyAutomaticLineClearEffect() {
        GameEngine engine = startedEngine();
        GameState before = engine.getState();
        GameState after = clearOneLine(engine);
        check(after.getLinesCleared() > before.getLinesCleared(), "fixture clears a line");

        Board automatic = sized(true);
        automatic.setState(before);
        BufferedImage quiet = render(automatic);
        automatic.setState(after);
        Board manual = sized(true);
        manual.setAutomaticEffects(false);
        manual.setState(before);
        manual.setState(after);
        check(!same(render(automatic), render(manual)), "automatic boards celebrate a line clear on their own");
        check(quiet != null, "baseline frame rendered");
        automatic.resetEffects();
    }

    private static void verifyNotSerializable() throws Exception {
        try (ObjectOutputStream output = new ObjectOutputStream(new ByteArrayOutputStream())) {
            output.writeObject(new Board(null, false));
            throw new AssertionError("a live board must refuse serialization");
        } catch (NotSerializableException expected) {
            check(expected.getMessage().contains("Board"), "exception names the board class");
        }
    }

    // ── helpers ──────────────────────────────────────────────────────────

    /** 화면에 올라간 보드처럼 동작시킨다. headless에서는 isShowing()이 항상 false이기 때문이다. */
    private static final class ShownBoard extends Board {
        private static final long serialVersionUID = 1L;
        ShownBoard(boolean keyboard) { super(null, keyboard); }
        @Override public boolean isShowing() { return true; }
    }

    private static Board sized(boolean keyboard) {
        Board board = new Board(null, keyboard);
        board.setSize(W, H);
        return board;
    }

    private static void press(Board board, int keyCode) {
        Object name = board.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(keyCode, 0));
        if (name == null) throw new AssertionError("no binding for key " + keyCode);
        Action action = board.getActionMap().get(name);
        action.actionPerformed(new ActionEvent(board, ActionEvent.ACTION_PERFORMED, String.valueOf(name)));
    }

    private static GameEngine startedEngine() {
        GameEngine engine = new GameEngine(() -> PieceType.O);
        send(engine, GameAction.Type.START);
        check(engine.getState().getStatus() == GameState.Status.RUNNING, "fixture engine is running");
        return engine;
    }

    private static long sequence;

    private static void send(GameEngine engine, GameAction.Type type) {
        engine.dispatch(new GameAction(type, engine.getState().getActorId(), ++sequence));
    }

    private static GameState gameOver() {
        GameEngine engine = startedEngine();
        for (int i = 0; i < 400 && engine.getState().getStatus() != GameState.Status.GAME_OVER; i++) {
            send(engine, engine.getState().getActivePiece() == null ? GameAction.Type.GRAVITY_TICK : GameAction.Type.HARD_DROP);
        }
        check(engine.getState().getStatus() == GameState.Status.GAME_OVER, "fixture reaches game over");
        return engine.getState();
    }

    /** O 블록 다섯 개를 바닥에 나란히 놓아 두 줄을 지운다. */
    private static GameState clearOneLine(GameEngine engine) {
        for (int column = 0; column < 5 && engine.getState().getLinesCleared() == 0; column++) {
            for (int i = 0; i < 40 && engine.getState().getActivePiece() == null; i++) send(engine, GameAction.Type.GRAVITY_TICK);
            for (int i = 0; i < 12; i++) send(engine, GameAction.Type.MOVE_LEFT);
            for (int i = 0; i < column * 2; i++) send(engine, GameAction.Type.MOVE_RIGHT);
            send(engine, GameAction.Type.HARD_DROP);
        }
        for (int i = 0; i < 40 && engine.getState().getLinesCleared() == 0; i++) send(engine, GameAction.Type.GRAVITY_TICK);
        return engine.getState();
    }

    private static BufferedImage render(Board board) {
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try { board.paint(g); } finally { g.dispose(); }
        return image;
    }

    private static boolean same(BufferedImage a, BufferedImage b) { return changed(a, b) == 0; }

    private static int changed(BufferedImage a, BufferedImage b) {
        int count = 0;
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++)
                if (a.getRGB(x, y) != b.getRGB(x, y)) count++;
        return count;
    }

    private static int firstChangedColumn(BufferedImage a, BufferedImage b) {
        for (int x = 0; x < W; x++)
            for (int y = 0; y < H; y++)
                if (a.getRGB(x, y) != b.getRGB(x, y)) return x;
        throw new AssertionError("images are identical");
    }

    private static int lastChangedColumn(BufferedImage a, BufferedImage b) {
        for (int x = W - 1; x >= 0; x--)
            for (int y = 0; y < H; y++)
                if (a.getRGB(x, y) != b.getRGB(x, y)) return x;
        throw new AssertionError("images are identical");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private BoardComponentTest() { }
}
