package kr.ac.jbnu.se.tetris.ui.seongeun.panels;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;
import kr.ac.jbnu.se.tetris.item.ItemSpec;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelButton;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.UniversityPixelTheme;

/** Owns the paired item controls, availability policy and click routing for both battle layouts. */
final class BattleItemSlots {
    private final JButton[] slots = new JButton[4];
    private final JButton[] pveSlots = new JButton[4];
    private final boolean[] automaticSlots = new boolean[4];
    private final Consumer<String> feedback;
    private IntConsumer itemAction;

    BattleItemSlots(Consumer<String> feedback) {
        this.feedback = feedback;
        for (int i = 0; i < slots.length; i++) slots[i] = createNormalSlot(i);
        for (int i = 0; i < pveSlots.length; i++) pveSlots[i] = createStorySlot(i);
    }

    int size() { return slots.length; }
    JButton normal(int index) { return slots[index]; }
    JButton story(int index) { return pveSlots[index]; }
    void setAction(IntConsumer action) { itemAction = action; }

    private JButton createNormalSlot(int index) {
        PixelButton slot = new PixelButton((index + 1) + "  빈 슬롯");
        slot.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        slot.secondary();
        slot.setAlignmentX(Component.LEFT_ALIGNMENT);
        slot.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        slot.setPreferredSize(new Dimension(100, 38));
        slot.addActionListener(event -> activate(index));
        slot.setEnabled(false);
        return slot;
    }

    private JButton createStorySlot(int index) {
        JButton slot = PveItemButtons.create();
        slot.putClientProperty("hudHotkey", index + 1);
        slot.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        slot.setFocusable(false);
        slot.addActionListener(event -> activate(index));
        slot.setEnabled(false);
        return slot;
    }

    private void activate(int index) {
        if (automaticSlots[index]) feedback.accept("자동 사용 아이템 · 조건이 맞으면 발동합니다.");
        else if (itemAction != null) itemAction.accept(index);
    }

    void update(BattleState state, ParticipantState local) {
        for (int i = 0; i < slots.length; i++) updateItemSlot(i, state, local);
    }

    private void updateItemSlot(int i, BattleState state, ParticipantState local) {
        List<String> items = local.getItems();
        List<Integer> charges = local.getItemCharges();
        boolean locked = i >= local.getItemSlots();
        boolean available = !locked && i < items.size() && items.get(i) != null;
        String item = available ? items.get(i) : null;
        int count = available && i < charges.size() ? charges.get(i) : 1;
        boolean automatic = ItemSpec.isAutomatic(item);
        boolean waitingForEarlierSlot = item != null && items.indexOf(item) != i;
        slots[i].setText(slotText(i, locked, item, count));
        automaticSlots[i] = automatic;
        java.awt.Color background = UniversityPixelTheme.PANEL_LIGHT;
        if (available) background = automatic ? UniversityPixelTheme.MINT : UniversityPixelTheme.GOLD;
        slots[i].setBackground(background);
        slots[i].setToolTipText(slotTooltip(i, locked, item, count, automatic, waitingForEarlierSlot));
        slots[i].setEnabled(item != null
                && !waitingForEarlierSlot
                && state.getStatus() == BattleState.Status.RUNNING);
        // 실제 보유 아이템 ID를 기준으로 PNG를 연결한다. 빈 슬롯/잠금에는 아이콘 없음.
        ImageIcon icon = item == null ? null : PveItemButtons.icon(item);
        pveSlots[i].setIcon(icon);
        pveSlots[i].setDisabledIcon(icon);
        pveSlots[i].putClientProperty("hudCharges", item == null ? 0 : Math.max(0, count));
        pveSlots[i].setText("");
        pveSlots[i].setToolTipText(slots[i].getToolTipText());
        pveSlots[i].setEnabled(slots[i].isEnabled());
    }

    private static String slotText(int index, boolean locked, String item, int count) {
        if (locked) return (index + 1) + " 잠김";
        if (item == null) return (index + 1) + " 빈 슬롯";
        return (index + 1) + " " + ItemSpec.categoryOf(item) + " " + ItemLabels.shortName(item)
                + (count > 1 ? "×" + count : "");
    }

    private static String slotTooltip(int index, boolean locked, String item, int count,
                                      boolean automatic, boolean waitingForEarlierSlot) {
        if (locked) return "유틸형 캐릭터가 4번 슬롯을 사용할 수 있습니다.";
        if (item == null) return "비어 있는 슬롯";
        String usage;
        if (automatic) usage = "조건이 맞으면 자동 사용";
        else if (waitingForEarlierSlot) usage = "같은 아이템의 앞 슬롯부터 사용";
        else usage = "클릭 또는 " + (index + 1) + " 키";
        return ItemLabels.name(item) + " [" + ItemSpec.categoryOf(item) + "] · " + count + "회 · " + usage;
    }

}
