package internbridge.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.ComboPopup;

/**
 * One filter: a name and a list to choose from. The first choice means
 * "no filter" and is given back as null.
 */
public class ChoiceBox extends JPanel {
    private static final int LIST_WIDTH = 340;   // long names must be readable

    private final JComboBox<String> box = new JComboBox<>();
    private final String any;
    private ActionListener listener;
    private List<String> shown = new ArrayList<>();

    public ChoiceBox(String name, String any) {
        super(new BorderLayout(0, 5));
        this.any = any;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        box.addItem(any);
        box.setUI(new Look());
        box.setRenderer(new Line());
        box.setFont(Theme.font(15, false));
        box.setBackground(Color.WHITE);
        box.setForeground(Theme.INK);
        box.setBorder(null);
        box.setMaximumRowCount(12);
        box.setPrototypeDisplayValue("Any country");   // the width of the closed box

        RoundPanel frame = new RoundPanel(new BorderLayout(), Color.WHITE, Theme.FIELD_LINE);
        Theme.space(frame, 2, 10, 2, 4);
        frame.setPreferredSize(new Dimension(180, 42));
        frame.add(box);
        JLabel label = Theme.label(name, 14, true, Theme.INK);
        label.setLabelFor(box);
        add(label, BorderLayout.NORTH);
        add(frame, BorderLayout.CENTER);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    /** Called after every choice of a person. */
    public void setListener(ActionListener listener) {
        this.listener = listener;
        box.addActionListener(listener);
    }

    /** null for the first line. */
    public String getChoice() {
        return (box.getSelectedIndex() <= 0) ? null : (String) box.getSelectedItem();
    }

    /** 0 for the first line, 1 for the next one, and so on. */
    public int getIndex() {
        return box.getSelectedIndex();
    }

    public void choose(String text) {
        box.setSelectedItem(text == null ? any : text);
    }

    /** New lines, for example after collecting. The choice stays. */
    public void setChoices(List<String> choices) {
        if (choices.equals(shown)) {
            return;   // the list may be open, so do not touch it
        }
        shown = new ArrayList<>(choices);
        String chosen = getChoice();
        box.removeActionListener(listener);   // this is not a choice of a person
        box.removeAllItems();
        box.addItem(any);
        for (String each : choices) {
            box.addItem(each);
        }
        if (chosen != null && !choices.contains(chosen)) {
            box.addItem(chosen);   // no listing any more, but still the filter
        }
        choose(chosen);
        box.addActionListener(listener);
    }

    public void reset() {
        box.removeActionListener(listener);
        box.setSelectedIndex(0);
        box.addActionListener(listener);
    }

    // ---------- What it looks like ----------

    /** Draws one line. Names from the internet are never read as HTML. */
    private static class Line extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                int index, boolean selected, boolean focused) {
            putClientProperty("html.disable", true);
            super.getListCellRendererComponent(list, value, index, selected, focused);
            String text = String.valueOf(value);
            setFont(Theme.fontFor(text, 15, false));
            setForeground(Theme.INK);
            setBackground(selected && index >= 0 ? Theme.PALE_GREEN : Color.WHITE);
            boolean inList = index >= 0;   // or in the closed box
            Theme.space(this, inList ? 7 : 0, inList ? 12 : 4, inList ? 7 : 0, 6);
            return this;
        }
    }

    /** The Swing class does the work. We change the arrow and the list. */
    private static class Look extends BasicComboBoxUI {
        @Override
        protected JButton createArrowButton() {
            JButton arrow = new JButton(new LineIcon(LineIcon.Shape.ARROW, 18, Theme.GREY));
            arrow.setBorder(null);
            arrow.setContentAreaFilled(false);
            arrow.setFocusable(false);
            return arrow;
        }

        @Override
        public void paintCurrentValueBackground(Graphics g, Rectangle place,
                boolean focused) {
            g.setColor(focused ? Theme.PALE_GREEN : Color.WHITE);
            g.fillRect(place.x, place.y, place.width, place.height);
        }

        @Override
        protected ComboPopup createPopup() {
            return new WideList(comboBox);
        }
    }

    private static class WideList extends BasicComboPopup {
        WideList(JComboBox<Object> box) {
            super(box);
            list.setSelectionBackground(Theme.PALE_GREEN);   // also for the closed box
            list.setSelectionForeground(Theme.INK);
            setBorder(BorderFactory.createLineBorder(Theme.FIELD_LINE));
        }

        @Override
        protected Rectangle computePopupBounds(int x, int y, int width, int height) {
            int needed = Math.min(LIST_WIDTH, list.getPreferredSize().width + 24);
            return super.computePopupBounds(x, y, Math.max(width, needed), height);
        }

        @Override
        protected JScrollPane createScroller() {
            JScrollPane scroller = super.createScroller();
            scroller.getVerticalScrollBar().setUI(new ThinScrollBar(Color.WHITE));
            scroller.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));
            return scroller;
        }
    }
}
