package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Draws story dialogue within the free lanes supplied by the battle layout. */
final class ArenaSpeechPainter implements Serializable {
    private static final long serialVersionUID = 1L;
    private int storyLeftLaneEnd;
    private int storyRightLaneStart;

    void setLanes(int leftEnd, int rightStart) {
        storyLeftLaneEnd = leftEnd;
        storyRightLaneStart = rightStart;
    }

    /** Speech bubbles use vector drawing: no PNG or extra asset is necessary. */
    void paint(Graphics2D g, ArenaStage s, boolean player, String dialogueText) {
        // Use the actual free lane calculated by the Swing layout. A fixed 190px
        // bubble would start underneath the opposing board and be cut off by it.
        int width = Math.max(70, Math.min(player ? 210 : 190, storyDialogueLaneWidth(s, player)));
        int textSize = storyDialogueTextSize(width);
        int lineHeight = textSize + 5;
        g.setFont(UniversityPixelTheme.font(textSize, Font.BOLD));
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = speechLines(dialogueText, fm, width - 24, 8);
        int bodyHeight = 37 + lines.size() * lineHeight;
        int actorX = player ? s.playerCenterX() : s.monsterX;
        int actorTop = player ? s.portraitY : s.monsterFoot - s.monsterSize;
        int zoneX = storyDialogueLeft(s, player, width);
        // Keep bubbles above the HP bars and sprite silhouettes rather than covering them.
        int y = Math.max(12, Math.min(s.h - bodyHeight - 25, actorTop - bodyHeight - 58));
        int tailX = clampSpeech(actorX, zoneX + width / 4, zoneX + width * 3 / 4);
        int tailY = Math.min(s.h - 5, y + bodyHeight + 21);
        int baseX = clampSpeech(tailX, zoneX + 18, zoneX + width - 18);

        Graphics2D bubble = (Graphics2D) g.create();
        try {
            bubble.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Path2D.Float tail = new Path2D.Float();
            tail.moveTo(baseX - 13, y + bodyHeight - 4);
            tail.lineTo(tailX, tailY);
            tail.lineTo(baseX + 12, y + bodyHeight - 4);
            tail.closePath();
            bubble.setColor(new Color(85, 58, 41, 90));
            bubble.fillRoundRect(zoneX + 2, y + 4, width, bodyHeight, 25, 25);
            bubble.setColor(new Color(0xFFF9EC));
            bubble.fill(tail);
            bubble.fillRoundRect(zoneX, y, width, bodyHeight, 24, 24);
            bubble.setColor(new Color(0x54351F));
            bubble.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            bubble.draw(tail);
            bubble.drawRoundRect(zoneX + 1, y + 1, width - 2, bodyHeight - 2, 24, 24);
            // Hide the tail's joining line without obscuring the outline elsewhere.
            bubble.setColor(new Color(0xFFF9EC));
            bubble.fillRect(baseX - 11, y + bodyHeight - 5, 22, 5);
            bubble.setFont(UniversityPixelTheme.font(13, Font.BOLD));
            bubble.setColor(player ? new Color(0x08795D) : new Color(0xA34235));
            bubble.drawString(player ? "플레이어" : "몬스터", zoneX + 15, y + 22);
            bubble.setColor(new Color(0x14264B));
            bubble.setFont(UniversityPixelTheme.font(textSize, Font.BOLD));
            int baseline = y + 37;
            for (String line : lines) {
                bubble.drawString(line, zoneX + 15, baseline);
                baseline += lineHeight;
            }
        } finally { bubble.dispose(); }
    }

    private int storyDialogueLaneWidth(ArenaStage stage, boolean player) {
        if (player && storyLeftLaneEnd > 0) return storyLeftLaneEnd - 16;
        if (!player && storyRightLaneStart > 0) return stage.w - storyRightLaneStart - 16;
        return Math.max(130, Math.round(stage.w * 0.19f)) - 12;
    }

    private static int storyDialogueTextSize(int width) {
        if (width < 130) return 13;
        return width < 165 ? 14 : 16;
    }

    private int storyDialogueLeft(ArenaStage stage, boolean player, int width) {
        if (player) return 8;
        return storyRightLaneStart > 0 ? storyRightLaneStart + 8 : stage.w - width - 8;
    }

    private static int clampSpeech(int value, int low, int high) {
        return Math.max(low, Math.min(high, value));
    }

    private static List<String> speechLines(
        String text, FontMetrics metrics, int maxWidth, int maxLines) {

        List<String> lines = new ArrayList<String>();
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);

            if (ch == '\n' || (current.length() > 0
                    && metrics.stringWidth(current.toString() + ch) > maxWidth)) {

                if (current.length() > 0) {
                    lines.add(current.toString().trim());
                }

                current.setLength(0);

                if (ch == '\n') {
                    continue;
                }
            }

            current.append(ch);
        }

        if (current.length() > 0) {
            lines.add(current.toString().trim());
        }

        if (lines.isEmpty()) {
            lines.add("");
        }

        return clipSpeechLines(lines, metrics, maxWidth, maxLines);
    }

    /* 최대 줄 수를 초과한 말풍선의 마지막 줄을 너비에 맞게 자르고 말줄임표를 추가한다. */
    private static List<String> clipSpeechLines(
            List<String> lines, FontMetrics metrics,
            int maxWidth, int maxLines) {

        if (lines.size() <= maxLines) {
            return lines;
        }

        List<String> clipped =
                new ArrayList<String>(lines.subList(0, maxLines));

        String last = clipped.get(maxLines - 1);

        while (!last.isEmpty()
                && metrics.stringWidth(last + "…") > maxWidth) {

            last = last.substring(0, last.length() - 1);
        }

        clipped.set(maxLines - 1, last + "…");

        return clipped;
    }

}
