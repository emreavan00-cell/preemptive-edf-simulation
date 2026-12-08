package chickenfarm;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.util.Arrays;

/**
 * Custom {@link JPanel} using pure Java2D ({@link Graphics2D}) to render the
 * 90-second multi-line Time vs. Saturation Percentage chart for all 10 chickens.
 *
 * <p>Features:
 * <ul>
 *   <li>X-axis: 0 to 90 seconds</li>
 *   <li>Y-axis: -100% (Starvation Death) to +100% (Fullness) with clear 0% reference line</li>
 *   <li>10 distinct high-contrast colors with interactive legend and hover inspection</li>
 * </ul>
 */
public class SaturationChartPanel extends JPanel {

    private static final Color[] CHICKEN_COLORS = {
            new Color(0x1F, 0x77, 0xB4), // Tavuk 0 - Deep Blue
            new Color(0xD6, 0x27, 0x28), // Tavuk 1 - Crimson Red
            new Color(0x2C, 0xA0, 0x2C), // Tavuk 2 - Forest Green
            new Color(0xFF, 0x7F, 0x0E), // Tavuk 3 - Vivid Orange
            new Color(0x94, 0x67, 0xBD), // Tavuk 4 - Royal Purple
            new Color(0x00, 0x9E, 0xA8), // Tavuk 5 - Teal Cyan
            new Color(0xE3, 0x3C, 0x99), // Tavuk 6 - Magenta Pink
            new Color(0x8C, 0x56, 0x4B), // Tavuk 7 - Warm Brown
            new Color(0xB5, 0x9B, 0x00), // Tavuk 8 - Olive Gold
            new Color(0x1E, 0x29, 0x3B)  // Tavuk 9 - Dark Slate
    };

    private final double[][] saturationData;
    private final int[] deathTimes;
    private final Chicken.Spec[] specs;
    private final int maxTick;
    private final boolean[] visibleSeries = new boolean[SimulationLogger.CHICKEN_COUNT];
    private final ChartCanvas canvas;

