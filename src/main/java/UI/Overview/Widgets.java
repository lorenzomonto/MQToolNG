package UI.Overview;

import MQApi.Overview.HealthCheck.Severity;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.UIManager;

/**
 * Small building blocks of the queue manager page and properties dialog.
 * Colors are read from the current theme when painted or when the theme changes.
 */
public class Widgets {

    public static final Color GREEN = new Color(0x22A06B);
    public static final Color ORANGE = new Color(0xE8833A);
    public static final Color RED = new Color(0xE5484D);
    public static final Color BLUE = new Color(0x2F6FED);
    public static final Color PURPLE = new Color(0x8250DF);
    public static final Color TEAL = new Color(0x0F9488);

    /** From here a queue is shown as nearly full in the lists. */
    public static final int NEARLY_FULL_PERCENT = 80;

    public static Color SeverityColor(Severity severity) {
        switch (severity) {
            case PROBLEM:
                return RED;
            case WARNING:
                return ORANGE;
            case NOTE:
                return BLUE;
            default:
                return GREEN;
        }
    }

    /** Rounded card with a thin border, on the table background (white in light themes). */
    public static class Card extends JPanel {
        public Card() {
            super(new BorderLayout(0, 10));
        }

        @Override
        public void updateUI() {
            super.updateUI();
            putClientProperty(FlatClientProperties.STYLE, "arc: 10; background: $Table.background");
            Color line = UIManager.getColor("App.line");
            setBorder(new FlatLineBorder(new Insets(14, 16, 14, 16), line != null ? line : Color.LIGHT_GRAY, 1, 10));
        }
    }

    public static Card Card(String title) {
        Card card = new Card();
        if (title != null) {
            JLabel heading = new JLabel(title);
            heading.putClientProperty(FlatClientProperties.STYLE, "font: bold");
            card.add(heading, BorderLayout.NORTH);
        }
        return card;
    }

    public static JLabel Muted(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
        return label;
    }

