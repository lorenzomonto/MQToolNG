package UI.Overview;

import com.formdev.flatlaf.util.UIScale;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

/**
 * Containers of the queue manager pages whose height depends on their width: texts wrap and columns
 * go to the next line in a narrow window, and everything below moves down.
 */
public class Fluid {

    /** A component that needs more height when it is narrower. */
    public interface HeightForWidth {
        int HeightFor(int width);
    }

    static int height(Component component, int width) {
        return component instanceof HeightForWidth ? ((HeightForWidth) component).HeightFor(width) : component.getPreferredSize().height;
    }

    private abstract static class Panel extends JPanel implements HeightForWidth {
        Panel() {
            super(null);
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(1, HeightFor(Math.max(getWidth(), 1)));
        }

        @Override
        public Dimension getMinimumSize() {
            return new Dimension(1, 1);
        }

        List<Component> shown() {
            List<Component> shown = new ArrayList<>();
            for (Component component : getComponents()) {
                if (component.isVisible()) {
                    shown.add(component);
                }
            }
            return shown;
        }
    }

    /** Components one under the other, as wide as the container. */
    public static class Stack extends Panel {
        private final int gap;

        public Stack(int gap) {
            this.gap = UIScale.scale(gap);
        }

        @Override
        public int HeightFor(int width) {
            return place(width, false);
        }

        @Override
        public void doLayout() {
            place(getWidth(), true);
        }

        private int place(int width, boolean move) {
            Insets insets = getInsets();
            int inner = width - insets.left - insets.right;
            int y = insets.top;
            boolean first = true;
            for (Component component : shown()) {
                y += first ? 0 : gap;
                first = false;
                int height = height(component, inner);
                if (move) {
                    component.setBounds(insets.left, y, inner, height);
                }
                y += height;
            }
            return y + insets.bottom;
        }
    }

    /** Equal columns, as many as fit with their minimum width, in rows as tall as their tallest component. */
    public static class Columns extends Panel {
        private final int minWidth;
        private final int gap;
        private final boolean fill;

        /** fill: a few components share the whole width; otherwise they are as wide as in a full row. */
        public Columns(int minWidth, int gap, boolean fill) {
            this.minWidth = UIScale.scale(minWidth);
            this.gap = UIScale.scale(gap);
            this.fill = fill;
        }

        @Override
        public int HeightFor(int width) {
            return place(width, false);
        }

        @Override
        public void doLayout() {
            place(getWidth(), true);
        }

        private int place(int width, boolean move) {
            Insets insets = getInsets();
            int inner = width - insets.left - insets.right;
            List<Component> shown = shown();
            int columns = Math.max(1, (inner + gap) / (minWidth + gap));
            if (fill) {
                columns = Math.max(1, Math.min(columns, shown.size()));
            }
            double step = (inner + gap) / (double) columns;
            int y = insets.top;
            for (int start = 0; start < shown.size(); start += columns) {
                List<Component> row = shown.subList(start, Math.min(start + columns, shown.size()));
                int height = 0;
                for (int i = 0; i < row.size(); i++) {
                    height = Math.max(height, height(row.get(i), (int) ((i + 1) * step) - gap - (int) (i * step)));
                }
                y += start == 0 ? 0 : gap;
                for (int i = 0; move && i < row.size(); i++) {
                    int x = (int) (i * step);
                    row.get(i).setBounds(insets.left + x, y, (int) ((i + 1) * step) - gap - x, height);
                }
                y += height;
            }
            return y + insets.bottom;
        }
    }

    /** A component that takes the free width, between optional ones on its sides; all centered vertically. */
    public static class Row extends Panel {
        private final int gap;
        private final Component left;
        private final Component center;
        private final Component right;

        public Row(int gap, Component left, Component center, Component right) {
            this.gap = UIScale.scale(gap);
            this.left = left;
            this.center = center;
            this.right = right;
            for (Component component : new Component[]{left, center, right}) {
                if (component != null) {
                    add(component);
                }
            }
        }

        @Override
        public int HeightFor(int width) {
            Insets insets = getInsets();
            int height = height(center, centerWidth(width));
            for (Component side : new Component[]{left, right}) {
                height = side == null ? height : Math.max(height, side.getPreferredSize().height);
            }
            return height + insets.top + insets.bottom;
        }

        private int centerWidth(int width) {
            Insets insets = getInsets();
            return Math.max(1, width - insets.left - insets.right - sideWidth(left) - sideWidth(right));
        }

        private int sideWidth(Component side) {
            return side == null ? 0 : side.getPreferredSize().width + gap;
        }

        @Override
        public void doLayout() {
            Insets insets = getInsets();
            int width = centerWidth(getWidth());
            place(left, insets.left, left == null ? 0 : left.getPreferredSize().width);
            place(center, insets.left + sideWidth(left), width);
            place(right, insets.left + sideWidth(left) + width + gap, right == null ? 0 : right.getPreferredSize().width);
        }

        private void place(Component component, int x, int width) {
            if (component != null) {
                Insets insets = getInsets();
                int inner = getHeight() - insets.top - insets.bottom;
                int height = Math.min(inner, height(component, width));
                component.setBounds(x, insets.top + (inner - height) / 2, width, height);
            }
        }
    }

    /** Muted text on as many lines as it needs. */
    public static class Text extends JLabel implements HeightForWidth {
        public Text(String text) {
            super("<html>" + text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</html>");
            putClientProperty("FlatLaf.style", "foreground: $Label.disabledForeground");
        }

        @Override
        public int HeightFor(int width) {
            View html = (View) getClientProperty(BasicHTML.propertyKey);
            if (html == null) {
                return getPreferredSize().height;
            }
            html.setSize(width, 0);
            return (int) Math.ceil(html.getPreferredSpan(View.Y_AXIS));
        }
    }

    /** A page in a scroll pane: as wide as the window, it scrolls vertically. */
    public static class Page extends Stack implements Scrollable {
        public Page(int gap) {
            super(gap);
            setOpaque(true);
            putClientProperty("FlatLaf.style", "background: $Table.background");
        }

        @Override
        public Dimension getPreferredSize() {
            Container parent = getParent();
            int width = parent instanceof JViewport ? parent.getWidth() : getWidth();
            return new Dimension(1, HeightFor(Math.max(width, 1)));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return visibleRect.height - 32;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }
}