    public SaturationChartPanel(
            String datasetTitle,
            Chicken.Spec[] specs,
            double[][] saturationData,
            int[] deathTimes,
            int maxTick,
            int totalPreemptions,
            int totalMealsCompleted
    ) {
        this.specs = specs;
        this.saturationData = saturationData;
        this.deathTimes = deathTimes;
        this.maxTick = Math.max(0, Math.min(maxTick, SimulationLogger.SIMULATION_DURATION_SECONDS));
        Arrays.fill(visibleSeries, true);

        setLayout(new BorderLayout(12, 10));
        setBackground(new Color(0xF8, 0xFA, 0xFC));
        setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        int deadCount = 0;
        for (int dt : deathTimes) {
            if (dt >= 0) {
                deadCount++;
            }
        }
        int aliveCount = SimulationLogger.CHICKEN_COUNT - deadCount;

        // Header Panel
        JPanel headerPanel = new JPanel(new BorderLayout(8, 4));
        headerPanel.setOpaque(false);

        JLabel titleLabel = new JLabel(
                "Zaman - Doygunluk Grafiği (0 - " + this.maxTick + " sn)  |  " + datasetTitle);
        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 17));
        titleLabel.setForeground(new Color(0x0F, 0x17, 0x2A));

        JLabel summaryLabel = new JLabel(String.format(
                "Hayatta: %d   •   Ölü: %d   •   Toplam Preemption: %d   •   Tamamlanan Öğün: %d   (Grafik üzerinde gezinerek saniye bazlı değerleri inceleyebilirsiniz)",
                aliveCount, deadCount, totalPreemptions, totalMealsCompleted));
        summaryLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        summaryLabel.setForeground(new Color(0x47, 0x55, 0x69));

        headerPanel.add(titleLabel, BorderLayout.NORTH);
        headerPanel.add(summaryLabel, BorderLayout.SOUTH);
        add(headerPanel, BorderLayout.NORTH);

        // Center Graphics2D Canvas
        canvas = new ChartCanvas();
        add(canvas, BorderLayout.CENTER);

        // Right Legend Panel with visibility toggles
        add(buildLegendPanel(), BorderLayout.EAST);
    }

    private JPanel buildLegendPanel() {
        JPanel legendContainer = new JPanel(new BorderLayout(0, 8));
        legendContainer.setBackground(Color.WHITE);
        legendContainer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xE1), 1),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        legendContainer.setPreferredSize(new Dimension(235, 500));

        JLabel legendTitle = new JLabel("Tavuklar (Göster / Gizle)", SwingConstants.LEFT);
        legendTitle.setFont(new Font("Segoe UI", Font.BOLD, 13));
        legendTitle.setForeground(new Color(0x0F, 0x17, 0x2A));
        legendContainer.add(legendTitle, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBackground(Color.WHITE);

        JCheckBox[] checkBoxes = new JCheckBox[SimulationLogger.CHICKEN_COUNT];

        for (int i = 0; i < SimulationLogger.CHICKEN_COUNT; i++) {
            final int idx = i;
            JPanel row = new JPanel(new BorderLayout(6, 0));
            row.setBackground(Color.WHITE);
            row.setMaximumSize(new Dimension(220, 40));

            JPanel swatch = new JPanel();
            swatch.setBackground(CHICKEN_COLORS[i]);
            swatch.setPreferredSize(new Dimension(14, 14));
            swatch.setMinimumSize(new Dimension(14, 14));
            swatch.setMaximumSize(new Dimension(14, 14));
            JPanel swatchWrap = new JPanel(new BorderLayout());
            swatchWrap.setBackground(Color.WHITE);
            swatchWrap.setBorder(BorderFactory.createEmptyBorder(9, 0, 9, 0));
            swatchWrap.add(swatch, BorderLayout.CENTER);

            String statusText = deathTimes[i] >= 0
                    ? String.format("ÖLÜ (t=%ds)", deathTimes[i])
                    : "Hayatta";
            String labelHtml = String.format(
                    "<html><b>Tavuk %d</b> <span style='color:#64748B;font-size:10px;'>(C=%d,T=%d,S=%d)</span><br/>"
                            + "<span style='color:%s;font-size:10px;'>%s</span></html>",
                    i, specs[i].eatDuration(), specs[i].fullDuration(), specs[i].starvationThreshold(),
                    deathTimes[i] >= 0 ? "#B91C1C" : "#15803D", statusText
            );

            JCheckBox cb = new JCheckBox(labelHtml, true);
            cb.setBackground(Color.WHITE);
            cb.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            cb.setFocusPainted(false);
            cb.addActionListener(e -> {
                visibleSeries[idx] = cb.isSelected();
                canvas.repaint();
            });
            checkBoxes[i] = cb;

            row.add(swatchWrap, BorderLayout.WEST);
            row.add(cb, BorderLayout.CENTER);
            listPanel.add(row);
            listPanel.add(Box.createVerticalStrut(2));
        }

        legendContainer.add(listPanel, BorderLayout.CENTER);

        // Quick Select All / Clear All buttons
        JPanel buttonRow = new JPanel(new BorderLayout(6, 0));
        buttonRow.setBackground(Color.WHITE);

        JButton showAllBtn = new JButton("Tümü");
        showAllBtn.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        showAllBtn.setFocusPainted(false);
        showAllBtn.addActionListener(e -> {
            for (int i = 0; i < SimulationLogger.CHICKEN_COUNT; i++) {
                visibleSeries[i] = true;
                checkBoxes[i].setSelected(true);
            }
            canvas.repaint();
        });

        JButton hideAllBtn = new JButton("Temizle");
        hideAllBtn.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        hideAllBtn.setFocusPainted(false);
        hideAllBtn.addActionListener(e -> {
            for (int i = 0; i < SimulationLogger.CHICKEN_COUNT; i++) {
                visibleSeries[i] = false;
                checkBoxes[i].setSelected(false);
            }
            canvas.repaint();
        });

        buttonRow.add(showAllBtn, BorderLayout.WEST);
        buttonRow.add(hideAllBtn, BorderLayout.EAST);
        legendContainer.add(buttonRow, BorderLayout.SOUTH);

        return legendContainer;
    }

    /**
     * Inner Graphics2D canvas rendering axes, grid, reference lines, 10 polylines,
     * death markers, and interactive hover crosshair.
     */
    private class ChartCanvas extends JPanel {

        private static final int PAD_LEFT = 72;
        private static final int PAD_RIGHT = 28;
        private static final int PAD_TOP = 24;
        private static final int PAD_BOTTOM = 54;

        private int hoveredTick = -1;
        private Point hoverPoint = null;

        ChartCanvas() {
            setBackground(Color.WHITE);
            setPreferredSize(new Dimension(880, 520));
            setBorder(BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xE1), 1));

            addMouseMotionListener(new MouseMotionAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    updateHover(e.getPoint());
                }
            });
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseExited(MouseEvent e) {
                    hoveredTick = -1;
                    hoverPoint = null;
                    repaint();
                }
            });
        }

        private void updateHover(Point p) {
            int plotWidth = getWidth() - PAD_LEFT - PAD_RIGHT;
            int plotHeight = getHeight() - PAD_TOP - PAD_BOTTOM;
            if (plotWidth <= 0 || plotHeight <= 0) {
                return;
            }
            if (p.x >= PAD_LEFT && p.x <= PAD_LEFT + plotWidth
                    && p.y >= PAD_TOP && p.y <= PAD_TOP + plotHeight) {
                double fraction = (p.x - PAD_LEFT) / (double) plotWidth;
                int tick = (int) Math.round(fraction * SimulationLogger.SIMULATION_DURATION_SECONDS);
                tick = Math.max(0, Math.min(maxTick, tick));
                hoveredTick = tick;
                hoverPoint = p;
            } else {
                hoveredTick = -1;
                hoverPoint = null;
            }
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

                int width = getWidth();
                int height = getHeight();
                int plotW = Math.max(10, width - PAD_LEFT - PAD_RIGHT);
                int plotH = Math.max(10, height - PAD_TOP - PAD_BOTTOM);

                double yZero = mapY(0.0, plotH);

                // Subtle zone shading: Full/Eating (+0..+100%) vs Hungry/Starving (-100..0%)
                g2.setColor(new Color(0xF0, 0xFD, 0xF4));
                g2.fillRect(PAD_LEFT, PAD_TOP, plotW, (int) Math.round(yZero - PAD_TOP));
                g2.setColor(new Color(0xFE, 0xF2, 0xF2));
                g2.fillRect(PAD_LEFT, (int) Math.round(yZero), plotW, (int) Math.round(PAD_TOP + plotH - yZero));

                // Grid lines & labels
                drawGridAndAxes(g2, plotW, plotH, yZero);

                // Draw all 10 chicken saturation polylines
                drawSeriesLines(g2, plotW, plotH);

                // Draw hover crosshair and tooltip
                if (hoveredTick >= 0 && hoverPoint != null) {
                    drawHoverOverlay(g2, plotW, plotH);
                }
            } finally {
                g2.dispose();
            }
        }

        private void drawGridAndAxes(Graphics2D g2, int plotW, int plotH, double yZero) {
            Font tickFont = new Font("Segoe UI", Font.PLAIN, 11);
            Font axisTitleFont = new Font("Segoe UI", Font.BOLD, 12);
            g2.setFont(tickFont);
            FontMetrics fm = g2.getFontMetrics();

            Stroke thinGrid = new BasicStroke(1.0f);
            Stroke dashedRef = new BasicStroke(
                    1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10.0f, new float[]{6.0f, 4.0f}, 0.0f);

            // Horizontal Y grid lines (-100% to +100% step 20%)
            for (int pct = -100; pct <= 100; pct += 20) {
                int y = (int) Math.round(mapY(pct, plotH));
                if (pct == 0) {
                    g2.setStroke(new BasicStroke(2.0f));
                    g2.setColor(new Color(0x33, 0x41, 0x55));
                    g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);
                } else if (pct == -100) {
                    g2.setStroke(dashedRef);
                    g2.setColor(new Color(0xDC, 0x26, 0x26, 170));
                    g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);
                } else if (pct == 100) {
                    g2.setStroke(dashedRef);
                    g2.setColor(new Color(0x16, 0xA3, 0x4A, 150));
                    g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);
                } else {
                    g2.setStroke(thinGrid);
                    g2.setColor(new Color(0xE2, 0xE8, 0xF0));
                    g2.drawLine(PAD_LEFT, y, PAD_LEFT + plotW, y);
                }

                String label = (pct > 0 ? "+" : "") + pct + "%";
                g2.setColor(pct == 0 ? new Color(0x0F, 0x17, 0x2A) : new Color(0x47, 0x55, 0x69));
                int labelW = fm.stringWidth(label);
                g2.drawString(label, PAD_LEFT - labelW - 10, y + fm.getAscent() / 2 - 1);
            }

            // Vertical X grid lines (0s to 90s step 5s, major labels every 10s)
            for (int sec = 0; sec <= SimulationLogger.SIMULATION_DURATION_SECONDS; sec += 5) {
                int x = (int) Math.round(mapX(sec, plotW));
                boolean major = (sec % 10 == 0);
                g2.setStroke(thinGrid);
                g2.setColor(major ? new Color(0xCB, 0xD5, 0xE1) : new Color(0xE2, 0xE8, 0xF0, 140));
                g2.drawLine(x, PAD_TOP, x, PAD_TOP + plotH);

                if (major) {
                    String secLabel = sec + "s";
                    g2.setColor(new Color(0x47, 0x55, 0x69));
                    int lw = fm.stringWidth(secLabel);
                    g2.drawString(secLabel, x - lw / 2, PAD_TOP + plotH + 18);
                }
            }

            // Plot border
            g2.setStroke(new BasicStroke(1.2f));
            g2.setColor(new Color(0x94, 0xA3, 0xB8));
            g2.drawRect(PAD_LEFT, PAD_TOP, plotW, plotH);

            // Reference annotations inside chart
            g2.setFont(new Font("Segoe UI", Font.ITALIC, 10));
            g2.setColor(new Color(0x15, 0x80, 0x3D));
            g2.drawString("Tam Tokluk (+100%)", PAD_LEFT + 8, PAD_TOP + 13);

            g2.setColor(new Color(0x33, 0x41, 0x55));
            g2.drawString("Açlık Başlangıcı (0%)", PAD_LEFT + 8, (int) Math.round(yZero) - 5);

            g2.setColor(new Color(0xB9, 0x1C, 0x1C));
            g2.drawString("Açlıktan Ölüm (-100%)", PAD_LEFT + 8, PAD_TOP + plotH - 6);

            // X-axis title
            g2.setFont(axisTitleFont);
            g2.setColor(new Color(0x0F, 0x17, 0x2A));
            String xTitle = "Zaman (saniye)";
            int xTitleW = g2.getFontMetrics().stringWidth(xTitle);
            g2.drawString(xTitle, PAD_LEFT + (plotW - xTitleW) / 2, PAD_TOP + plotH + 40);

            // Y-axis title (rotated 90 deg counter-clockwise)
            String yTitle = "Doygunluk Yüzdesi (%)";
            AffineTransform oldTx = g2.getTransform();
            g2.rotate(-Math.PI / 2.0);
            int yTitleW = g2.getFontMetrics().stringWidth(yTitle);
            g2.drawString(yTitle, -(PAD_TOP + (plotH + yTitleW) / 2), 20);
            g2.setTransform(oldTx);
        }

        private void drawSeriesLines(Graphics2D g2, int plotW, int plotH) {
            Stroke lineStroke = new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
            Stroke markerStroke = new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

            for (int c = 0; c < SimulationLogger.CHICKEN_COUNT; c++) {
                if (!visibleSeries[c]) {
                    continue;
                }

                g2.setColor(CHICKEN_COLORS[c]);
                g2.setStroke(lineStroke);

                Path2D.Double path = new Path2D.Double();
                for (int t = 0; t <= maxTick; t++) {
                    double x = mapX(t, plotW);
                    double y = mapY(saturationData[c][t], plotH);
                    if (t == 0) {
                        path.moveTo(x, y);
                    } else {
                        path.lineTo(x, y);
                    }
                }
                g2.draw(path);

                // Highlight exact death point with an 'X' marker if chicken died
                int dt = deathTimes[c];
                if (dt >= 0 && dt <= maxTick) {
                    double dx = mapX(dt, plotW);
                    double dy = mapY(-100.0, plotH);
                    g2.setStroke(markerStroke);
                    g2.drawLine((int) dx - 5, (int) dy - 5, (int) dx + 5, (int) dy + 5);
                    g2.drawLine((int) dx - 5, (int) dy + 5, (int) dx + 5, (int) dy - 5);
                }
            }
        }

        private void drawHoverOverlay(Graphics2D g2, int plotW, int plotH) {
            int x = (int) Math.round(mapX(hoveredTick, plotW));

            // Vertical crosshair
            g2.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10.0f, new float[]{4.0f, 4.0f}, 0.0f));
            g2.setColor(new Color(0x47, 0x55, 0x69, 180));
            g2.drawLine(x, PAD_TOP, x, PAD_TOP + plotH);

            // Dots at hovered tick for visible series
            int visibleCount = 0;
            for (int c = 0; c < SimulationLogger.CHICKEN_COUNT; c++) {
                if (!visibleSeries[c]) {
                    continue;
                }
                visibleCount++;
                double y = mapY(saturationData[c][hoveredTick], plotH);
                g2.setColor(Color.WHITE);
                g2.fillOval(x - 5, (int) Math.round(y) - 5, 10, 10);
                g2.setColor(CHICKEN_COLORS[c]);
                g2.fillOval(x - 3, (int) Math.round(y) - 3, 6, 6);
            }

            if (visibleCount == 0) {
                return;
            }

            // Tooltip box
            Font headerFont = new Font("Segoe UI", Font.BOLD, 11);
            Font rowFont = new Font("Segoe UI", Font.PLAIN, 11);
            int boxW = 152;
            int rowH = 16;
            int boxH = 26 + visibleCount * rowH + 6;

            int boxX = x + 14;
            if (boxX + boxW > PAD_LEFT + plotW) {
                boxX = x - boxW - 14;
            }
            int boxY = Math.max(PAD_TOP + 8, Math.min(hoverPoint.y - boxH / 2, PAD_TOP + plotH - boxH - 8));

            g2.setColor(new Color(255, 255, 255, 240));
            g2.fillRoundRect(boxX, boxY, boxW, boxH, 8, 8);
            g2.setStroke(new BasicStroke(1.0f));
            g2.setColor(new Color(0x94, 0xA3, 0xB8));
            g2.drawRoundRect(boxX, boxY, boxW, boxH, 8, 8);

            g2.setFont(headerFont);
            g2.setColor(new Color(0x0F, 0x17, 0x2A));
            g2.drawString("Zaman: t = " + hoveredTick + "s", boxX + 10, boxY + 17);

            g2.setFont(rowFont);
            int cy = boxY + 34;
            for (int c = 0; c < SimulationLogger.CHICKEN_COUNT; c++) {
                if (!visibleSeries[c]) {
                    continue;
                }
                g2.setColor(CHICKEN_COLORS[c]);
                g2.fillOval(boxX + 10, cy - 8, 8, 8);

                g2.setColor(new Color(0x1E, 0x29, 0x3B));
                double val = saturationData[c][hoveredTick];
                String suffix = (deathTimes[c] >= 0 && hoveredTick >= deathTimes[c]) ? " (ÖLÜ)" : "";
                g2.drawString(String.format("Tavuk %d: %+.1f%%%s", c, val, suffix), boxX + 24, cy);
                cy += rowH;
            }
        }

        private double mapX(int second, int plotW) {
            return PAD_LEFT + (second / (double) SimulationLogger.SIMULATION_DURATION_SECONDS) * plotW;
        }

        private double mapY(double saturationPercent, int plotH) {
            double clamped = Math.max(-100.0, Math.min(100.0, saturationPercent));
            double normalized = (100.0 - clamped) / 200.0; // +100% -> 0.0 (top), -100% -> 1.0 (bottom)
            return PAD_TOP + normalized * plotH;
        }
    }
}
