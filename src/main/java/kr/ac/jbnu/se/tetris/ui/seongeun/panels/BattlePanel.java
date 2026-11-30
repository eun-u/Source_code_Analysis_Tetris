package kr.ac.jbnu.se.tetris.ui.seongeun.panels;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;

import kr.ac.jbnu.se.tetris.audio.AudioService;
import kr.ac.jbnu.se.tetris.battle.BattleEvent;
import kr.ac.jbnu.se.tetris.battle.BattleState;
import kr.ac.jbnu.se.tetris.battle.ParticipantState;
import kr.ac.jbnu.se.tetris.core.BoardState;
import kr.ac.jbnu.se.tetris.core.GameEvent;
import kr.ac.jbnu.se.tetris.core.GameState;
import kr.ac.jbnu.se.tetris.core.PieceType;
import kr.ac.jbnu.se.tetris.item.ItemSpec;
import kr.ac.jbnu.se.tetris.story.MonsterTier;
import kr.ac.jbnu.se.tetris.ui.seongeun.Board;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.CartoonBattleTopHud;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.BattleDialogue;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.BattleLog;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.GarbageMeter;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.MiniPiecePreview;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.OnlineBattleGuideBar;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.OreFlightLayer;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelArena;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelButton;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.PixelMeter;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.StoryBattleFrame;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.UniversityPixelTheme;
import kr.ac.jbnu.se.tetris.ui.seongeun.components.CampusArt;
import kr.ac.jbnu.se.tetris.ui.seongeun.model.PlayerData;

/**
 * PvE와 PvP 모두 캠퍼스 풍경 위에서 캐릭터, 보드, HUD가 서로 가리지 않도록 배치한다.
 */
public class BattlePanel extends JPanel implements Scrollable {
    private static final Color BG = UniversityPixelTheme.BG, TEXT = UniversityPixelTheme.TEXT;
    private static final int GAP = 8, METER = 12;
    private static final String SPEAKER_PLAYER = "PLAYER";
    private static final String SPEAKER_MONSTER = "MONSTER";
    private static final String FEVER_TEXT = "FEVER";
    private static final String QUIT_BATTLE_TEXT = "전투 포기 [ESC]";
    private static final String QUIT_BATTLE_TOOLTIP = "현재 전투를 포기하고 로비로 돌아갑니다.";

