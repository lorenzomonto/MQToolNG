package UI.Overview;

import MQApi.Overview.HealthCheck.Severity;
import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/** Rows of "Needs attention", one under the other with a line above each. */
public class AttentionList extends Fluid.Stack {

    private final Set<String> openDetails;

    /** openDetails holds the titles of the rows whose long detail is shown whole; the list updates it. */
    public AttentionList(Set<String> openDetails) {
        super(0);
        this.openDetails = openDetails;
    }

    public void AddRow(Severity severity, String title, String detail, JComponent action) {
        add(new Row(severity, title, detail, action, openDetails.contains(title), open -> {
            if (open) {
                openDetails.add(title);
            } else {
                openDetails.remove(title);
            }
            revalidate();
            repaint();
        }));
    }

    /**
     * One check: marker of its severity, bold title with muted detail, optional action on the right.
     * A long detail (e.g. many stopped channels) shows its first lines and a "Show all" link.
     */
    private static class Row extends JPanel implements Fluid.HeightForWidth {
        private static final int PAD = 9;
        private static final int MARKER = 10;
        private static final int GAP = 12;
        private static final int DETAIL_LINES = 3;

        private final Severity severity;
        private final JLabel title;
        private final JLabel detail;
        private final JComponent action;
        private final JButton toggle;
        private boolean open;

        Row(Severity severity, String titleText, String detailText, JComponent action, boolean open, Consumer<Boolean> onToggle) {
            super(null);
            setOpaque(false);
            this.severity = severity;
            this.title = Widgets.Styled(titleText, "font: bold");
            add(title);
            this.detail = detailText == null || detailText.isEmpty() ? null
                    : Widgets.Muted("<html>" + detailText.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</html>");
            if (detail != null) {
                // Cut at the bottom when the detail is limited to its first lines
                detail.setVerticalAlignment(SwingConstants.TOP);
                add(detail);
            }
            this.open = open;
            this.toggle = Widgets.Link("", () -> {
                this.open = !this.open;
                updateToggle();
                onToggle.accept(this.open);
            });
            toggle.putClientProperty(FlatClientProperties.STYLE, "foreground: $App.linkForeground; margin: 0,0,0,0; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0");
            updateToggle();
            add(toggle);
            this.action = action;
            if (action != null) {
                add(action);
            }
        }

        private int textWidth(int width) {
            int actionWidth = action == null ? 0 : action.getPreferredSize().width + GAP;
            return Math.max(40, width - MARKER - GAP - actionWidth);
        }

        private void updateToggle() {
            toggle.setText(open ? "Show less" : "Show all");
        }

        private int lineHeight() {
            return detail.getFontMetrics(detail.getFont()).getHeight();
        }

        /** True when the detail is longer than its first lines. */
        private boolean isLong(int textWidth) {
            return detail != null && htmlHeight(detail, textWidth) > DETAIL_LINES * lineHeight() + 2;
        }

        private int detailHeight(int textWidth) {
            if (detail == null) {
                return 0;
            }
            int full = htmlHeight(detail, textWidth);
            return open || !isLong(textWidth) ? full : DETAIL_LINES * lineHeight();
        }

        private int toggleHeight(int textWidth) {
            return isLong(textWidth) ? toggle.getPreferredSize().height : 0;
        }

        @Override
        public int HeightFor(int width) {
            int text = title.getPreferredSize().height;
            if (detail != null) {
                text += detailHeight(textWidth(width)) + toggleHeight(textWidth(width));
            }
            int content = Math.max(MARKER, text);
            if (action != null) {
                content = Math.max(content, action.getPreferredSize().height);
            }
            return content + 2 * PAD + 1;
        }

        @Override
        public void doLayout() {
            int width = getWidth();
            int textX = MARKER + GAP;
            int textWidth = textWidth(width);
            int titleHeight = title.getPreferredSize().height;
            int detailHeight = detailHeight(textWidth);
            int toggleHeight = toggleHeight(textWidth);
            int top = 1 + (getHeight() - 1 - titleHeight - detailHeight - toggleHeight) / 2;
            title.setBounds(textX, top, textWidth, titleHeight);
            if (detail != null) {
                detail.setBounds(textX, top + titleHeight, textWidth, detailHeight);
            }
            toggle.setVisible(toggleHeight > 0);
            if (toggleHeight > 0) {
                // The link text lines up with the detail, not the button border
                int inset = toggle.getInsets().left;
                toggle.setBounds(textX - inset, top + titleHeight + detailHeight, toggle.getPreferredSize().width, toggleHeight);
            }
            if (action != null) {
                Dimension size = action.getPreferredSize();
                action.setBounds(width - size.width, (getHeight() - size.height) / 2, size.width, size.height);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(UIManager.getColor("App.softLine"));
            g.fillRect(0, 0, getWidth(), 1);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Widgets.SeverityColor(severity));
            // Square for the problems, so they do not differ from the warnings by the color only
            int y = (getHeight() - MARKER) / 2;
            int arc = severity == Severity.PROBLEM ? 4 : MARKER;
            g2.fillRoundRect(0, y, MARKER, MARKER, arc, arc);
            g2.dispose();
        }
    }

    /** Height of an HTML label when its text wraps at the given width. */
    private static int htmlHeight(JLabel label, int width) {
        Object view = label.getClientProperty(BasicHTML.propertyKey);
        if (!(view instanceof View)) {
            return label.getPreferredSize().height;
        }
        View html = (View) view;
        html.setSize(width, 0);
        return (int) Math.ceil(html.getPreferredSpan(View.Y_AXIS));
    }
}
