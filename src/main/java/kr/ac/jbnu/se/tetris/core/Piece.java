package kr.ac.jbnu.se.tetris.core;

/** 기존 테트로미노 좌표계를 유지한 불변 블록 및 위쪽으로 증가하는 보드 y 좌표 */
public final class Piece {
    private static final int[][][] SHAPES = {
        {{0, 0}, {0, 0}, {0, 0}, {0, 0}},
        {{0, -1}, {0, 0}, {-1, 0}, {-1, 1}},
        {{0, -1}, {0, 0}, {1, 0}, {1, 1}},
        {{0, -1}, {0, 0}, {0, 1}, {0, 2}},
        {{-1, 0}, {0, 0}, {1, 0}, {0, 1}},
        {{0, 0}, {1, 0}, {0, 1}, {1, 1}},
        {{-1, -1}, {0, -1}, {0, 0}, {0, 1}},
        {{1, -1}, {0, -1}, {0, 0}, {0, 1}}
    };

    private final PieceType type;
    private final int rotation;
    private final int[][] cells;
    private final long identity;
    private final String itemId;
    private final int oreCellIndex;

    public Piece(PieceType type) {
        if (type == null || type == PieceType.EMPTY || type == PieceType.GARBAGE) {
            throw new IllegalArgumentException("A falling piece needs a non-empty type");
        }
        this.type = type;
        this.rotation = 0;
        this.cells = copy(SHAPES[type.ordinal()]);
        this.identity = 0;
        this.itemId = null;
        this.oreCellIndex = -1;
    }

    Piece(PieceType type, long identity, String itemId, int oreCellIndex) {
        this(type, 0, copy(SHAPES[type.ordinal()]), identity, itemId, oreCellIndex);
    }

    /** 네트워크 표시 스냅샷에서 아이템 미노를 복원한다. */
    public static Piece withItem(PieceType type, String itemId, long identity) {
        return withItem(type, itemId, identity, itemId == null ? -1 : 0);
    }

    public static Piece withItem(PieceType type, String itemId, long identity, int oreCellIndex) {
        Piece base = new Piece(type);
        if (identity < 0) throw new IllegalArgumentException("Invalid piece identity");
        return new Piece(base.type, base.rotation, copy(base.cells), identity, itemId, oreCellIndex);
    }

    public Piece withItem(String itemId, long identity) {
        if (identity < 0) throw new IllegalArgumentException("Invalid piece identity");
        return new Piece(type, rotation, copy(cells), identity, itemId, itemId == null ? -1 : 0);
    }

    private Piece(PieceType type, int rotation, int[][] cells, long identity, String itemId, int oreCellIndex) {
        if (!isValidOreCell(itemId, oreCellIndex)) {
            throw new IllegalArgumentException("Invalid ore cell index");
        }
        this.type = type;
        this.rotation = rotation;
        this.cells = cells;
        this.identity = identity;
        this.itemId = itemId;
        this.oreCellIndex = oreCellIndex;
    }

    /** 표시 사본과 실제 블록이 공유하는 광석 칸 규칙. */
    static boolean isValidOreCell(String itemId, int oreCellIndex) {
        if (itemId == null) return oreCellIndex == -1;
        return oreCellIndex >= 0 && oreCellIndex <= 3;
    }

    private static int[][] copy(int[][] source) {
        int[][] result = new int[4][2];
        for (int i = 0; i < 4; i++) {
            result[i][0] = source[i][0];
            result[i][1] = source[i][1];
        }
        return result;
    }

    public PieceType getType() { return type; }
    public int getRotation() { return rotation; }
    public long getIdentity() { return identity; }
    public String getItemId() { return itemId; }
    public int getOreCellIndex() { return oreCellIndex; }
    public boolean hasOreAt(int index) { return itemId != null && index == oreCellIndex; }

    public int x(int index) { return cells[index][0]; }
    public int y(int index) { return cells[index][1]; }

    public int minY() {
        int minimum = cells[0][1];
        for (int i = 1; i < 4; i++) minimum = Math.min(minimum, cells[i][1]);
        return minimum;
    }

    public Piece rotateLeft() {
        return rotate(-1);
    }

    public Piece rotateRight() {
        return rotate(1);
    }

    private Piece rotate(int quarterTurn) {
        if (type == PieceType.O) return this;
        int[][] rotated = new int[4][2];
        for (int i = 0; i < 4; i++) {
            rotated[i][0] = -quarterTurn * cells[i][1];
            rotated[i][1] = quarterTurn * cells[i][0];
        }
        return new Piece(type, (rotation + quarterTurn + 4) % 4, rotated, identity, itemId, oreCellIndex);
    }
}
