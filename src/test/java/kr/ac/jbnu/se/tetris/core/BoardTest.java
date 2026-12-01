package kr.ac.jbnu.se.tetris.core;

/** 보드 충돌과 줄 제거의 경계 조건을 확인 */
public final class BoardTest {
    public static void main(String[] args) {
        geometryAndRotations();
        collisionAndSnapshot();
        lineCompression();
        rowChangesPreserveItemIdentity();
    }

    private static void geometryAndRotations() {
        int[][][] expected = {
            {{0,-1},{0,0},{-1,0},{-1,1}},
            {{0,-1},{0,0},{1,0},{1,1}},
            {{0,-1},{0,0},{0,1},{0,2}},
            {{-1,0},{0,0},{1,0},{0,1}},
            {{0,0},{1,0},{0,1},{1,1}},
            {{-1,-1},{0,-1},{0,0},{0,1}},
            {{1,-1},{0,-1},{0,0},{0,1}}
        };
        PieceType[] types = {PieceType.Z, PieceType.S, PieceType.I, PieceType.T,
                PieceType.O, PieceType.L, PieceType.J};
        for (int t = 0; t < types.length; t++) {
            Piece initial = new Piece(types[t]);
            for (int i = 0; i < 4; i++) {
                check(initial.x(i) == expected[t][i][0] && initial.y(i) == expected[t][i][1],
                        "Original geometry " + types[t]);
            }
            Piece current = initial;
            for (int r = 0; r < 4; r++) current = current.rotateRight();
            for (int i = 0; i < 4; i++) {
                check(current.x(i) == initial.x(i) && current.y(i) == initial.y(i),
                        "Four rotations restore " + types[t]);
            }
            check(initial.rotateRight().rotateLeft().x(0) == initial.x(0), "Inverse rotation");
            if (types[t] == PieceType.O) check(initial.rotateRight() == initial, "O keeps orientation");
            for (int ore = 0; ore < 4; ore++) {
                Piece item = Piece.withItem(types[t], "heal", 42, ore);
                Piece restored = item.rotateLeft().rotateRight();
                for (int i = 0; i < 4; i++) {
                    check(restored.x(i) == item.x(i) && restored.y(i) == item.y(i),
                            "Item piece inverse rotation preserves every cell");
                    check(restored.hasOreAt(i) == (i == ore), "Rotation preserves ore cell identity");
                }
                check(restored.getIdentity() == 42 && "heal".equals(restored.getItemId()),
                        "Rotation preserves source piece and item");
            }
        }
    }

    private static void collisionAndSnapshot() {
        Board board = new Board();
        Piece square = new Piece(PieceType.O);
        check(board.canPlace(square, 0, 1), "Square fits at left bottom");
        check(!board.canPlace(square, -1, 1), "Left wall");
        check(!board.canPlace(square, 9, 1), "Right wall");
        check(!board.canPlace(square, 0, 0), "Floor");
        check(!board.canPlace(square, 0, 22), "Ceiling");
        BoardState before = board.snapshot();
        board.place(square, 0, 1);
        check(!board.canPlace(square, 0, 1), "Locked cell collision");
        check(before.getCell(0, 0) == PieceType.EMPTY, "Snapshot does not follow mutation");
        check(board.snapshot().getCell(0, 0) == PieceType.O, "Locked piece is visible");
        boolean threw = false;
        try { before.getCell(-1, 0); } catch (IndexOutOfBoundsException expected) { threw = true; }
        check(threw, "Bounds check");
        check(before.getOriginId(0, 0) == 0 && before.getItemId(0, 0) == null,
                "Snapshot metadata at a valid cell");
        threw = false;
        try { before.getOriginId(-1, 0); } catch (IndexOutOfBoundsException expected) { threw = true; }
        check(threw, "Origin metadata bounds check");
        threw = false;
        try { before.getItemId(0, 22); } catch (IndexOutOfBoundsException expected) { threw = true; }
        check(threw, "Item metadata bounds check");
    }

    private static void lineCompression() {
        Board board = new Board();
        for (int x = 0; x < 10; x++) board.setCell(x, 0, PieceType.Z);
        board.setCell(4, 21, PieceType.T);
        check(board.removeFullLines() == 1, "One line removed");
        check(board.getCell(4, 20) == PieceType.T, "Top marker moved down");
        check(board.getCell(4, 21) == PieceType.EMPTY, "Original top row cleared");

        Board multi = new Board();
        for (int x = 0; x < 10; x++) {
            multi.setCell(x, 0, PieceType.Z);
            multi.setCell(x, 2, PieceType.S);
        }
        multi.setCell(3, 1, PieceType.I);
        multi.setCell(7, 3, PieceType.J);
        check(multi.removeFullLines() == 2, "Two lines removed");
        check(multi.getCell(3, 0) == PieceType.I, "Intervening row compressed");
        check(multi.getCell(7, 1) == PieceType.J, "Upper row compressed");
        check(multi.getCell(7, 21) == PieceType.EMPTY, "Unused top cleared");
    }

    private static void rowChangesPreserveItemIdentity() {
        Board board = new Board();
        board.place(Piece.withItem(PieceType.O, "heal", 42, 0), 3, 3);
        for (int x = 0; x < 10; x++) board.setCell(x, 0, PieceType.T);
        check(board.removeFullLines() == 1, "Remove row below item piece");
        check(board.snapshot().getOriginId(3, 2) == 42
                && "heal".equals(board.snapshot().getItemId(3, 2)), "Compression moves ore with source identity");
        check(board.snapshot().getOriginId(4, 2) == 42 && board.snapshot().getItemId(4, 2) == null,
                "Non-ore piece cells retain identity without acquiring an item");
        check(!board.addGarbageLine(4), "Garbage insertion has room");
        check(board.snapshot().getOriginId(3, 3) == 42
                && "heal".equals(board.snapshot().getItemId(3, 3)), "Garbage moves ore upward");
        check(board.clearBottomGarbageLine(), "Remove inserted garbage");
        check(board.snapshot().getOriginId(3, 2) == 42
                && "heal".equals(board.snapshot().getItemId(3, 2)), "Garbage removal restores ore position");
        for (int x = 0; x < 10; x++) {
            check(board.snapshot().getCell(x, 21) == PieceType.EMPTY
                    && board.snapshot().getOriginId(x, 21) == 0
                    && board.snapshot().getItemId(x, 21) == null, "Cleared top row has no stale metadata");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
