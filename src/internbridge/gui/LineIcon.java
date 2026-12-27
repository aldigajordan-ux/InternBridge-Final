package internbridge.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import javax.swing.Icon;

/**
 * Small pictures made of lines. Icon is an interface of Swing with three
 * methods: how wide, how high, and draw yourself here. Drawn icons need no
 * picture files and stay sharp on every screen.
 */
public class LineIcon implements Icon {
    public enum Shape {
        LOGO, HOME, PERSON, FORM, BOOKMARK, BELL, SEARCH, ARROW, BOX, BOX_CHECKED,
        EYE, SOURCE, CLOCK, BACKUP
    }

    private final Shape shape;
    private final Color color;   // null: the text color of the component
    private final int size;

    public LineIcon(Shape shape, int size, Color color) {
        this.shape = shape;
        this.size = size;
        this.color = color;
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return (shape == Shape.LOGO) ? size * 7 / 10 : size;
    }

    @Override
    public void paintIcon(Component component, Graphics g, int x, int y) {
        Graphics2D pen = RoundPanel.smoothCopy(g);
        pen.translate(x, y);
        // The shapes are planned on a square of 24 (the logo on 40).
        double scale = size / (shape == Shape.LOGO ? 40.0 : 24.0);
        pen.scale(scale, scale);
        pen.setColor(color == null ? component.getForeground() : color);
        pen.setStroke(new BasicStroke(shape == Shape.LOGO ? 3 : 2,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        switch (shape) {
            case LOGO:   // a bridge
                pen.drawLine(2, 24, 38, 24);
                pen.drawLine(6, 24, 6, 8);
                pen.drawLine(34, 24, 34, 8);
                Path2D cable = new Path2D.Double();
                cable.moveTo(6, 9);
                cable.curveTo(13, 21, 27, 21, 34, 9);
                pen.draw(cable);
                pen.drawLine(15, 18, 15, 23);
                pen.drawLine(25, 18, 25, 23);
                break;
            case HOME:
                pen.drawPolyline(new int[] {3, 12, 21}, new int[] {11, 3, 11}, 3);
                pen.drawPolyline(new int[] {5, 5, 19, 19}, new int[] {10, 20, 20, 10}, 4);
                break;
            case PERSON:
                pen.drawOval(8, 3, 8, 8);
                pen.drawArc(4, 14, 16, 14, 0, 180);
                break;
            case FORM:
                pen.drawRect(4, 4, 16, 17);
                pen.drawLine(8, 10, 16, 10);
                pen.drawLine(8, 15, 13, 15);
                break;
            case BOOKMARK:
                pen.drawPolyline(new int[] {6, 6, 18, 18, 12, 6},
                        new int[] {20, 4, 4, 20, 15, 20}, 6);
                break;
            case EYE:   // with a line through it: not shown
                pen.drawOval(3, 7, 18, 10);
                pen.drawOval(10, 10, 4, 4);
                pen.drawLine(5, 20, 19, 4);
                break;
            case SOURCE:   // an arrow into a tray
                pen.drawLine(12, 4, 12, 14);
                pen.drawLine(8, 10, 12, 14);
                pen.drawLine(16, 10, 12, 14);
                pen.drawLine(4, 15, 4, 20);
                pen.drawLine(4, 20, 20, 20);
                pen.drawLine(20, 20, 20, 15);
                break;
            case CLOCK:
                pen.drawOval(3, 3, 18, 18);
                pen.drawLine(12, 7, 12, 12);
                pen.drawLine(12, 12, 16, 14);
                break;
            case BACKUP:   // a box with a lid
                pen.drawRect(3, 4, 18, 5);
                pen.drawRect(5, 9, 14, 11);
                pen.drawLine(10, 13, 14, 13);
                break;
            case BELL:
                Path2D bell = new Path2D.Double();
                bell.moveTo(5, 17);
                bell.curveTo(8, 14, 6, 5, 12, 5);
                bell.curveTo(18, 5, 16, 14, 19, 17);
                bell.closePath();
                pen.draw(bell);
                pen.drawLine(11, 21, 13, 21);
                break;
            case SEARCH:
                pen.drawOval(4, 4, 12, 12);
                pen.drawLine(15, 15, 20, 20);
                break;
            case ARROW:
                pen.drawPolyline(new int[] {6, 12, 18}, new int[] {9, 15, 9}, 3);
                break;
            case BOX:
            case BOX_CHECKED:
                boolean checked = shape == Shape.BOX_CHECKED;
                pen.setColor(checked ? Theme.GREEN : Color.WHITE);
                pen.fillRoundRect(2, 2, 20, 20, 5, 5);
                pen.setColor(checked ? Theme.GREEN : Theme.FIELD_LINE);
                pen.drawRoundRect(2, 2, 20, 20, 5, 5);
                if (checked) {
                    pen.setColor(Color.WHITE);
                    pen.drawPolyline(new int[] {7, 11, 17}, new int[] {12, 16, 8}, 3);
                }
                break;
        }
        pen.dispose();
    }
}
