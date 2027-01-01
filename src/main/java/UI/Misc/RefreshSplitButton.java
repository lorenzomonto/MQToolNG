package UI.Misc;

import UI.Helpers.IconManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

/**
 * Refresh button in two halves: the left one reads the page again now, the right one chooses how
 * often it is read again by itself (off, every 5 s ... 1 min) and always shows the choice.
 */
public class RefreshSplitButton extends JPanel {
    static final int[] CHOICES = {0, 5, 10, 30, 60};
    private static final int BUTTON_HEIGHT = 32;
    private static final int ARC = 8;

    /** The interval shared by all the buttons, in seconds (0: off). */
    public interface Setting {
        int Seconds();

        void SetSeconds(int seconds);
    }

    private final Setting setting;
    private final JButton refreshButton = half("Refresh");
    private final JButton autoButton = half("");

    public RefreshSplitButton(Setting setting, Runnable refresh) {
        this.setting = setting;
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setOpaque(false);
        refreshButton.setIcon(IconManager.InTextColor("refresh-cw"));
        refreshButton.setIconTextGap(7);
        refreshButton.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 12));
        refreshButton.setToolTipText("Refresh now");
        refreshButton.addActionListener(e -> refresh.run());
        autoButton.setBorder(BorderFactory.createEmptyBorder(0, 11, 0, 9));
        autoButton.setIcon(new Chevron());
        autoButton.setHorizontalTextPosition(SwingConstants.LEADING);
        autoButton.setIconTextGap(6);
        autoButton.addActionListener(e -> showChoices());
        add(refreshButton);
        add(autoButton);
        Update();
    }

    /** Shows the current interval. */
    public final void Update() {
        int seconds = setting.Seconds();
        autoButton.setText(seconds == 0 ? "Auto off" : "Every " + Text(seconds));
        autoButton.setToolTipText(seconds == 0 ? "This page does not refresh by itself"
                : "This page refreshes by itself every " + (seconds < 60 ? seconds + " seconds" : seconds == 60 ? "minute" : seconds / 60 + " minutes"));
        updateColors();
    }

    /** False while the page is read: only the refresh waits, the interval can always be changed. */
    public void SetRefreshEnabled(boolean enabled) {
        refreshButton.setEnabled(enabled);
    }

    static String Text(int seconds) {
        return seconds == 0 ? "Off" : seconds < 60 ? seconds + " s" : (seconds / 60) + " min";
    }

    @Override
    public void updateUI() {
        super.updateUI();
        if (autoButton != null) {
            updateColors();
        }
    }

    private void updateColors() {
        boolean active = setting.Seconds() > 0;
        Font font = UIManager.getFont("Button.font");
        refreshButton.setFont(font);
        refreshButton.setForeground(UIManager.getColor("Button.foreground"));
        autoButton.setFont(active ? font.deriveFont(Font.BOLD) : font);
        autoButton.setForeground(UIManager.getColor(active ? "App.activeForeground" : "Label.disabledForeground"));
        revalidate();
        repaint();
    }

    // The halves are only text and icon: the shape around both is painted here
    private static JButton half(String text) {
        JButton button = new JButton(text) {
            @Override
            public void updateUI() {
                super.updateUI();
                setContentAreaFilled(false);
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(super.getPreferredSize().width, BUTTON_HEIGHT);
            }

            @Override
            public Dimension getMaximumSize() {
                return getPreferredSize();
            }

            @Override
            public Dimension getMinimumSize() {
                return getPreferredSize();
            }
        };
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setRolloverEnabled(true);
        button.getModel().addChangeListener(e -> {
            if (button.getParent() != null) {
                button.getParent().repaint();
            }
        });
        return button;
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Shape shape = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, ARC, ARC);
        g2.setColor(UIManager.getColor("Button.background"));
        g2.fill(shape);
        Graphics2D inside = (Graphics2D) g2.create();
        inside.clip(shape);
        int split = autoButton.getX();
        if (setting.Seconds() > 0) {
            inside.setColor(UIManager.getColor("Table.selectionBackground"));
            inside.fillRect(split, 0, getWidth() - split, getHeight());
        }
        paintState(inside, refreshButton, 0, split);
        paintState(inside, autoButton, split, getWidth() - split);
        inside.dispose();
        g2.setColor(UIManager.getColor("Component.borderColor"));
        g2.fillRect(split, 1, 1, getHeight() - 2);
        boolean focused = refreshButton.isFocusOwner() || autoButton.isFocusOwner();
        if (focused) {
            g2.setColor(UIManager.getColor("Component.focusedBorderColor"));
        }
        g2.draw(shape);
        g2.dispose();
    }

    private static void paintState(Graphics2D g2, JButton half, int x, int width) {
        boolean pressed = half.getModel().isArmed() && half.getModel().isPressed();
        if (half.isEnabled() && (pressed || half.getModel().isRollover())) {
            Color text = UIManager.getColor("Label.foreground");
            g2.setColor(new Color(text.getRed(), text.getGreen(), text.getBlue(), pressed ? 30 : 15));
            g2.fillRect(x, 0, width, half.getHeight());
        }
    }

    private void showChoices() {
        JPopupMenu menu = new JPopupMenu();
        JLabel title = new JLabel("Refresh automatically");
        title.putClientProperty("FlatLaf.style", "font: bold -1; foreground: $Label.disabledForeground");
        title.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        menu.add(title);
        ButtonGroup group = new ButtonGroup();
        
        for (int seconds : CHOICES) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(seconds == 0 ? "Off" : "Every " + Text(seconds));
            item.setSelected(seconds == setting.Seconds());
            item.addActionListener(e -> setting.SetSeconds(seconds));
            group.add(item);
            menu.add(item);
        }
        menu.show(this, getWidth() - menu.getPreferredSize().width, getHeight() + 3);
    }

    /** Small arrow in the color of the text of its button. */
    private static class Chevron implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setColor(c.getForeground());
            g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.translate(x, y);
            g2.draw(new java.awt.geom.Line2D.Double(2.5, 4, 5.5, 7));
            g2.draw(new java.awt.geom.Line2D.Double(5.5, 7, 8.5, 4));
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return 11;
        }

        @Override
        public int getIconHeight() {
            return 11;
        }
    }
}
