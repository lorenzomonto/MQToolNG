package UI.Misc;

import MQApi.Enums.QueueType;
import MQApi.QueryModel.MQQueueListResult.QueueDetailModel;
import UI.Models.TableListObject;
import UI.Overview.Widgets;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JToggleButton;
import javax.swing.RowFilter;
import javax.swing.UIManager;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

/**
 * Quick filters of the queue list, each with the number of its queues. They only hide rows already
 * read, and do nothing on the lists of other objects.
 */
public class QueueFilterChips extends JPanel {

    enum Kind {
        ALL("All"), WITH_MESSAGES("With messages"), NEARLY_FULL("Nearly full"), IN_USE("In use");

        final String text;

        Kind(String text) {
            this.text = text;
        }

        boolean Includes(QueueDetailModel queue) {
            switch (this) {
                case WITH_MESSAGES:
                    return queue.Type == QueueType.Local && value(queue.CurrentQueueDepth) > 0;
                case NEARLY_FULL:
                    return queue.Type == QueueType.Local && value(queue.MaxQueueDepth) > 0
                            && value(queue.CurrentQueueDepth) * 100L >= (long) Widgets.NEARLY_FULL_PERCENT * queue.MaxQueueDepth;
                case IN_USE:
                    return queue.Type == QueueType.Local && value(queue.OpenInputCount) + value(queue.OpenOutputCount) > 0;
                default:
                    return true;
            }
        }

        private static int value(Integer number) {
            return number == null ? 0 : number;
        }
    }

    private final JTable table;
    private final Runnable changed;
    private final Map<Kind, Chip> chips = new EnumMap<>(Kind.class);
    private Kind selected = Kind.ALL;

    /** changed: told when another filter is chosen. */
    public QueueFilterChips(JTable table, Runnable changed) {
        this.table = table;
        this.changed = changed;
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));
        setOpaque(false);
        ButtonGroup group = new ButtonGroup();
        for (Kind kind : Kind.values()) {
            Chip chip = new Chip(kind.text);
            chip.addActionListener(e -> select(kind));
            group.add(chip);
            chips.put(kind, chip);
            if (getComponentCount() > 0) {
                add(Box.createHorizontalStrut(6));
            }
            add(chip);
        }
        chips.get(Kind.NEARLY_FULL).setToolTipText("Queues at least " + Widgets.NEARLY_FULL_PERCENT + "% full");
        chips.get(Kind.IN_USE).setToolTipText("Queues open for reading or writing");
        chips.get(selected).setSelected(true);
        // The table gets a new sorter when its content is cleared
        table.addPropertyChangeListener("rowSorter", e -> applyFilter());
        applyFilter();
    }

    /** Shows every row again. */
    public void Reset() {
        chips.get(Kind.ALL).setSelected(true);
        select(Kind.ALL);
    }

    /** Counts the queues in the table again. */
    public void UpdateCounts() {
        Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
        TableModel model = table.getModel();
        for (int row = 0; row < model.getRowCount() && model.getColumnCount() > 0; row++) {
            QueueDetailModel queue = queueOf(model.getValueAt(row, 0));
            for (Kind kind : Kind.values()) {
                if (queue != null && kind.Includes(queue)) {
                    counts.merge(kind, 1, Integer::sum);
                }
            }
        }
        chips.forEach((kind, chip) -> chip.setText(kind.text + "  " + counts.getOrDefault(kind, 0)));
    }

    private void select(Kind kind) {
        if (kind != selected) {
            selected = kind;
            applyFilter();
            changed.run();
        }
    }

    private void applyFilter() {
        if (table.getRowSorter() instanceof TableRowSorter) {
            ((TableRowSorter<?>) table.getRowSorter()).setRowFilter(new RowFilter<Object, Object>() {
                @Override
                public boolean include(Entry<?, ?> entry) {
                    QueueDetailModel queue = entry.getValueCount() == 0 ? null : queueOf(entry.getValue(0));
                    return queue == null || selected.Includes(queue);
                }
            });
        }
    }

    private static QueueDetailModel queueOf(Object value) {
        Object detail = value instanceof TableListObject ? ((TableListObject) value).Detail : null;
        return detail instanceof QueueDetailModel ? (QueueDetailModel) detail : null;
    }

    /** Pill-shaped toggle, in the colors of the selection when chosen. */
    private static class Chip extends JToggleButton {
        private static final int HEIGHT = 28;

        Chip(String text) {
            super(text);
        }

        @Override
        public void updateUI() {
            super.updateUI();
            setContentAreaFilled(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(super.getPreferredSize().width, HEIGHT);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        public Dimension getMaximumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            RoundRectangle2D shape = new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, getHeight() - 1, getHeight() - 1);
            boolean strong = isSelected() || isFocusOwner();
            g2.setColor(UIManager.getColor(isSelected() ? "Table.selectionBackground" : getModel().isRollover() ? "Button.hoverBackground" : "Button.background"));
            g2.fill(shape);
            g2.setColor(UIManager.getColor(strong ? "Component.accentColor" : "Component.borderColor"));
            g2.draw(shape);
            g2.dispose();
            setForeground(UIManager.getColor(isSelected() ? "App.activeForeground" : "Button.foreground"));
            super.paintComponent(g);
        }
    }
}
