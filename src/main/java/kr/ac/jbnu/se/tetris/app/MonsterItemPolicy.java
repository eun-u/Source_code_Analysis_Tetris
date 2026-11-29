package kr.ac.jbnu.se.tetris.app;

import java.util.ArrayList;
import java.util.List;
import kr.ac.jbnu.se.tetris.battle.ItemRules;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;
import kr.ac.jbnu.se.tetris.core.GameAction;
import kr.ac.jbnu.se.tetris.item.ItemIds;
import kr.ac.jbnu.se.tetris.item.ItemSpec;

/** Chooses manual items the monster may attempt after its planned actions. */
final class MonsterItemPolicy {
    private MonsterItemPolicy() { }

    static List<GameAction.ItemUse> candidates(ParticipantState self, ParticipantState player) {
        List<GameAction.ItemUse> choices = new ArrayList<GameAction.ItemUse>();
        for (String item : self.getItems()) {
            if (shouldSkip(item, self, player)) continue;
            boolean againstPlayer = ItemSpec.targetOf(item) == ItemSpec.Target.OPPONENT;
            choices.add(new GameAction.ItemUse(item, againstPlayer ? player.getId() : self.getId()));
        }
        return choices;
    }

    private static boolean shouldSkip(String item, ParticipantState self, ParticipantState player) {
        if (ItemSpec.isAutomatic(item)) return true;
        if (ItemRules.hasNoEffect(item, self.getHp() == self.getMaxHp(),
                self.getTimeWarpRemainingMillis() > 0)) return true;
        switch (item) {
            case ItemIds.FEVER_CHARGE:
                return self.isFeverActive();
            case ItemIds.NULLIFY:
                return player.getItems().isEmpty();
            default:
                return false;
        }
    }
}
