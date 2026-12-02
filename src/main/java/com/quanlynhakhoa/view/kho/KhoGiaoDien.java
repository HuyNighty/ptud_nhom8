package com.quanlynhakhoa.view.kho;

import com.quanlynhakhoa.view.hethong.AppTheme;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.BorderLayout;

/** Shared heading and tab styling for inventory screens. */
public final class KhoGiaoDien {
    private static final Color TAB_IDLE = new Color(237, 242, 249);

    private KhoGiaoDien() { }

    public static JPanel header(String title, String description) {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setOpaque(false);

        JLabel heading = new JLabel(title, SwingConstants.LEADING);
        heading.putClientProperty("billing.heading", Boolean.TRUE);
        heading.setFont(new Font("SansSerif", Font.BOLD, 23));
        heading.setForeground(AppTheme.PRIMARY);

        JLabel subtitle = new JLabel(description, SwingConstants.LEADING);
        subtitle.setForeground(AppTheme.MUTED);

        panel.add(heading, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.CENTER);
        return panel;
    }

    public static JPanel sectionHeader(String title, String description) {
        JPanel panel = new JPanel(new BorderLayout(0, 3));
        panel.setOpaque(false);

        JLabel heading = new JLabel(title, SwingConstants.LEADING);
        heading.setFont(new Font("SansSerif", Font.BOLD, 18));
        heading.setForeground(AppTheme.PRIMARY);

        JLabel subtitle = new JLabel(description, SwingConstants.LEADING);
        subtitle.setForeground(AppTheme.MUTED);

        panel.add(heading, BorderLayout.NORTH);
        panel.add(subtitle, BorderLayout.CENTER);
        return panel;
    }

    /** Applies a compact, rounded segmented-tab appearance without changing tab order or behavior. */
    public static void styleTabs(JTabbedPane tabs) {
        tabs.setTabPlacement(JTabbedPane.TOP);
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        tabs.setFont(new Font("SansSerif", Font.BOLD, 13));
        tabs.setForeground(AppTheme.PRIMARY);
        tabs.setBackground(AppTheme.BACKGROUND);
        tabs.setOpaque(false);
        tabs.setBorder(BorderFactory.createEmptyBorder());
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected Insets getTabInsets(int tabPlacement, int tabIndex) {
                return new Insets(7, 11, 7, 11);
            }

            @Override
            protected Insets getContentBorderInsets(int tabPlacement) {
                return new Insets(8, 0, 0, 0);
            }

            @Override
            protected void paintTabBackground(Graphics graphics, int tabPlacement, int tabIndex,
                                              int x, int y, int width, int height, boolean selected) {
                Graphics2D g = (Graphics2D) graphics.create();
                try {
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(selected ? AppTheme.PRIMARY : TAB_IDLE);
                    g.fillRoundRect(x + 3, y + 2, Math.max(0, width - 6), Math.max(0, height - 4), 12, 12);
                } finally {
                    g.dispose();
                }
            }

            @Override
            protected void paintTabBorder(Graphics graphics, int tabPlacement, int tabIndex,
                                          int x, int y, int width, int height, boolean selected) {
                // Rounded backgrounds provide the tab boundary; avoid the default raised bevel.
            }

            @Override
            protected void paintText(Graphics graphics, int tabPlacement, Font font,
                                     java.awt.FontMetrics metrics, int tabIndex, String title,
                                     java.awt.Rectangle textRect, boolean selected) {
                graphics.setFont(font);
                graphics.setColor(selected ? Color.WHITE : AppTheme.PRIMARY);
                graphics.drawString(title, textRect.x, textRect.y + metrics.getAscent());
            }

            @Override
            protected void paintContentBorder(Graphics graphics, int tabPlacement, int selectedIndex) {
                // Page panels use the shared soft background and their own table/form borders.
            }
        });
    }
}
