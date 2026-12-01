package kr.ac.jbnu.se.tetris.ui.seongeun.components;

import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.event.HierarchyEvent;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.Timer;

/** 메뉴 화면 공통 배경. 캠퍼스 풍경을 밝은 콘크리트 면 아래에 은은하게 남긴다. */
public class ScenePanel extends JPanel {
    // Child panels also paint time-based effects (for example result confetti).
    private final Timer timer = new Timer(50, event -> repaint());

    public ScenePanel() { this(null); }

    public ScenePanel(LayoutManager layout) {
        super(layout == null ? new FlowLayout() : layout);
        setBackground(UniversityPixelTheme.BG);
        timer.setCoalesce(true);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) timer.start(); else timer.stop();
            }
        });
    }

    @Override public void removeNotify() { timer.stop(); super.removeNotify(); }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try { paintBackdrop(g, getWidth(), getHeight()); }
        finally { g.dispose(); }
    }

    public static void paintBackdrop(Graphics2D g, int w, int h) {
        g.setColor(new Color(0xA9E0F9));
        g.fillRect(0, 0, w, h);
        BufferedImage scene = CampusArt.image("/ui/campus-rpg/reference-scene.jpg");
        if (scene != null && w > 0 && h > 0) {
            double scale = Math.max(w / (double) scene.getWidth(), h / (double) scene.getHeight());
            int dw = (int) Math.ceil(scene.getWidth() * scale);
            int dh = (int) Math.ceil(scene.getHeight() * scale);
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(scene, (w - dw) / 2, (h - dh) / 2, dw, dh, null);
        }
        g.setColor(new Color(252, 250, 241, 36));
        g.fillRect(0,0,w,h);
    }

}
