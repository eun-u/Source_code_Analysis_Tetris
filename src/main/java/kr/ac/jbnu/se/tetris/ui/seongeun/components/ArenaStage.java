package kr.ac.jbnu.se.tetris.ui.seongeun.components;

/* 무대 안 주요 위치. 크기가 바뀌어도 비율로 계산한다. */
final class ArenaStage {
    final int w;
    final int h;
    final int top;
    final int bottom;
    final int horizon;
    final int monsterSize;
    final int monsterX;
    final int monsterFoot;
    final int portraitW;
    final int portraitH;
    final int portraitX;
    final int portraitY;

    ArenaStage(int w, int h, boolean widePve, boolean online, int storyRightLaneStart, boolean hasPlayerIdle) {
        this.w = w; this.h = h;
        if (widePve) {
            top = 40;
            bottom = h - 22;
            horizon = h - 100;
            int naturalMonsterSize = Math.max(64, Math.min(Math.round(w * 0.18f), Math.round(h * 0.29f)));
            if (storyRightLaneStart > 0) {
                // Reserve a little space at each side so wide enemy sprites cannot
                // disappear behind the active board or the right window edge.
                monsterSize = Math.min(naturalMonsterSize,
                        Math.max(60, w - storyRightLaneStart - 22));
                int laneStart = storyRightLaneStart + 9;
                int laneEnd = w - 12;
                monsterX = (laneStart + laneEnd) / 2;
            } else {
                monsterSize = naturalMonsterSize;
                monsterX = w - Math.max(78, Math.round(w * 0.07f));
            }
            monsterFoot = h - 45;
            portraitW = Math.max(56, Math.min(Math.round(w * 0.15f), Math.round(h * 0.23f)));
            portraitH = portraitW * 7 / 6;
            portraitX = Math.max(8, Math.round(w * 0.095f) - portraitW / 2);
            portraitY = monsterFoot - portraitH;
            return;
        }
        top = 62;
        bottom = h - 58;
        int span = Math.max(80, bottom - top);
        horizon = top + Math.round(span * 0.60f);
        // PvP는 두 플레이어를 같은 크기와 거리로, PvE는 몬스터를 크게 보여 준다.
        monsterSize = online
                ? Math.max(52, Math.min(Math.round(w * 0.37f), Math.round(span * 0.44f)))
                : Math.max(60, Math.min(Math.round((w - 20) * 0.56f), Math.round(span * 0.66f)));
        monsterX = Math.round(w * (online ? 0.28f : 0.31f));
        monsterFoot = horizon + Math.round(monsterSize * 0.10f);
        float portraitWidthRatio = hasPlayerIdle ? 0.42f : 0.36f;
        float portraitHeightRatio = hasPlayerIdle ? 0.37f : 0.31f;
        portraitW = online ? monsterSize : Math.max(46, Math.min(Math.round(w * portraitWidthRatio),
                Math.round(span * portraitHeightRatio)));
        portraitH = online ? portraitW : portraitW * 7 / 6;
        portraitX = online ? Math.round(w * 0.72f) - portraitW / 2 : w - portraitW - 14;
        // 근접 공격 때 두 전투원이 실제로 만나는 높이. PvE의 작은 주인공만 약간 앞쪽에 둔다.
        portraitY = monsterFoot - portraitH + (online ? 0 : Math.min(16, span / 20));
    }

    int monsterCenterY() { return monsterFoot - monsterSize / 2; }
    int playerCenterX() { return portraitX + portraitW / 2; }
    int playerCenterY() { return portraitY + portraitH / 2; }
    int calloutY() { return top + Math.round((horizon - top) * 0.42f); }
}