    // Compact, readable rounded message banner above the FEVER HUD.
    private static JLabel createBattleStatusBanner() {
        JLabel banner = new JLabel("") {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    int w = getWidth(), h = getHeight();
                    if (w < 10 || h < 10) return;
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                    // Translucent light gray: let the campus art show through without washing out text.
                    g.setColor(new Color(34, 38, 41, 65));
                    g.fillRoundRect(1, 3, w - 2, h - 3, 17, 17);
                    g.setColor(new Color(238, 241, 244, 235));
                    g.fillRoundRect(0, 0, w, h - 3, 17, 17);
                    g.setColor(new Color(112, 119, 125, 200));
                    g.setStroke(new BasicStroke(1.5f));
                    g.drawRoundRect(1, 1, w - 3, h - 6, 15, 15);
                    g.setColor(new Color(255, 255, 255, 110));
                    g.drawRoundRect(3, 3, w - 7, h - 10, 13, 13);

                    // Small warning badge, with dark ink on the pale surface.
                    int cy = (h - 3) / 2;
                    g.setColor(new Color(0xE6B656));
                    g.fillOval(11, cy - 8, 16, 16);
                    g.setColor(new Color(0x4A3D2D));
                    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.drawLine(19, cy - 4, 19, cy + 1);
                    g.fillOval(18, cy + 4, 2, 2);
                } finally {
                    g.dispose();
                }
                super.paintComponent(graphics);
            }
        };
        banner.setOpaque(false);
        banner.setFont(UniversityPixelTheme.font(14, Font.BOLD));
        banner.setForeground(UniversityPixelTheme.TEXT);
        banner.setBorder(new EmptyBorder(4, 37, 6, 12));
        return banner;
    }

    // Theme.apply() normally maps unrecognized white JLabel text to the dark theme TEXT.
    // Restore true white immediately before JLabel paints (including after theme re-application).
    private static JLabel whiteFeverLabel(String text) {
        JLabel label = new JLabel(text) {
            @Override protected void paintComponent(Graphics graphics) {
                if (!Color.WHITE.equals(getForeground())) setForeground(Color.WHITE);
                super.paintComponent(graphics);
            }
        };
        label.setForeground(Color.WHITE);
        label.setFont(UniversityPixelTheme.font(16, Font.BOLD));
        return label;
    }

    // Keep story feedback above FEVER; PvP feedback uses the gap below the top bar.
    private void layoutStatusBanner() {
        int width = getWidth(), height = getHeight();
        if (width <= 0 || height <= 0) return;
        int margin = pveMargin(width, height);
        int side = margin + 12, bottom = margin + 23;
        String message = status.getText() == null ? "" : status.getText();
        int available = Math.max(0, width - side * 2 - 8);
        int desired = status.getFontMetrics(status.getFont()).stringWidth(message) + 53;
        int bannerX = side + 4;
        int bannerY = height - bottom + 7;
        if (online) {
            bannerY = topBar.getY() + topBar.getHeight() + 8;
            available = Math.min(available, Math.max(180, width / 3));
        } else {
            int footerHeight = clamp(Math.round(height * .123f), 96, 136);
            int footerBottom = Math.max(35, margin / 2 + 19);
            int footerTop = height - footerBottom - footerHeight;
            // The FEVER panel fills the footer; this gap keeps feedback fully visible.
            bannerY = footerTop - 44;
            // Long messages must not cover the playable cells at the board's bottom.
            available = Math.min(available, Math.max(1, playerBoard.getX() - bannerX - 10));
        }
        int bubbleWidth = Math.min(available, Math.max(160, desired));
        if (online) bannerX = Math.max(side, (width - bubbleWidth) / 2);
        Rectangle bounds = new Rectangle(bannerX, bannerY, bubbleWidth, 38);
        if (!bounds.equals(status.getBounds())) status.setBounds(bounds);
        status.setVisible(!message.trim().isEmpty());
    }

    private final PixelArena arena = new PixelArena();
    // Sequencing-only model: old bottom dialogue panel must not cover the characters.
    private final BattleDialogue dialogue = new BattleDialogue();
    // Short-lived combat facts are separate from character speech and never enter its queue.
    private final BattleLog battleLog = new BattleLog();
    private final OreFlightLayer oreFlights = new OreFlightLayer();
    private final JLabel playerName = label(SPEAKER_PLAYER), enemyName = label(SPEAKER_MONSTER);
    private final JLabel playerStatus = label("LINES 0"), enemyStatus = label("LINES 0");
    private final JLabel hold = label("HOLD"), next = label("NEXT");
    private final MiniPiecePreview holdPreview = new MiniPiecePreview("HOLD");
    private final MiniPiecePreview[] nextPreviews = {
        new MiniPiecePreview("1"), new MiniPiecePreview("2"), new MiniPiecePreview("3")
    };
    private final JLabel gauge = label("FEVER 0%"), pending = label("가비지 0");
    private final JLabel warp = label(" ");
    private final JLabel stats = label("<html>LINES 0<br>COMBO 0</html>");
    private final JLabel status = createBattleStatusBanner();
    private final JLabel clock = label("00:00");
    private final JLabel levelChip = CartoonBattleTopHud.levelChip("LV 1", UniversityPixelTheme.GOLD);
    private final JLabel title = label("MONSTER BATTLE");
    private final Board playerBoard = new Board(playerStatus, true);
    private final Board enemyBoard = new Board(enemyStatus, false);
    private final GarbageMeter garbage = new GarbageMeter();
    private final JButton[] slots = new JButton[4];
    private final boolean[] automaticSlots = new boolean[4];
    private final JButton resultTestButton = button("전투 정보");
    private final JButton backButton = CartoonBattleTopHud.quitButton(QUIT_BATTLE_TEXT);
    private final PixelMeter feverBar = new PixelMeter(100, UniversityPixelTheme.GOLD);
    private final JPanel topBar = new CartoonBattleTopHud(levelChip, title, clock, (PixelButton) backButton);
    private final JPanel leftColumn = column();
    private final JPanel rightColumn = column();
    // PvE 전용 HUD: 온라인 대전의 기존 좌우 열은 그대로 보존한다.
    private final JPanel pveHoldPanel = battlePreviewFrame(new BorderLayout(0, 3));
    private final JPanel pveNextPanel = battlePreviewFrame(null);
    private final JPanel pveFooter = new JPanel(null);
    private final OnlineBattleGuideBar onlineGuideBar = new OnlineBattleGuideBar();
    private final JPanel pveFeverPanel = new JPanel(null) {
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            StoryBattleFrame.drawFever((Graphics2D) graphics, getWidth(), getHeight());
        }
    };
    private final MiniPiecePreview pveHoldPreview = new MiniPiecePreview("HOLD");
    private final MiniPiecePreview[] pveNextPreviews = {
        new MiniPiecePreview("1"), new MiniPiecePreview("2"), new MiniPiecePreview("3")
    };
    private final JLabel pveFeverLabel = whiteFeverLabel(FEVER_TEXT);
    private final JLabel pveFeverPercent = whiteFeverLabel("0%");
    private final PixelMeter pveFeverBar = new PixelMeter(100, UniversityPixelTheme.GOLD);
    private final JButton[] pveSlots = new JButton[4];
    private final JPanel enemyColumn = new JPanel(null);
    private transient IntConsumer itemAction;
    private long feedbackUntil;
    private transient AudioService audio;
    private long lastEventId;
    private transient ParticipantState previousLocal;
    private transient ParticipantState previousEnemy;
    private boolean online;
    private String chapter = "university";
    private kr.ac.jbnu.se.tetris.app.BackgroundSkin backgroundSkin =
            kr.ac.jbnu.se.tetris.app.BackgroundSkin.DEFAULT;

    public void setBackgroundSkin(kr.ac.jbnu.se.tetris.app.BackgroundSkin skin) {
        backgroundSkin = skin == null ? kr.ac.jbnu.se.tetris.app.BackgroundSkin.DEFAULT : skin;
        arena.setBackgroundSkin(backgroundSkin);
        repaint();
    }
    private int feedbackGeneration;

    public BattlePanel() {
        // Preserve original FIFO/read duration and feed the current speaker to the arena.
        dialogue.setSpeechListener((speaker, text) -> {
            if (online || speaker == null || text == null) {
                arena.clearDialogue();
            } else if (speaker == BattleDialogue.Speaker.PLAYER) {
                arena.showDialogue(PixelArena.DialogueSpeaker.PLAYER, text);
            } else if (speaker == BattleDialogue.Speaker.MONSTER) {
                arena.showDialogue(PixelArena.DialogueSpeaker.MONSTER, text);
            } else {
                arena.clearDialogue();
            }
        });
        setLayout(null);
        setPreferredSize(new Dimension(850, 600));
        setBackground(BG);
        playerBoard.setAutomaticEffects(false); enemyBoard.setAutomaticEffects(false);
        // 스토리 전투에서는 중앙 라인 클리어 배너를 숨기고 타격/채굴 연출만 유지한다.
        playerBoard.setLineClearCalloutEnabled(false);

        // Compact pastel HUD; same labels, timer updates, and quit button callbacks.
        levelChip.setFont(UniversityPixelTheme.font(14, Font.BOLD));
        title.setFont(UniversityPixelTheme.font(15, Font.BOLD));
        title.setForeground(UniversityPixelTheme.TEXT);
        clock.setFont(UniversityPixelTheme.font(17, Font.BOLD));
        clock.setForeground(UniversityPixelTheme.TEXT);
        ((PixelButton) backButton).primary();
        backButton.setToolTipText(QUIT_BATTLE_TOOLTIP);
        add(topBar);

        buildLeftColumn();
        add(leftColumn);
        add(garbage);
        add(playerBoard);
        playerName.setForeground(UniversityPixelTheme.MINT);
        playerName.setHorizontalAlignment(SwingConstants.CENTER);
        add(playerName);
        buildRightColumn();
        add(rightColumn);
        buildPveHud();
        add(pveHoldPanel);
        add(pveNextPanel);
        add(pveFooter);
        add(onlineGuideBar);
        add(arena);
        add(battleLog);
        // The battle log overlays the wide stage, but does not intercept mouse events.
        setComponentZOrder(battleLog, 1);
        buildEnemyColumn();
        add(enemyColumn);
        add(status);
        add(oreFlights);
        // Swing은 인덱스 0을 맨 앞에 그린다. 채굴 광원이 보드와 슬롯 위를 지나야 한다.
        setComponentZOrder(oreFlights, 0);
        // 넓은 투명 무대는 게임 보드와 HUD 뒤에 표시한다.
        setComponentZOrder(arena, getComponentCount() - 1);
        // 알림창이 FEVER 패널 등의 HUD 뒤로 들어가지 않도록 최상위에 둔다.
        setComponentZOrder(status, 1);
        showPveHud(true);
    }

    /** PvE HOLD/NEXT outer shell. Existing PvP previews are not touched. */
    private static JPanel battlePreviewFrame(LayoutManager layout) {
        JPanel panel = new JPanel(layout) {
            @Override protected void paintComponent(Graphics graphics) {
                StoryBattleFrame.drawPreview((Graphics2D) graphics, getWidth(), getHeight());
            }
        };
        panel.setOpaque(false);
        return panel;
    }

    private void buildPveHud() {
        // PvE previews keep their live piece data in the new illustrated layout.
        pveHoldPanel.setOpaque(false);
        pveHoldPanel.setBorder(new EmptyBorder(7, 8, 8, 8));
        JLabel holdTitle = label("HOLD");
        holdTitle.setHorizontalAlignment(SwingConstants.CENTER);
        holdTitle.setForeground(new Color(0xFFF5E4));
        holdTitle.setFont(UniversityPixelTheme.font(14, Font.BOLD));
        pveHoldPanel.add(holdTitle, BorderLayout.NORTH);
        pveHoldPreview.setBattleHudStyle(true);
        pveHoldPanel.add(pveHoldPreview, BorderLayout.CENTER);

        pveNextPanel.setLayout(new BoxLayout(pveNextPanel, BoxLayout.Y_AXIS));
        pveNextPanel.setOpaque(false);
        pveNextPanel.setBorder(new EmptyBorder(7, 7, 9, 7));
        JLabel nextTitle = label("NEXT");
        nextTitle.setForeground(new Color(0xFFF5E4));
        nextTitle.setFont(UniversityPixelTheme.font(14, Font.BOLD));
        nextTitle.setAlignmentX(Component.CENTER_ALIGNMENT);
        pveNextPanel.add(nextTitle);
        pveNextPanel.add(Box.createVerticalStrut(4));
        for (MiniPiecePreview preview : pveNextPreviews) {
            preview.setBattleHudStyle(true);
            preview.setAlignmentX(Component.CENTER_ALIGNMENT);
            preview.setMaximumSize(new Dimension(Integer.MAX_VALUE, 77));
            preview.setPreferredSize(new Dimension(92, 77));
            pveNextPanel.add(preview);
            pveNextPanel.add(Box.createVerticalStrut(4));
        }

        pveFooter.setOpaque(false);
        pveFeverPanel.setOpaque(false);
        pveFeverPanel.setBorder(null);
        pveFeverLabel.setText(FEVER_TEXT);
        pveFeverLabel.setForeground(Color.WHITE);
        pveFeverLabel.setFont(UniversityPixelTheme.font(16, Font.BOLD));
        pveFeverPercent.setForeground(Color.WHITE);
        pveFeverPercent.setFont(UniversityPixelTheme.font(17, Font.BOLD));
        pveFeverPercent.setHorizontalAlignment(SwingConstants.RIGHT);
        pveFeverPanel.add(pveFeverLabel);
        pveFeverPanel.add(pveFeverBar);
        pveFeverPanel.add(pveFeverPercent);
        pveFooter.add(pveFeverPanel);
        for (int i = 0; i < pveSlots.length; i++) {
            final int index = i;
            JButton slot = PveItemButtons.create();
            slot.putClientProperty("hudHotkey", i + 1);
            slot.setFont(UniversityPixelTheme.font(12, Font.BOLD));
            slot.setFocusable(false);
            slot.addActionListener(event -> {
                if (automaticSlots[index]) setFeedback("자동 사용 아이템 · 조건이 맞으면 발동합니다.");
                else if (itemAction != null) itemAction.accept(index);
            });
            slot.setEnabled(false);
            pveSlots[i] = slot;
            pveFooter.add(slot);
        }
    }

    private void buildLeftColumn() {
        section(leftColumn, hold, UniversityPixelTheme.GOLD);
        holdPreview.setAlignmentX(Component.LEFT_ALIGNMENT);
        leftColumn.add(holdPreview);
        leftColumn.add(Box.createVerticalStrut(14));
        section(leftColumn, label("ITEM"), UniversityPixelTheme.GOLD);
        JLabel keyHint = label("숫자 1–4 키로 사용");
        keyHint.setFont(UniversityPixelTheme.font(10, Font.PLAIN));
        keyHint.setForeground(UniversityPixelTheme.TEXT_SUB);
        keyHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        leftColumn.add(keyHint);
        leftColumn.add(Box.createVerticalStrut(4));
        for (int i = 0; i < slots.length; i++) {
            final int index = i;
            slots[i] = button((i + 1) + "  빈 슬롯");
            slots[i].setFont(UniversityPixelTheme.font(12, Font.BOLD));
            slots[i].setAlignmentX(Component.LEFT_ALIGNMENT);
            slots[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
            slots[i].setPreferredSize(new Dimension(100, 38));
            slots[i].addActionListener(event -> {
                if (automaticSlots[index]) setFeedback("자동 사용 아이템 · 조건이 맞으면 발동합니다.");
                else if (itemAction != null) itemAction.accept(index);
            });
            slots[i].setEnabled(false);
            leftColumn.add(slots[i]);
            leftColumn.add(Box.createVerticalStrut(4));
        }
        leftColumn.add(Box.createVerticalGlue());
        String[][] keys = { {"←→", "이동"}, {"↑↓", "회전"}, {"SPACE", "낙하"}, {"C", "HOLD"}, {"P", "정지"} };
        for (String[] key : keys) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 1)); row.setOpaque(false);
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
            JLabel chip = UniversityPixelTheme.chip(key[0], UniversityPixelTheme.PANEL_LIGHT);
            chip.setFont(UniversityPixelTheme.font(10, Font.BOLD));
            row.add(chip);
            JLabel action = label(key[1]);
            action.setFont(UniversityPixelTheme.font(10, Font.PLAIN));
            action.setForeground(UniversityPixelTheme.TEXT_SUB);
            row.add(action);
            leftColumn.add(row);
        }
    }

    private void buildRightColumn() {
        section(rightColumn, next, UniversityPixelTheme.GOLD);
        for (MiniPiecePreview preview : nextPreviews) {
            preview.setAlignmentX(Component.LEFT_ALIGNMENT);
            rightColumn.add(preview);
            rightColumn.add(Box.createVerticalStrut(4));
        }
        rightColumn.add(Box.createVerticalStrut(10));
        gauge.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        section(rightColumn, gauge, UniversityPixelTheme.GOLD);
        feverBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        rightColumn.add(feverBar);
        rightColumn.add(Box.createVerticalStrut(3));
        warp.setFont(UniversityPixelTheme.font(10, Font.BOLD));
        warp.setForeground(UniversityPixelTheme.MINT);
        warp.setAlignmentX(Component.LEFT_ALIGNMENT);
        rightColumn.add(warp);
        rightColumn.add(Box.createVerticalStrut(10));
        pending.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        pending.setAlignmentX(Component.LEFT_ALIGNMENT);
        rightColumn.add(pending);
        rightColumn.add(Box.createVerticalGlue());
        // 보드가 쓰는 한 줄 상태 대신 좁은 칸에 맞게 두 줄 기록을 직접 보여 준다.
        playerStatus.setVisible(false);
        rightColumn.add(playerStatus);
        stats.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        stats.setForeground(UniversityPixelTheme.TEXT_SUB);
        stats.setAlignmentX(Component.LEFT_ALIGNMENT);
        rightColumn.add(stats);
    }

    private void buildEnemyColumn() {
        enemyColumn.setOpaque(false);
        enemyName.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        enemyName.setForeground(UniversityPixelTheme.CORAL);
        enemyName.setHorizontalAlignment(SwingConstants.CENTER);
        enemyStatus.setFont(UniversityPixelTheme.font(11, Font.BOLD));
        enemyStatus.setForeground(UniversityPixelTheme.TEXT_SUB);
        enemyStatus.setHorizontalAlignment(SwingConstants.CENTER);
        enemyColumn.add(enemyName);
        enemyColumn.add(enemyBoard);
        enemyColumn.add(enemyStatus);
    }

    private static JPanel column() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        return panel;
    }

    private static void section(JPanel parent, JLabel heading, Color color) {
        heading.setForeground(color);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.setBorder(new EmptyBorder(0, 0, 4, 0));
        parent.add(heading);
    }

    /** 캠퍼스 전투 배경 위에 실제 Swing 보드와 장식 프레임을 분리해 그린다. */
    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            if (online) paintOnlineShell(g);
            else paintPveShell(g);
        } finally { g.dispose(); }
    }

    private void paintPveShell(Graphics2D g) {
        BufferedImage backdrop = BattleFacade.pveBackdrop(
                kr.ac.jbnu.se.tetris.ui.seongeun.components.BackgroundSkinAssets.image(backgroundSkin, chapter), chapter);
        if (backdrop != null) BattleFacade.paintBackdropCover(g, backdrop, getWidth(), getHeight());
        else {
            g.setColor(new Color(0xA2D785));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
        // Frames are drawn behind the live Swing boards, never over the cells.
        StoryBattleFrame.drawBoard(g, playerBoard.getBounds(), "내 보드");
        if (enemyColumn.isVisible() && enemyBoard.getWidth() > 0) {
            Rectangle opponent = SwingUtilities.convertRectangle(enemyBoard.getParent(),
                    enemyBoard.getBounds(), this);
            StoryBattleFrame.drawBoard(g, opponent, "상대 보드");
        }
    }

    private void paintOnlineShell(Graphics2D g) {
        BufferedImage backdrop = BattleFacade.pveBackdrop(null, "university");
        if (backdrop != null) BattleFacade.paintBackdropCover(g, backdrop, getWidth(), getHeight());
        else {
            g.setColor(new Color(0xA1CBE9));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
        if (playerBoard.getWidth() <= 0 || enemyBoard.getWidth() <= 0) return;
        Rectangle opponent = SwingUtilities.convertRectangle(enemyBoard.getParent(),
                enemyBoard.getBounds(), this);
        StoryBattleFrame.drawBoard(g, playerBoard.getBounds(), "내 보드");
        StoryBattleFrame.drawBoard(g, opponent, "상대 보드");
    }

    /** Both modes keep the active board cells separate from their decorative frames. */
    @Override public void doLayout() {
        int width = getWidth(), height = getHeight();
        if (width <= 0 || height <= 0) return;
        oreFlights.setBounds(0, 0, width, height);
        int margin = pveMargin(width, height);
        int side = margin + 12, top = margin + 68;
        int bottom = online ? margin + 23 : Math.max(35, margin / 2 + 19);
        int headerHeight = clamp(Math.round(height * .073f), 54, 74);
        int illustratedHeaderHeight = online ? clamp(Math.round(height * .082f), 64, 104) : headerHeight;
        topBar.setBounds(side + 4, margin + 6, Math.max(0, width - side * 2 - 8),
                illustratedHeaderHeight);
        resultTestButton.setVisible(false);
        if (online) {
            showPveHud(true);
            playerName.setVisible(false);
            garbage.setVisible(false);
            layoutOnline(width, side);
            layoutStatusBanner();
            return;
        }

        showPveHud(true);
        garbage.setVisible(true);
        enemyColumn.setVisible(true);
        playerName.setVisible(false);
        int interiorWidth = Math.max(0, width - side * 2);
        int footerHeight = clamp(Math.round(height * .123f), 96, 136);
        int footerTop = height - bottom - footerHeight;
        int boardAreaHeight = Math.max(220, footerTop - top - 30);
        // Both boards are real 10x22 grids. The opposing one is deliberately smaller.
        int cell = Math.max(9, Math.min(31, Math.min((boardAreaHeight - 10) / 22,
                Math.max(9, (interiorWidth - 345) / 18))));
        int enemyCell = Math.max(8, Math.round(cell * 0.78f));
        int boardWidth = cell * 10 + 2, boardHeight = cell * 22 + 2;
        int enemyWidth = enemyCell * 10 + 2, enemyHeight = enemyCell * 22 + 2;
        int hudWidth = clamp(Math.round(width * 0.082f), 73, 105);
        int enemyX = side + interiorWidth - Math.max(87, Math.round(interiorWidth * 0.16f)) - enemyWidth;
        int boardX = side + Math.max(128, Math.round(interiorWidth * 0.23f));
        // Leave an actual gap between NEXT and the opponent frame at minimum window size.
        boardX -= Math.max(0, boardX + boardWidth + 15 + hudWidth + 24 - enemyX);
        int boardY = top + 26 + Math.max(0, (boardAreaHeight - boardHeight) / 2);
        int enemyY = boardY + (boardHeight - enemyHeight) / 2;
        playerBoard.setBounds(boardX, boardY, boardWidth, boardHeight);
        enemyColumn.setBounds(enemyX, enemyY, enemyWidth, enemyHeight);
        enemyBoard.setBounds(0, 0, enemyWidth, enemyHeight);
        garbage.setBounds(boardX - METER - 4, boardY + 1,
                METER, Math.max(0, boardHeight - 2));

        pveHoldPanel.setBounds(boardX - hudWidth - 15, boardY + 18, hudWidth, 133);
        pveNextPanel.setBounds(boardX + boardWidth + 15, boardY + 18, hudWidth,
                Math.min(282, Math.max(215, boardHeight - 28)));

        // Characters are drawn in the outside lanes by the transparent PixelArena.
        arena.setBounds(side, top, interiorWidth, Math.max(1, footerTop - top));
        arena.setStorySafeLanes(pveHoldPanel.getX() - side,
                enemyX + enemyWidth - side);
        int noticeWidth = Math.max(120, Math.min(270, boardX - side - 18));
        battleLog.setBounds(side + 12, top + 5, noticeWidth, BattleLog.preferredHeight());
        // 네 개의 아이템을 레퍼런스처럼 정사각형으로 묶고 우측에 정렬한다.
        int itemGap = 10;
        int itemSize = Math.min(clamp(Math.round(width * .082f), 54, 116),
                footerHeight - 9);
        int itemGroupWidth = itemSize * 4 + itemGap * 3;
        int itemStartX = interiorWidth - itemGroupWidth;
        int feverWidth = Math.min(clamp(Math.round(interiorWidth * .41f), 190, 570),
                Math.max(130, itemStartX - 18));
        pveFooter.setBounds(side, footerTop, interiorWidth, footerHeight);
        pveFeverPanel.setBounds(0, 4, feverWidth, footerHeight - 7);
        for (int i = 0; i < pveSlots.length; i++) {
            pveSlots[i].setBounds(itemStartX + i * (itemSize + itemGap),
                    footerHeight - itemSize - 2, itemSize, itemSize);
        }
        int feverLabelY = clamp((footerHeight - 7 - 64) / 2, 7, 32);
        pveFeverLabel.setBounds(45, feverLabelY, feverWidth - 60, 23);
        pveFeverBar.setBounds(14, feverLabelY + 29, Math.max(20, feverWidth - 99), 27);
        pveFeverPercent.setBounds(feverWidth - 78, feverLabelY + 25, 62, 30);
        layoutStatusBanner();
    }

    private void showPveHud(boolean pve) {
        leftColumn.setVisible(!pve);
        rightColumn.setVisible(!pve);
        pveHoldPanel.setVisible(pve);
        pveNextPanel.setVisible(pve);
        pveFooter.setVisible(pve);
        onlineGuideBar.setVisible(online);
        // Enemy game state is already updated in setState(); PvE now renders it too.
        enemyColumn.setVisible(true);
        enemyName.setVisible(!pve);
        enemyStatus.setVisible(!pve);
        arena.setWidePve(pve);
        battleLog.setVisible(pve && !online);
    }

    /** PvP reference: HOLD / large own board / NEXT / small rival board / two outside avatars. */
    private void layoutOnline(int width, int side) {
        int height = getHeight();
        int guideHeight = clamp(Math.round(height * .055f), 48, 64);
        int guideBottom = Math.max(8, pveMargin(width, height) / 3);
        int guideY = height - guideBottom - guideHeight;
        onlineGuideBar.setBounds(side, guideY, Math.max(1, width - side * 2), guideHeight);

        int footerHeight = clamp(Math.round(height * .115f), 96, 136);
        int footerY = guideY - footerHeight - 8;
        int top = topBar.getY() + topBar.getHeight() + clamp(Math.round(height * .04f), 24, 45);
        int usableHeight = Math.max(220, footerY - top - 18);
        int cell = Math.max(9, Math.min(40, Math.min(usableHeight / 22, Math.round(width * .021f))));
        int enemyCell = Math.max(8, Math.round(cell * .85f));
        int boardWidth = cell * 10 + 2, boardHeight = cell * 22 + 2;
        int enemyWidth = enemyCell * 10 + 2, enemyHeight = enemyCell * 22 + 2;
        int boardX = Math.round(width * .255f);
        int boardY = top + Math.max(0, (usableHeight - boardHeight) / 2);
        int enemyX = Math.round(width * .635f);
        int enemyY = boardY + Math.max(36, (boardHeight - enemyHeight) / 2);

        playerBoard.setBounds(boardX, boardY, boardWidth, boardHeight);
        enemyColumn.setBounds(enemyX, enemyY, enemyWidth, enemyHeight);
        enemyBoard.setBounds(0, 0, enemyWidth, enemyHeight);
        enemyName.setBounds(0, 0, 0, 0);
        enemyStatus.setBounds(0, 0, 0, 0);

        int hudWidth = clamp(Math.round(width * .073f), 70, 108);
        int holdHeight = width < 950 ? 101 : 138;
        pveHoldPanel.setBounds(boardX - hudWidth - 23, boardY + 26, hudWidth, holdHeight);
        pveNextPanel.setBounds(boardX + boardWidth + 23, boardY + 26,
                hudWidth, clamp(Math.round(height * .33f), 224, 345));

        int arenaTop = topBar.getY() + topBar.getHeight() + 4;
        arena.setBounds(side, arenaTop, Math.max(1, width - 2 * side),
                Math.max(1, footerY - arenaTop));
        arena.setStorySafeLanes(boardX - hudWidth - 27 - side,
                enemyX + enemyWidth + 24 - side);
        battleLog.setBounds(side, top, 1, 1);

        int itemGap = clamp(Math.round(width * .008f), 7, 12);
        int itemSize = Math.min(clamp(Math.round(width * .085f), 55, 115), footerHeight - 7);
        int groupWidth = itemSize * pveSlots.length + itemGap * (pveSlots.length - 1);
        int footerWidth = Math.max(1, width - side * 2);
        pveFooter.setBounds(side, footerY, footerWidth, footerHeight);
        int itemStartX = footerWidth - groupWidth;
        int feverWidth = Math.min(Math.round(footerWidth * .43f), itemStartX - 16);
        pveFeverPanel.setBounds(0, 2, Math.max(150, feverWidth), footerHeight - 5);
        for (int i = 0; i < pveSlots.length; i++) {
            pveSlots[i].setBounds(itemStartX + i * (itemSize + itemGap),
                    footerHeight - itemSize - 2, itemSize, itemSize);
        }
        int labelY = clamp((footerHeight - 65) / 2, 6, 28);
        pveFeverLabel.setBounds(56, labelY, Math.max(40, feverWidth - 70), 23);
        pveFeverBar.setBounds(17, labelY + 29, Math.max(20, feverWidth - 105), 27);
        pveFeverPercent.setBounds(feverWidth - 78, labelY + 25, 62, 30);
    }

    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }
    private static int pveMargin(int width, int height) {
        return clamp(26 + Math.min((width - 820) / 20, (height - 615) / 10), 26, 46);
    }

    private static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(TEXT);
        label.setFont(UniversityPixelTheme.font(14, Font.BOLD));
        return label;
    }
    private static JButton button(String text) {
        PixelButton button = new PixelButton(text);
        button.setFont(UniversityPixelTheme.font(12, Font.BOLD));
        button.secondary();
        return button;
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 16; }
    @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return Math.max(16, (orientation == SwingConstants.VERTICAL ? visible.height : visible.width) - 16);
    }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    /** 칸 크기를 창에 맞춰 줄이므로 세로 스크롤 없이 항상 한 화면에 보인다. */
    @Override public boolean getScrollableTracksViewportHeight() { return true; }

    public void setPlayers(PlayerData player, PlayerData enemy) {
        playerName.setText(player.getNickname());
        enemyName.setText(enemy.getNickname());
        feedbackGeneration++;
        arena.resetForEncounter();
        battleLog.clear();
    }
    public void startBattle() { playerBoard.start(); }
    public void setResultAction(ActionListener listener) { resultTestButton.addActionListener(listener); }
    public void setItemAction(IntConsumer action) { itemAction = action; }
    public void setBackAction(ActionListener action) { backButton.addActionListener(action); }
    public void setMode(boolean online) {
        if (this.online == online) return;
        dialogue.clear();
        arena.clearDialogue();
        battleLog.clear();
        this.online = online;
        playerBoard.setLineClearCalloutEnabled(online);
        if (online) {
            ((PixelButton) backButton).danger();
            backButton.setText("대전 포기 [ESC]");
            backButton.setToolTipText("진행 중인 온라인 대전을 기권하고 로비로 돌아갑니다.");
            UniversityPixelTheme.setChip(levelChip, "ONLINE", UniversityPixelTheme.MINT);
            title.setText("1:1 PvP 대전");
            arena.setChapter("university");
        } else {
            ((PixelButton) backButton).primary();
            backButton.setText(QUIT_BATTLE_TEXT);
            backButton.setToolTipText(QUIT_BATTLE_TOOLTIP);
        }
        arena.setOnline(online);
        revalidate();
        repaint();
    }
    public void setAudio(AudioService service) { audio = service; }
    public void setEncounter(String chapter, int level, MonsterTier pattern, String art) {
        online = false;
        playerBoard.setLineClearCalloutEnabled(false);
        this.chapter = chapter;
        ((PixelButton) backButton).primary();
        backButton.setText(QUIT_BATTLE_TEXT);
        backButton.setToolTipText(QUIT_BATTLE_TOOLTIP);
        UniversityPixelTheme.setChip(levelChip, "LV " + level,
                pattern == MonsterTier.BOSS ? UniversityPixelTheme.CORAL : UniversityPixelTheme.GOLD);
        String course = "graduation".equals(chapter) ? "졸업 과정" : "employment".equals(chapter) ? "취업 과정" : "대학교 과정";
        String tier = pattern == MonsterTier.BOSS ? "BOSS BATTLE" : pattern == MonsterTier.ELITE ? "ELITE" : "BATTLE";
        title.setText(course + "  ·  " + tier);
        arena.setChapter(chapter); arena.setMonsterPattern(pattern); arena.setMonsterArt(art); arena.setOnline(false);
        battleLog.clear();
        revalidate();
        repaint();
    }
    public void resetFeedback() {
        dialogue.clear();
        arena.clearDialogue();
        battleLog.clear();
        feedbackGeneration++;
        previousLocal = previousEnemy = null; lastEventId = 0; feedbackUntil = 0;
        playerBoard.resetEffects(); enemyBoard.resetEffects();
        oreFlights.reset();
        arena.resetForEncounter();
        garbage.setPending(0, 0);
    }
    public void finish(boolean won) { arena.showEffect(won ? PixelArena.Effect.VICTORY : PixelArena.Effect.DEFEAT, 0); }
    private void sound(AudioService.Event event) { if (audio != null) audio.play(event); }
    private void soundAtImpact(AudioService.Event event) {
        if (audio == null) return;
        final int generation = feedbackGeneration;
        Timer timer = new Timer(PixelArena.IMPACT_MS, action -> {
            if (generation == feedbackGeneration) sound(event);
        });
        timer.setRepeats(false);
        timer.start();
    }
    private void showHitAtImpact(Board target) {
        final int generation = feedbackGeneration;
        Timer timer = new Timer(PixelArena.IMPACT_MS, action -> {
            if (generation == feedbackGeneration) target.showHit();
        });
        timer.setRepeats(false);
        timer.start();
    }
    public void applyEvents(List<BattleEvent> events, String localId) {
        if (events == null || events.isEmpty()) return;
        // Reject repeated wire events before updating either visuals or combat notices.
        List<BattleEvent> accepted = new ArrayList<BattleEvent>();
        for (BattleEvent event : events) {
            if (event.getEventId() <= lastEventId) continue;
            lastEventId = event.getEventId();
            if (!online) accepted.add(event);
            applyEvent(event, localId);
        }
        // Render completed notices only once all related events in this engine update are known.
        if (!online) recordBattleNotices(accepted, localId);
    }

    /** 이벤트 종류별 연출·효과음·피드백 처리 메서드를 호출한다. */
    private void applyEvent(BattleEvent event, String localId) {
        boolean local = localId != null && localId.equals(event.getActorId());
        Board board = local ? playerBoard : enemyBoard;
        if (event.getType() == BattleEvent.Type.DAMAGE) {
            showDamageEvent(event, local);
        } else if (event.getType() == BattleEvent.Type.GARBAGE_RECEIVED) {
            board.showGarbage(event.getAmount());
        } else if (event.getType() == BattleEvent.Type.ITEM_ACQUIRED) {
            showItemAcquired(event, local);
        } else if (event.getType() == BattleEvent.Type.ITEM_USED) {
            showItemUsed(event, localId);
        } else if (event.getType() == BattleEvent.Type.ITEM_REMOVED) {
            if (localId != null && localId.equals(event.getTargetId())) setFeedback("아이템이 무효화됨 · " + ItemLabels.name(event.getReason()));
        } else if (event.getType() == BattleEvent.Type.CORE_EVENT && event.getCoreEvent() != null) {
            showCoreEvent(event.getCoreEvent(), board, local);
        }
    }

    private void showDamageEvent(BattleEvent event, boolean local) {
        if (local) { playerBoard.showAttack(); showHitAtImpact(enemyBoard); }
        else { enemyBoard.showAttack(); showHitAtImpact(playerBoard); }
        arena.showEffect(local ? PixelArena.Effect.ATTACK : PixelArena.Effect.MONSTER_ATTACK,
                event.getAmount(), local);
        soundAtImpact(local ? AudioService.Event.ATTACK : AudioService.Event.HIT);
        setFeedback((local ? "공격 적중  " : "피격  ") + event.getAmount() + " DAMAGE");
    }

    private void showItemAcquired(BattleEvent event, boolean local) {
        boolean mined = local && showOreFlight(event);
        if (!mined) arena.showEffect(PixelArena.Effect.ITEM_ACQUIRE, event.getAmount(), !local);
        if (local) {
            sound(AudioService.Event.ITEM_ACQUIRE);
            setFeedback((mined ? "광석 채굴 · " : "아이템 획득 · ") + ItemLabels.name(event.getReason()));
        }
    }

    private void showItemUsed(BattleEvent event, String localId) {
        boolean local = localId != null && localId.equals(event.getActorId());
        boolean targetMonster = localId != null && !localId.equals(event.getTargetId());
        arena.showItemEffect(event.getReason(), targetMonster); sound(AudioService.Event.ITEM_USE);
        if (local) setFeedback("아이템 사용 · " + ItemLabels.name(event.getReason()));
    }

    private void showCoreEvent(GameEvent core, Board board, boolean local) {
        if (core.getType() == GameEvent.Type.PIECE_PLACED) {
            board.showPlacement(core.getPiece(), core.getX(), core.getY());
            arena.showPlacement(!local);
            if (local) sound(AudioService.Event.DROP);
        } else if (core.getType() == GameEvent.Type.LINE_CLEAR) {
            board.showLineClear(core.getLineCount(), core.getCombo(), core.isPerfectClear());
            arena.showClear(core.getLineCount(), core.getCombo(), core.isPerfectClear(), !local);
            if (local) sound(AudioService.Event.LINE_CLEAR);
        } else if (local && core.getType() == GameEvent.Type.PIECE_ROTATED) {
            sound(AudioService.Event.ROTATE);
        }
    }

    /**
     * Formats one batch of accepted engine events. Linked LINE_CLEAR events share a core ID;
     * standalone damage/garbage and item consequences are paired in event order.
     */
    private void recordBattleNotices(List<BattleEvent> events, String localId) {
        BattleNoticeBuilder builder = new BattleNoticeBuilder(enemyLabel());
        for (BattleEvent event : events) builder.add(event, localId);
        for (BattleNoticeBuilder.BattleNotice notice : builder.notices()) battleLog.push(notice.side(), notice.text());
    }

    private String enemyLabel() {
        String name = enemyName.getText();
        return name == null || name.trim().isEmpty() || SPEAKER_MONSTER.equals(name)
                ? "일반 몬스터" : name;
    }

    private boolean showOreFlight(BattleEvent event) {
        int x = event.getItemSourceX(), y = event.getItemSourceY();
        int index = event.getItemSlotIndex();
        if (x < 0 || x >= 10 || y < 0 || y >= 22 || index < 0 || index >= slots.length
                || playerBoard.getWidth() <= 0 || pveSlots[index].getWidth() <= 0) return false;
        Point from = SwingUtilities.convertPoint(playerBoard, playerBoard.cellCenter(x, y), this);
        JButton targetSlot = pveSlots[index];
        Point to = SwingUtilities.convertPoint(targetSlot,
                new Point(targetSlot.getWidth() / 2, targetSlot.getHeight() / 2), this);
        oreFlights.launch(from, to, targetSlot.getWidth(), targetSlot.getHeight());
        return true;
    }
    /** Story dialogue is presented near its actual speaker, not in the status ticker. */
    public void showStoryDialogue(String speaker, String text) {
        if (online || speaker == null || text == null || text.trim().isEmpty()) return;
        if ("플레이어".equals(speaker) || SPEAKER_PLAYER.equalsIgnoreCase(speaker))
            dialogue.enqueue(BattleDialogue.Speaker.PLAYER, text);
        else if ("몬스터".equals(speaker) || SPEAKER_MONSTER.equalsIgnoreCase(speaker))
            dialogue.enqueue(BattleDialogue.Speaker.MONSTER, text);
        else setFeedback(speaker + ": " + text); // Narration remains in the status ticker.
    }

    public void setFeedback(String text) {
        // Compatibility for story cues from other callers: never show a second box.
        if (!online && text != null) {
            int delimiter = text.indexOf(':');
            if (delimiter < 0) delimiter = text.indexOf('：');
            if (delimiter > 0) {
                String speaker = text.substring(0, delimiter).trim();
                if ("플레이어".equals(speaker) || "몬스터".equals(speaker)
                        || SPEAKER_PLAYER.equalsIgnoreCase(speaker) || SPEAKER_MONSTER.equalsIgnoreCase(speaker)) {
                    showStoryDialogue(speaker, text.substring(delimiter + 1).trim());
                    return;
                }
            }
        }
        feedbackUntil = System.currentTimeMillis() + 2500;
        status.setText("▶ " + text);
        status.setForeground(UniversityPixelTheme.CORAL);
        layoutStatusBanner();
    }
    public Board getPlayerBoard() { return playerBoard; }
    public Board getEnemyBoard() { return enemyBoard; }

    public void setState(BattleState state, String localId) {
        if (state == null || localId == null) return;
        ParticipantState local = state.getParticipant(localId);
        if (local == null) return;
        ParticipantState enemy = findEnemy(state, localId);
        if (enemy == null) return;
        playStateChangeEffects(local, enemy);
        previousLocal = local; previousEnemy = enemy;
        updateBoardsAndHeader(local, enemy);
        GameState game = local.getGameState();
        updateStatsAndPreviews(game);
        updateFeverDisplay(local);
        updateWarpAndGarbage(local);
        updateItemSlots(state, local);
        updateClockAndBanner(state);
    }

    private static ParticipantState findEnemy(BattleState state, String localId) {
        for (ParticipantState participant : state.getParticipants().values())
            if (!localId.equals(participant.getId())) return participant;
        return null;
    }

    /** 이전 상태와 비교해 회복·온라인 효과·피버 시작 연출을 재생한다. */
    private void playStateChangeEffects(ParticipantState local, ParticipantState enemy) {
        if (previousLocal != null && local.getHp() > previousLocal.getHp()) sound(AudioService.Event.HEAL);
        if (previousEnemy != null && enemy.getHp() > previousEnemy.getHp()) sound(AudioService.Event.HEAL);
        if (online) {
            onlineEffects(previousLocal, local, playerBoard, false);
            onlineEffects(previousEnemy, enemy, enemyBoard, true);
        }
        if (previousLocal != null && !previousLocal.isFeverActive() && local.isFeverActive()) {
            arena.showEffect(PixelArena.Effect.FEVER, 0); sound(AudioService.Event.FEVER);
        }
    }

    private void updateBoardsAndHeader(ParticipantState local, ParticipantState enemy) {
        playerName.setText(local.getName());
        enemyName.setText(enemy.getName());
        playerBoard.setState(local.getGameState());
        enemyBoard.setState(enemy.getGameState());
        GameState enemyGame = enemy.getGameState();
        enemyStatus.setText("<html>LINES " + enemyGame.getLinesCleared()
                + "<br>COMBO " + Math.max(0, enemyGame.getCombo()) + "</html>");
        arena.update(local.getName(), local.getHp(), local.getMaxHp(),
                enemy.getName(), enemy.getHp(), enemy.getMaxHp());
        arena.setFever(local.isFeverActive());
    }

    private void updateStatsAndPreviews(GameState game) {
        stats.setText("<html>LINES " + game.getLinesCleared() + "<br>COMBO " + Math.max(0, game.getCombo()) + "</html>");
        onlineGuideBar.setStats(game.getLinesCleared(), Math.max(0, game.getCombo()),
                previousLocal == null ? 0 : previousLocal.getPendingGarbageLines());
        holdPreview.setPiece(game.getHoldPiece(), game.getHoldItemId() != null,
                game.getHoldOreCellIndex());
        pveHoldPreview.setPiece(game.getHoldPiece(), game.getHoldItemId() != null,
                game.getHoldOreCellIndex());
        updateNextPreviews(nextPreviews, game);
        updateNextPreviews(pveNextPreviews, game);
    }

    private static void updateNextPreviews(MiniPiecePreview[] previews, GameState game) {
        for (int index = 0; index < previews.length; index++)
            previews[index].setPiece(index < game.getNextPieces().size()
                    ? game.getNextPieces().get(index) : PieceType.EMPTY, false);
    }

    private void updateFeverDisplay(ParticipantState local) {
        gauge.setText(local.isFeverActive() ? String.format("FEVER %.1fs", local.getFeverRemainingMillis() / 1000.0)
                : "FEVER " + local.getFever() + "%");
        feverBar.setValue(local.isFeverActive() ? 100 : local.getFever());
        feverBar.setFill(local.isFeverActive() ? UniversityPixelTheme.MINT : UniversityPixelTheme.GOLD);
        pveFeverLabel.setText(FEVER_TEXT);
        pveFeverPercent.setText(local.isFeverActive() ? "100%" : local.getFever() + "%");
        pveFeverBar.setValue(local.isFeverActive() ? 100 : local.getFever());
        pveFeverBar.setFill(local.isFeverActive() ? new Color(0xA0F777) : new Color(0x93EB70));
    }

    private void updateWarpAndGarbage(ParticipantState local) {
        warp.setText(local.getTimeWarpRemainingMillis() > 0
                ? String.format("시간 왜곡 %.1fs", local.getTimeWarpRemainingMillis() / 1000.0) : " ");
        int incoming = local.getPendingGarbageLines();
        garbage.setPending(incoming, local.getGarbageWaitRemainingMillis());
        pending.setText(incoming == 0 ? "가비지 0" : String.format("가비지 %d · %.1fs", incoming,
                local.getGarbageWaitRemainingMillis() / 1000.0));
        pending.setForeground(incoming == 0 ? UniversityPixelTheme.TEXT_SUB : UniversityPixelTheme.CORAL);
    }

    private void updateItemSlots(BattleState state, ParticipantState local) {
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
        slots[i].setBackground(available ? automatic ? UniversityPixelTheme.MINT
                : UniversityPixelTheme.GOLD : UniversityPixelTheme.PANEL_LIGHT);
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

    private void updateClockAndBanner(BattleState state) {
        clock.setText(String.format("%02d:%02d", state.getElapsedMillis() / 60000,
                state.getElapsedMillis() / 1000 % 60));
        if (System.currentTimeMillis() >= feedbackUntil) {
            status.setForeground(UniversityPixelTheme.TEXT);
            status.setText(state.getStatus() == BattleState.Status.PAUSED ? "일시정지 · P 키로 계속"
                    : online ? ""
                    : "");
            layoutStatusBanner();
        }
    }
    private void onlineEffects(ParticipantState previous, ParticipantState current, Board board, boolean monster) {
        if (previous == null) return;
        int lines = current.getGameState().getLinesCleared() - previous.getGameState().getLinesCleared();
        BoardState before = previous.getGameState().getBoard();
        BoardState after = current.getGameState().getBoard();
        // 구 서버는 출처 ID를 보내지 않는다. 4칸 정착 또는 줄 삭제도 착지로 인정한다.
        if (BoardChanges.latestPlacedOrigin(after) > BoardChanges.latestPlacedOrigin(before) || lines > 0
                || BoardChanges.oldWirePlacement(before, after))
            arena.showPlacement(monster);
        if (lines > 0) {
            board.showLineClear(lines, current.getGameState().getCombo(), false);
            arena.showClear(lines, current.getGameState().getCombo(), false, monster);
            if (!monster) sound(AudioService.Event.LINE_CLEAR);
        }
        if (current.getHp() < previous.getHp()) {
            showHitAtImpact(board);
            (monster ? playerBoard : enemyBoard).showAttack();
            arena.showEffect(monster ? PixelArena.Effect.ATTACK : PixelArena.Effect.MONSTER_ATTACK,
                    previous.getHp() - current.getHp(), monster);
            soundAtImpact(monster ? AudioService.Event.ATTACK : AudioService.Event.HIT);
            setFeedback((monster ? "공격 적중  " : "피격  ")
                    + (previous.getHp() - current.getHp()) + " DAMAGE");
        }
    }
}
