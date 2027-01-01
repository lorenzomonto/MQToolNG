package UI.Misc;

import UI.Helpers.SelectionStyle;
import UI.Overview.Widgets;
import java.awt.Component;
import java.awt.Font;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Values of the queue list: "Inhibited" stands out, and the queues that cannot be open
 * (alias, remote, model) show a dash for their readers and writers.
 */
public class QueueValueRender extends DefaultTableCellRenderer {
    private final boolean number;

    public QueueValueRender(boolean number) {
        this.number = number;
        setHorizontalAlignment(number ? SwingConstants.TRAILING : SwingConstants.LEADING);
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
        // The colors set here are the base of the next cell: back to those of the table
        setForeground(null);
        super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
        boolean strong = isSelected && SelectionStyle.IsStrong(table.getSelectionForeground(), table.getForeground());
        if (number && value == null) {
            setText("–");
        }
        if ("Inhibited".equals(value)) {
            setFont(getFont().deriveFont(Font.BOLD));
            if (!strong) {
                setForeground(Widgets.Ink(Widgets.ORANGE));
            }
        } else if (number && !strong && (value == null || Integer.valueOf(0).equals(value))) {
            setForeground(UIManager.getColor("Label.disabledForeground"));
        }
        return this;
    }
}
