package kr.ac.jbnu.se.tetris.ui.seongeun.components;

/** Immutable timestamped visual event. */
final class ArenaVisual {
    enum Effect {
        ATTACK, MONSTER_ATTACK, DAMAGE, HEAL, ITEM_ACQUIRE, ITEM_USE,
        LINE_CLEAR, FEVER, VICTORY, DEFEAT
    }

    final Effect effect;
    final int amount;
    final boolean targetMonster;
    final long started;
    final int serial;
    final String itemId;
    final int combo;
    final boolean perfect;
    ArenaVisual(Effect effect, int amount, boolean targetMonster, long started,
           int serial, String itemId, int combo, boolean perfect) {
        this.effect = effect;
        this.amount = amount;
        this.targetMonster = targetMonster;
        this.started = started;
        this.serial = serial;
        this.itemId = itemId;
        this.combo = combo;
        this.perfect = perfect;
    }
}
