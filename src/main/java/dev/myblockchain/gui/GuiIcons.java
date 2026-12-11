package dev.myblockchain.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * Bộ biểu tượng vector 2D vẽ bằng Graphics2D (anti-aliased) theo phong cách Lucide/Minimalism.
 * Tránh dùng emoji hệ thống để đảm bảo hiển thị sắc nét và đồng nhất trên Linux/macOS/Windows.
 */
final class GuiIcons {

    private GuiIcons() {}

    @FunctionalInterface
    private interface Drawer {
        void draw(Graphics2D g2, int x, int y, int size);
    }

    private static Icon of(int size, Color color, Drawer drawer) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                    g2.setColor(color);
                    g2.setStroke(new BasicStroke(1.65f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    drawer.draw(g2, x, y, size);
                } finally {
                    g2.dispose();
                }
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    static Icon chain(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            float m = s * 0.14f;
            float w = s * 0.44f;
            float h = s * 0.34f;
            g2.draw(new RoundRectangle2D.Float(x + m, y + s * 0.33f, w, h, h, h));
            g2.draw(new RoundRectangle2D.Float(x + s - m - w, y + s * 0.33f, w, h, h, h));
            g2.drawLine(x + Math.round(s * 0.38f), y + s / 2, x + Math.round(s * 0.62f), y + s / 2);
        });
    }

    static Icon wallet(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            g2.draw(new RoundRectangle2D.Float(x + 2, y + 3, s - 4, s - 6, 4, 4));
            g2.drawLine(x + 2, y + 6, x + s - 2, y + 6);
            g2.fillOval(x + s - 7, y + s / 2, 3, 3);
        });
    }

    static Icon copy(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            g2.draw(new RoundRectangle2D.Float(x + 5, y + 5, s - 7, s - 7, 3, 3));
            Path2D back = new Path2D.Float();
            back.moveTo(x + 5, y + s - 5);
            back.lineTo(x + 3, y + s - 5);
            back.lineTo(x + 3, y + 3);
            back.lineTo(x + s - 5, y + 3);
            back.lineTo(x + s - 5, y + 5);
            g2.draw(back);
        });
    }

    static Icon key(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            int r = Math.max(4, s / 3);
            g2.drawOval(x + 2, y + (s - r) / 2, r, r);
            int midY = y + s / 2;
            g2.drawLine(x + 2 + r, midY, x + s - 2, midY);
            g2.drawLine(x + s - 4, midY, x + s - 4, midY + 3);
            g2.drawLine(x + s - 7, midY, x + s - 7, midY + 2);
        });
    }

    static Icon mine(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            // Geometric diamond / block-pick icon
            Path2D p = new Path2D.Float();
            p.moveTo(x + s / 2f, y + 2);
            p.lineTo(x + s - 2, y + s / 2f);
            p.lineTo(x + s / 2f, y + s - 2);
            p.lineTo(x + 2, y + s / 2f);
            p.closePath();
            g2.draw(p);
            g2.fillOval(x + s / 2 - 2, y + s / 2 - 2, 4, 4);
        });
    }

    static Icon send(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            Path2D p = new Path2D.Float();
            p.moveTo(x + 2, y + s / 2f);
            p.lineTo(x + s - 2, y + 2);
            p.lineTo(x + s - 5, y + s - 2);
            p.lineTo(x + s / 2f, y + s / 2f + 1);
            p.closePath();
            g2.draw(p);
        });
    }

    static Icon blocks(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            float cx = x + s / 2f;
            float top = y + 2;
            float bot = y + s - 2;
            float mid = y + s / 2f;
            Path2D hex = new Path2D.Float();
            hex.moveTo(cx, top);
            hex.lineTo(x + s - 2, y + s * 0.30f);
            hex.lineTo(x + s - 2, y + s * 0.70f);
            hex.lineTo(cx, bot);
            hex.lineTo(x + 2, y + s * 0.70f);
            hex.lineTo(x + 2, y + s * 0.30f);
            hex.closePath();
            g2.draw(hex);
            g2.drawLine(Math.round(cx), Math.round(mid), x + s - 2, Math.round(y + s * 0.30f));
            g2.drawLine(Math.round(cx), Math.round(mid), x + 2, Math.round(y + s * 0.30f));
            g2.drawLine(Math.round(cx), Math.round(mid), Math.round(cx), Math.round(bot));
        });
    }

    static Icon mempool(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            g2.drawOval(x + 2, y + 2, s - 4, s - 4);
            g2.drawLine(x + s / 2, y + 5, x + s / 2, y + s / 2);
            g2.drawLine(x + s / 2, y + s / 2, x + s - 5, y + s / 2 + 2);
        });
    }

    static Icon peers(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            int r = 3;
            int topX = x + s / 2;
            int topY = y + 3;
            int leftX = x + 4;
            int leftY = y + s - 4;
            int rightX = x + s - 4;
            int rightY = y + s - 4;
            g2.drawLine(topX, topY + 1, leftX + 1, leftY - 1);
            g2.drawLine(topX, topY + 1, rightX - 1, rightY - 1);
            g2.drawLine(leftX + 2, leftY, rightX - 2, rightY);
            g2.fillOval(topX - r, topY - r + 1, r * 2, r * 2);
            g2.fillOval(leftX - r, leftY - r, r * 2, r * 2);
            g2.fillOval(rightX - r, rightY - r, r * 2, r * 2);
        });
    }

    static Icon terminal(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            g2.draw(new RoundRectangle2D.Float(x + 2, y + 3, s - 4, s - 6, 3, 3));
            Path2D chevron = new Path2D.Float();
            chevron.moveTo(x + 5, y + 6);
            chevron.lineTo(x + 8, y + s / 2f);
            chevron.lineTo(x + 5, y + s - 6);
            g2.draw(chevron);
            g2.drawLine(x + 9, y + s - 6, x + s - 5, y + s - 6);
        });
    }

    static Icon shield(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            Path2D p = new Path2D.Float();
            p.moveTo(x + s / 2f, y + 2);
            p.lineTo(x + s - 3, y + 4.5f);
            p.lineTo(x + s - 3, y + s * 0.56f);
            p.quadTo(x + s - 3, y + s - 3, x + s / 2f, y + s - 2);
            p.quadTo(x + 3, y + s - 3, x + 3, y + s * 0.56f);
            p.lineTo(x + 3, y + 4.5f);
            p.closePath();
            g2.draw(p);
        });
    }

    static Icon plug(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> {
            g2.drawLine(x + s / 2, y + 3, x + s / 2, y + s - 3);
            g2.drawLine(x + 3, y + s / 2, x + s - 3, y + s / 2);
        });
    }

    static Icon dot(int size, Color color) {
        return of(size, color, (g2, x, y, s) -> g2.fillOval(x + 1, y + 1, s - 2, s - 2));
    }

    /**
     * Logo thương hiệu khối lập phương 3D Isometric (Blockchain Node) trên nền squircle
     * chuyển sắc Cam Đất (Claude Terracotta), sắc nét ở mọi độ phân giải.
     */
    static Icon brandLogo(int size) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    paintBrandLogo(g2, x, y, size);
                } finally {
                    g2.dispose();
                }
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    static BufferedImage brandLogoImage(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        try {
            paintBrandLogo(g2, 0, 0, size);
        } finally {
            g2.dispose();
        }
        return img;
    }

    private static void paintBrandLogo(Graphics2D g2, int x, int y, int s) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        float arc = s * 0.28f;
        RoundRectangle2D.Float bg = new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, s - 1f, s - 1f, arc, arc);
        g2.setPaint(new GradientPaint(x, y, new Color(223, 126, 93), x + s, y + s, new Color(176, 79, 49)));
        g2.fill(bg);

        // Inner subtle highlight border
        g2.setColor(new Color(255, 255, 255, 55));
        g2.setStroke(new BasicStroke(1f));
        g2.draw(new RoundRectangle2D.Float(x + 1.2f, y + 1.2f, s - 2.4f, s - 2.4f, arc - 1f, arc - 1f));

        // Isometric 3D Blockchain Cube geometry
        float cx = x + s * 0.50f;
        float cy = y + s * 0.50f;
        float rx = s * 0.26f;
        float ry = s * 0.145f;
        float h = s * 0.27f;

        float topX = cx, topY = cy - h;
        float rightX = cx + rx, rightY = cy - h + ry;
        float leftX = cx - rx, leftY = cy - h + ry;
        float midX = cx, midY = cy - h + 2 * ry;
        float botRightX = cx + rx, botRightY = cy + h - ry;
        float botLeftX = cx - rx, botLeftY = cy + h - ry;
        float botX = cx, botY = cy + h;

        // Top facet (brightest)
        Path2D topFace = new Path2D.Float();
        topFace.moveTo(topX, topY);
        topFace.lineTo(rightX, rightY);
        topFace.lineTo(midX, midY);
        topFace.lineTo(leftX, leftY);
        topFace.closePath();
        g2.setColor(new Color(255, 255, 255, 245));
        g2.fill(topFace);

        // Left facet (medium)
        Path2D leftFace = new Path2D.Float();
        leftFace.moveTo(leftX, leftY);
        leftFace.lineTo(midX, midY);
        leftFace.lineTo(botX, botY);
        leftFace.lineTo(botLeftX, botLeftY);
        leftFace.closePath();
        g2.setColor(new Color(255, 255, 255, 175));
        g2.fill(leftFace);

        // Right facet (shaded)
        Path2D rightFace = new Path2D.Float();
        rightFace.moveTo(rightX, rightY);
        rightFace.lineTo(botRightX, botRightY);
        rightFace.lineTo(botX, botY);
        rightFace.lineTo(midX, midY);
        rightFace.closePath();
        g2.setColor(new Color(255, 255, 255, 105));
        g2.fill(rightFace);

        // Crisp inner wireframe accent
        g2.setColor(new Color(255, 255, 255, 235));
        g2.setStroke(new BasicStroke(Math.max(1.1f, s * 0.032f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new Line2D.Float(leftX, leftY, midX, midY));
        g2.draw(new Line2D.Float(rightX, rightY, midX, midY));
        g2.draw(new Line2D.Float(midX, midY, botX, botY));

        // Central glowing node core
        float dotR = Math.max(1.8f, s * 0.055f);
        g2.setColor(new Color(201, 100, 66));
        g2.fill(new Ellipse2D.Float(midX - dotR, midY - dotR, dotR * 2, dotR * 2));
        g2.setColor(Color.WHITE);
        g2.draw(new Ellipse2D.Float(midX - dotR, midY - dotR, dotR * 2, dotR * 2));
    }

    /**
     * Component logo khối lập phương 3D có hiệu ứng chuyển động mượt:
     * - Bình thường: bồng bềnh nhẹ nhàng theo sóng sin + lõi nút phát sáng nhịp thở + nghiêng nhẹ khi rê chuột.
     * - Khi đang đào khối (PoW): khối xoay 3D quanh trục đứng liên tục kèm hiệu ứng phát sáng mạnh hơn.
     */
    static final class AnimatedBrandLogo extends JComponent {
        private final int size;
        private final Timer animTimer;
        private double phase = 0.0;
        private double spinAngle = 0.0;
        private boolean mining = false;
        private boolean hovered = false;

        AnimatedBrandLogo(int size) {
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
            setOpaque(false);

            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; }
                @Override public void mouseExited(MouseEvent e) { hovered = false; }
            });

            animTimer = new Timer(33, e -> {
                phase += mining ? 0.16 : 0.075;
                if (mining) {
                    spinAngle += 0.085;
                } else if (hovered) {
                    spinAngle += 0.04;
                } else {
                    // Gently ease back to classic isometric angle (0 mod PI/2)
                    double target = Math.round(spinAngle / (Math.PI / 2.0)) * (Math.PI / 2.0);
                    spinAngle += (target - spinAngle) * 0.12;
                }
                repaint();
            });
            animTimer.start();
        }

        void setMining(boolean mining) {
            this.mining = mining;
        }

        void stop() {
            animTimer.stop();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

                int s = size;
                float arc = s * 0.28f;
                RoundRectangle2D.Float bg = new RoundRectangle2D.Float(0.5f, 0.5f, s - 1f, s - 1f, arc, arc);
                Color topCol = mining ? new Color(235, 134, 96) : new Color(223, 126, 93);
                Color botCol = mining ? new Color(168, 70, 40) : new Color(176, 79, 49);
                g2.setPaint(new GradientPaint(0, 0, topCol, s, s, botCol));
                g2.fill(bg);

                // Subtle inner rim
                g2.setColor(new Color(255, 255, 255, hovered || mining ? 95 : 55));
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(1.2f, 1.2f, s - 2.4f, s - 2.4f, arc - 1f, arc - 1f));

                // Smooth vertical float + subtle pulse
                double bobY = Math.sin(phase) * (mining ? 1.9 : 1.35);
                double cx = s * 0.50;
                double cy = s * 0.50 + bobY;

                // Soft shadow under floating cube
                float shadowW = (float) (s * (0.36 - bobY * 0.02));
                float shadowH = s * 0.09f;
                g2.setColor(new Color(90, 32, 16, 55));
                g2.fill(new Ellipse2D.Float((float) (cx - shadowW / 2f), s * 0.78f, shadowW, shadowH));

                // 3D rotated cube vertices around Y-axis, tilted at isometric pitch
                double half = s * 0.205;
                double yaw = Math.PI / 4.0 + spinAngle;
                double pitch = Math.toRadians(35.264);
                double cosY = Math.cos(yaw), sinY = Math.sin(yaw);
                double cosP = Math.cos(pitch), sinP = Math.sin(pitch);

                double[][] raw = {
                    {-half, -half, -half}, { half, -half, -half}, { half, -half,  half}, {-half, -half,  half}, // top 0..3
                    {-half,  half, -half}, { half,  half, -half}, { half,  half,  half}, {-half,  half,  half}  // bot 4..7
                };
                double[][] proj = new double[8][3]; // x, y, depth(z)
                for (int i = 0; i < 8; i++) {
                    double vx = raw[i][0], vy = raw[i][1], vz = raw[i][2];
                    double x1 = vx * cosY - vz * sinY;
                    double z1 = vx * sinY + vz * cosY;
                    double y2 = vy * cosP + z1 * sinP;
                    double z2 = -vy * sinP + z1 * cosP;
                    proj[i][0] = cx + x1;
                    proj[i][1] = cy + y2;
                    proj[i][2] = z2;
                }

                // 6 faces of the cube (consistent outward-facing winding: cross > 0 is visible)
                int[][] faces = {
                    {0, 1, 2, 3}, // top
                    {4, 7, 6, 5}, // bottom
                    {0, 3, 7, 4}, // left
                    {2, 1, 5, 6}, // right
                    {3, 2, 6, 7}, // front
                    {1, 0, 4, 5}  // back
                };
                // Draw only front-facing faces (back-face culling by 2D signed area)
                for (int f = 0; f < faces.length; f++) {
                    int[] idx = faces[f];
                    double ax = proj[idx[1]][0] - proj[idx[0]][0];
                    double ay = proj[idx[1]][1] - proj[idx[0]][1];
                    double bx = proj[idx[2]][0] - proj[idx[0]][0];
                    double by = proj[idx[2]][1] - proj[idx[0]][1];
                    double cross = ax * by - ay * bx;
                    if (cross <= 0) {
                        continue; // back-facing
                    }
                    Path2D poly = new Path2D.Double();
                    poly.moveTo(proj[idx[0]][0], proj[idx[0]][1]);
                    for (int k = 1; k < 4; k++) {
                        poly.lineTo(proj[idx[k]][0], proj[idx[k]][1]);
                    }
                    poly.closePath();

                    // Compute smooth shading based on face orientation
                    int alpha;
                    if (f == 0) {
                        alpha = 245; // top face brightest
                    } else {
                        double centerX = (proj[idx[0]][0] + proj[idx[1]][0] + proj[idx[2]][0] + proj[idx[3]][0]) / 4.0;
                        alpha = centerX < cx ? 180 : 112;
                    }
                    g2.setColor(new Color(255, 255, 255, alpha));
                    g2.fill(poly);

                    g2.setColor(new Color(255, 255, 255, 230));
                    g2.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.draw(poly);
                }

                // Breathing glowing core node at cube center
                double pulse = 0.5 + 0.5 * Math.sin(phase * 1.4);
                float haloR = (float) (s * (0.095 + pulse * 0.04));
                g2.setColor(new Color(255, 255, 255, (int) (45 + pulse * 70)));
                g2.fill(new Ellipse2D.Float((float) (cx - haloR), (float) (cy - haloR), haloR * 2, haloR * 2));

                float dotR = Math.max(1.8f, s * 0.052f);
                g2.setColor(new Color(201, 100, 66));
                g2.fill(new Ellipse2D.Float((float) (cx - dotR), (float) (cy - dotR), dotR * 2, dotR * 2));
                g2.setColor(Color.WHITE);
                g2.draw(new Ellipse2D.Float((float) (cx - dotR), (float) (cy - dotR), dotR * 2, dotR * 2));
            } finally {
                g2.dispose();
            }
        }
    }
}