    public static JLabel Styled(String text, String style) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE, style);
        return label;
    }

    /** Filled circle used as status indicator. */
    public static class Dot implements Icon {
        private final Color color;
        private final int size;

        public Dot(Color color) {
            this(color, 8);
        }

        public Dot(Color color, int size) {
            this.color = color;
            this.size = size;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillOval(x, y, size, size);
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return size;
        }

        @Override
        public int getIconHeight() {
            return size;
        }
    }

    /** The color with the given alpha (0-255): a light tint over any background, light or dark. */
    public static Color Tint(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /** Text color for a status color: darker on light themes, lighter on dark ones, so it stays readable. */
    public static Color Ink(Color color) {
        if (FlatLaf.isLafDark()) {
            return color.equals(RED) ? new Color(0xFF8A8D) : color.equals(GREEN) ? new Color(0x5FD3A0) : color.equals(ORANGE) ? new Color(0xF5A76C) : color.brighter();
        }
        return color.equals(RED) ? new Color(0xB3232A) : color.equals(GREEN) ? new Color(0x125F3B) : color.equals(ORANGE) ? new Color(0x8F3E08) : color.darker();
    }

    /** Writes a component in the text color of a status color, also after a change of theme. */
    public static void SetInk(JComponent component, Color color) {
        component.setForeground(Ink(color));
        component.addPropertyChangeListener("UI", e -> component.setForeground(Ink(color)));
    }

    /** Color of a bar that shows how full a queue is: red when nearly full, orange from the half. */
    public static Color FillColor(int percent) {
        return percent >= NEARLY_FULL_PERCENT ? RED : percent >= 50 ? ORANGE : BLUE;
    }

    /** Rounded label with a tinted background, e.g. the "Running" status. */
    public static class Pill extends JLabel {
        private final Color color;

        public Pill(String text, Color color) {
            this(text, color, true);
        }

        public Pill(String text, Color color, boolean dot) {
            super(text, dot ? new Dot(color) : null, LEADING);
            this.color = color;
            setIconTextGap(6);
            setBorder(BorderFactory.createEmptyBorder(3, 10, 3, 10));
            putClientProperty(FlatClientProperties.STYLE, "font: bold -1");
            SetInk(this, color);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Tint(color, 36));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Thin rounded bar filled to a fraction, e.g. how full a queue is. */
    public static class FillBar extends JComponent {
        private final double fraction;
        private final Color color;
        private final int thickness;

        public FillBar(double fraction, Color color, int thickness) {
            this.fraction = Math.max(0, Math.min(1, fraction));
            this.color = color;
            this.thickness = thickness;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(40, thickness);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, thickness);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int y = (getHeight() - thickness) / 2;
            g2.setColor(UIManager.getColor("App.track"));
            g2.fillRoundRect(0, y, getWidth(), thickness, thickness, thickness);
            if (fraction > 0) {
                // Even an almost empty queue shows a sliver, so the bar is not mistaken for missing data
                int width = Math.max(thickness, (int) Math.round(getWidth() * fraction));
                g2.setColor(color);
                g2.fillRoundRect(0, y, width, thickness, thickness, thickness);
            }
            g2.dispose();
        }
    }

    /** Button that looks like a link. */
    public static JButton Link(String text, Runnable action) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        button.putClientProperty(FlatClientProperties.STYLE, "foreground: $App.linkForeground; margin: 0,0,0,0; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0");
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setFocusPainted(false);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Two-column grid of muted labels and values. */
    public static class KeyValueGrid extends JPanel {
        private int row;

        public KeyValueGrid() {
            super(new GridBagLayout());
            setOpaque(false);
        }

        public void Add(String key, Component value) {
            Add(Muted(key), value);
        }

        public void Add(JLabel key, Component value) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = row++;
            c.anchor = GridBagConstraints.NORTHWEST;
            c.insets = new Insets(row == 1 ? 0 : 6, 0, 0, 12);
            c.gridx = 0;
            c.weightx = 0;
            add(key, c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(row == 1 ? 0 : 6, 0, 0, 0);
            add(value, c);
        }

        /** A value at the right side; its whole text is in the tooltip, in case it does not fit. */
        public void Add(String key, String value) {
            JLabel label = new JLabel(value, JLabel.TRAILING);
            label.setToolTipText(value);
            label.setMinimumSize(new Dimension(1, label.getPreferredSize().height));
            label.setPreferredSize(new Dimension(1, label.getPreferredSize().height));
            Add(key, label);
        }
    }

    /** Line above a row or a section; the color is a key of the theme. */
    public static class TopLine extends javax.swing.border.EmptyBorder {
        private final String color;

        public TopLine(String color, int top, int bottom) {
            super(top + 1, 0, bottom, 0);
            this.color = color;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            g.setColor(UIManager.getColor(color));
            g.fillRect(x, y, width, 1);
        }
    }

    /** The main button of a page, filled with the accent color. */
    public static JButton Primary(String text, Runnable action) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE, "font: bold; background: $Component.accentColor; foreground: #fff; "
                + "hoverBackground: darken($Component.accentColor,4%); pressedBackground: darken($Component.accentColor,8%); "
                + "focusedBackground: $Component.accentColor; borderColor: $Component.accentColor; hoverBorderColor: $Component.accentColor; "
                + "minimumHeight: 32; margin: 2,14,2,14");
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Height of the buttons in a header; the theme applies it only with its own margin. */
    public static final String BUTTON_STYLE = "minimumHeight: 32; minimumWidth: 0; margin: 2,14,2,14";

    public static JButton Button(String text, Runnable action) {
        JButton button = new JButton(text);
        button.putClientProperty(FlatClientProperties.STYLE, BUTTON_STYLE);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Buttons side by side, without space at the ends. */
    public static JPanel ButtonRow(JComponent... buttons) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        for (JComponent button : buttons) {
            if (row.getComponentCount() > 0) {
                row.add(Box.createHorizontalStrut(8));
            }
            button.setAlignmentY(Component.CENTER_ALIGNMENT);
            row.add(button);
        }
        return row;
    }

    /** A component with a fixed preferred height and a width that follows the container. */
    public static JComponent Spacer(int height) {
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        spacer.setPreferredSize(new Dimension(1, height));
        return spacer;
    }
}
