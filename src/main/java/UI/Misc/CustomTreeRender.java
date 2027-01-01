/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package UI.Misc;

import UI.Helpers.IconManager;
import UI.Models.TreeNodeObject;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.util.Locale;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JTree;
import javax.swing.UIManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeCellRenderer;

/**
 * Rows of the queue manager list: all the queue managers, section headers, one row per queue manager
 * (icon, name, address or last connection error) and the object folders. The arrows that open and
 * close a row and the quick actions are painted by {@link QueueManagerTreeLayer}.
 *
 * @author jzhou
 */
public class CustomTreeRender implements TreeCellRenderer {
    public static final Color GREEN = new Color(0x22A06B);
    public static final Color RED = new Color(0xE5484D);
    static final int ROW_HEIGHT = 32;
    private static final int SECTION_HEIGHT = 32;
    // Left side of the icon of each kind of row
    private static final int HOME_X = 16;
    private static final int SECTION_X = 16;
    private static final int QUEUE_MANAGER_X = 34;
    private static final int FOLDER_X = 57;
    private static final int SUB_FOLDER_X = 80;

    private final Row row = new Row();

    /** Left side of the icon of a row; the arrow goes before it. */
    static int IconX(TreeNodeObject node){
        switch(node.Type){
            case Home:
                return HOME_X;
            case QueueManagerFolder:
                return SECTION_X;
            case QueueManager:
                return QUEUE_MANAGER_X;
            case ChannelAuth:
                return SUB_FOLDER_X;
            default:
                return FOLDER_X;
        }
    }

    @Override
    public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean expanded, boolean leaf, int index, boolean hasFocus) {
        TreeNodeObject node = (TreeNodeObject) ((DefaultMutableTreeNode) value).getUserObject();
        row.set(tree, node, sel && tree.isFocusOwner() && strongSelection(tree));
        return row;
    }

    private static boolean strongSelection(JTree tree){
        return UI.Helpers.SelectionStyle.IsStrong(UIManager.getColor("Tree.selectionForeground"), tree.getForeground());
    }

    /** Connection error of an MQ reason, short enough for a row: "Host not available (2538)". */
    public static String ShortReason(int reason){
        String name = com.ibm.mq.constants.MQConstants.lookupReasonCode(reason);
        if(name == null || !name.startsWith("MQRC_")){
            return "Error " + reason;
        }
        String words = name.substring(5).replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1) + " (" + reason + ")";
    }

    private static Icon icon(TreeNodeObject node){
        boolean dark = com.formdev.flatlaf.FlatLaf.isLafDark();
        switch(node.Type){
            case Home:
                return IconManager.Named("layout-dashboard", UIManager.getColor("App.linkForeground"));
            case QueueManager:
                return node.IsConnected() ? IconManager.Named("server", dark ? GREEN : new Color(0x17804F))
                        : IconManager.Named("minus", UIManager.getColor("Label.disabledForeground"));
            case Queues:
                return IconManager.Named("inbox", dark ? new Color(0x7FA6F5) : new Color(0x1F5AD0));
            case Channel:
                return IconManager.Named("arrow-left-right", dark ? new Color(0xB79AF0) : new Color(0x7A48D8));
            case ChannelAuth:
                return IconManager.Named("shield-check", UIManager.getColor("Label.disabledForeground"));
            case Pub:
                return IconManager.Named("megaphone", dark ? new Color(0xEB9A64) : new Color(0xC4611A));
            case Sub:
                return IconManager.Named("bell-ring", dark ? new Color(0x4FC0B5) : new Color(0x0F7F76));
            default:
                return null;
        }
    }

    /** Icon, name and, for a queue manager, a secondary text (address, "Connecting…" or the last error). */
    private static class Row extends JComponent {
        private static final int GAP = 8;
        private TreeNodeObject node;
        private boolean onStrongSelection;
        private Font nameFont;
        private Font detailFont;
        private String detail;
        private Color detailColor;

        void set(JTree tree, TreeNodeObject node, boolean onStrongSelection){
            this.node = node;
            this.onStrongSelection = onStrongSelection;
            Font font = tree.getFont();
            boolean section = node.Type == TreeNodeObject.TreeNodeObjectType.QueueManagerFolder;
            detailFont = font.deriveFont(font.getSize2D() - 1f);
            nameFont = section ? font.deriveFont(Font.BOLD, font.getSize2D() - 2f) : node.IsConnected() ? font.deriveFont(Font.BOLD) : font;
            Color muted = UIManager.getColor("Label.disabledForeground");
            detail = "";
            detailColor = muted;
            if(node.Connecting){
                detail = "Connecting…";
                detailColor = UIManager.getColor("App.linkForeground");
            }
            else if(!node.IsConnected() && node.LastError != null){
                detail = node.LastError.replaceAll(" \\(\\d+\\)$", ""); // the code is in the tooltip
            }
            else if(node.ConnectionDetail != null){
                detail = node.ConnectionDetail.Address() + (node.ConnectionDetail.IsTlsEnabled() ? " · TLS" : "");
            }
            setForeground(section ? muted : onStrongSelection ? UIManager.getColor("Tree.selectionForeground") : tree.getForeground());
            if(onStrongSelection){
                detailColor = getForeground();
            }
        }

        private int textX(){
            return node.Type == TreeNodeObject.TreeNodeObjectType.QueueManagerFolder ? SECTION_X : IconX(node) + 16 + GAP;
        }

        @Override
        public Dimension getPreferredSize(){
            int width = textX() + getFontMetrics(nameFont).stringWidth(String.valueOf(node.Name)) + GAP + getFontMetrics(detailFont).stringWidth(detail) + 4;
            return new Dimension(width, node.Type == TreeNodeObject.TreeNodeObjectType.QueueManagerFolder ? SECTION_HEIGHT : ROW_HEIGHT);
        }

        @Override
        protected void paintComponent(Graphics g){
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            paintIcon(g2);
            int x = textX();
            g2.setFont(nameFont);
            FontMetrics nameMetrics = g2.getFontMetrics();
            int baseline = (getHeight() - nameMetrics.getHeight()) / 2 + nameMetrics.getAscent();
            if(node.Type == TreeNodeObject.TreeNodeObjectType.QueueManagerFolder){
                baseline = getHeight() - 6 - nameMetrics.getDescent(); // a little space above the header
            }
            g2.setColor(getForeground());
            g2.drawString(String.valueOf(node.Name), x, baseline);
            x += nameMetrics.stringWidth(String.valueOf(node.Name)) + GAP;
            g2.setFont(detailFont);
            g2.setColor(detailColor);
            g2.drawString(detail, x, baseline);
            g2.dispose();
        }

        private void paintIcon(Graphics2D g2){
            int x = IconX(node);
            int y = (getHeight() - 16) / 2;
            if(node.Connecting){
                // Spinning arc: QueueManagerTreeLayer repaints the list while a connection is opening
                double angle = (System.currentTimeMillis() / 4) % 360;
                g2.setColor(onStrongSelection ? getForeground() : UIManager.getColor("App.linkForeground"));
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.draw(new Arc2D.Double(x + 2, y + 2, 12, 12, -angle, 270, Arc2D.OPEN));
                return;
            }
            Icon icon = icon(node);
            if(icon != null){
                // Colored icons would disappear on the accent colored selection: use the selection text color
                (onStrongSelection ? IconManager.InColor(icon, getForeground()) : icon).paintIcon(this, g2, x, y);
            }
        }
    }
}
