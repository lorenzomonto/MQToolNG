package UI.Misc;

import MQApi.Models.MQMessageIdModel;
import MQApi.Overview.MQFormat;
import MQApi.Utilities.MQUtility;
import MQApi.Utilities.MessageFile;
import UI.Helpers.DateTimeHelper;
import UI.Helpers.SwingThread;
import UI.Helpers.XMLHelper;
import UI.Overview.Widgets;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.fonts.jetbrains_mono.FlatJetBrainsMonoFont;
import com.ibm.mq.MQException;
import com.ibm.mq.MQMessage;
import com.ibm.mq.MQQueueManager;
import com.ibm.mq.constants.MQConstants;
import com.ibm.mq.headers.MQDLH;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.charset.Charset;
import java.text.DateFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.Scrollable;
import javax.swing.UIManager;
import javax.swing.text.DefaultCaret;

/**
 * The message opened in the message browser: its data (as text, JSON, XML or hexadecimal), descriptor,
 * properties and dead letter header, read only. The message is read from the queue only when it is
 * opened.
 */
public class MessagePreviewPanel extends JPanel {

    public interface Actions {
        void Edit();

        void CopyToQueue(boolean hasDeadLetterHeader);

        void Delete();

        void ClosePreview();
    }

    private static final String TEXT = "Text";
    private static final String JSON = "JSON";
    private static final String XML = "XML";
    private static final String HEX = "Hex";
    private static final int HEX_MAX_BYTES = 1024 * 1024;

    private final Actions actions;
    private final JLabel title = Widgets.Styled("", "font: bold +2");
    private final JTabbedPane tabs = new JTabbedPane();
    private final JEditorPane dataPane = new JEditorPane();
    private final JScrollPane dataScroll = new JScrollPane(dataPane);
    private final JLabel sizeLabel = Widgets.Muted("");
    private final JComboBox<String> showAs = new JComboBox<>();
    private final JTextArea problem = new JTextArea();
    private final Fields descriptor = new Fields();
    private final Fields properties = new Fields();
    private final Fields deadLetter = new Fields();
    private final JScrollPane deadLetterScroll = scroll(deadLetter);
    private final JPanel messageButtons;
    // The data in the ways it can be shown, by the name in the combo box
    private Map<String, String> views = new LinkedHashMap<>();
    // Increased at each message: the result of a slower earlier read is not shown
    private int request;
    private boolean loading;
    private boolean hasDeadLetterHeader;

    public MessagePreviewPanel(Actions actions) {
        super(new BorderLayout());
        this.actions = actions;

        JButton delete = Widgets.Button("Delete", actions::Delete);
        Widgets.SetInk(delete, Widgets.RED);
        messageButtons = Widgets.ButtonRow(Widgets.Button("Edit", actions::Edit),
                Widgets.Button("Copy to queue…", () -> actions.CopyToQueue(hasDeadLetterHeader)), delete);
        JButton close = new JButton(UI.Helpers.IconManager.InTextColor("x"));
        close.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        close.setToolTipText("Close the message (Esc)");
        close.getAccessibleContext().setAccessibleName("Close the message");
        close.addActionListener(e -> actions.ClosePreview());

        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 12));
        title.setMinimumSize(new Dimension(1, 1));
        header.add(title, BorderLayout.CENTER);
        header.add(Widgets.ButtonRow(messageButtons, close), BorderLayout.EAST);
        add(header, BorderLayout.NORTH);

        tabs.putClientProperty(FlatClientProperties.STYLE, "tabInsets: 4,12,4,12; tabHeight: 32");
        tabs.setOpaque(false);
        tabs.addTab("Data", dataTab());
        tabs.addTab("MQMD", scroll(descriptor));
        tabs.addTab("Properties", scroll(properties));
        add(tabs, BorderLayout.CENTER);
        // The editor can hold a long line: the split pane decides the width, not the content
        setMinimumSize(new Dimension(360, 100));
        setPreferredSize(new Dimension(520, 400));
    }

    @Override
    public void updateUI() {
        super.updateUI();
        putClientProperty(FlatClientProperties.STYLE, "background: $Table.background");
        if (dataPane != null) {
            setDataFont();
        }
    }

    private void setDataFont() {
        Font text = UIManager.getFont("Label.font");
        dataPane.setFont(new Font(FlatJetBrainsMonoFont.FAMILY, Font.PLAIN, text != null ? text.getSize() : 13));
    }

    private JPanel dataTab() {
        dataPane.setEditorKitForContentType(TEXT, new XmlEditorKit(false));
        dataPane.setEditorKitForContentType(XML, new XmlEditorKit(true));
        dataPane.setContentType(TEXT);
        dataPane.setEditable(false);
        dataPane.putClientProperty(FlatClientProperties.STYLE, "margin: 8,10,8,10; background: $Tree.background; inactiveBackground: $Tree.background");
        setDataFont();
        showAs.setToolTipText("How the data is shown");
        showAs.addActionListener(e -> showData());

        JPanel bar = new JPanel();
        bar.setOpaque(false);
        bar.setLayout(new BoxLayout(bar, BoxLayout.X_AXIS));
        bar.add(sizeLabel);
        bar.add(Box.createHorizontalGlue());
        JLabel showAsLabel = Widgets.Muted("Show as");
        showAsLabel.setLabelFor(showAs);
        bar.add(showAsLabel);
        bar.add(Box.createHorizontalStrut(6));
        bar.add(showAs);

        problem.setEditable(false);
        problem.setLineWrap(true);
        problem.setWrapStyleWord(true);
        problem.setOpaque(false);
        Widgets.SetInk(problem, Widgets.RED);
        problem.setVisible(false);
        JPanel top = new JPanel(new BorderLayout(0, 8));
        top.setOpaque(false);
        top.add(bar, BorderLayout.NORTH);
        top.add(problem, BorderLayout.CENTER);

        JPanel tab = new JPanel(new BorderLayout(0, 10));
        tab.setOpaque(false);
        tab.setBorder(BorderFactory.createEmptyBorder(10, 16, 16, 16));
        tab.add(top, BorderLayout.NORTH);
        tab.add(dataScroll, BorderLayout.CENTER);
        return tab;
    }

    private static JScrollPane scroll(Component view) {
        JScrollPane scroll = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /** Reads the message from the queue and shows it. */
    public void Open(MQQueueManager queueManager, String queueName, MQMessageIdModel id, String name) {
        int current = ++request;
        loading = true;
        title.setText(name);
        setMessageEnabled(false);
        showProblem(null);
        // Shown only when the read takes time, so that fast ones do not flicker
        javax.swing.Timer slow = new javax.swing.Timer(250, e -> {
            if (current == request && loading) {
                clear();
                sizeLabel.setText("Loading…");
            }
        });
        slow.setRepeats(false);
        slow.start();
        Thread thread = new Thread(() -> {
            Content content;
            try {
                content = new Content(MQUtility.GetMessage(queueManager, queueName, id, false));
            } catch (MQException ex) {
                content = new Content(ex.getReason() == MQConstants.MQRC_NO_MSG_AVAILABLE
                        ? "The message is no longer on the queue."
                        : "The message could not be read: " + MQUtility.getMQReturnMessage(ex.getCompCode(), ex.getReason()));
            } catch (RuntimeException ex) {
                Logger.getLogger(MessagePreviewPanel.class.getName()).log(Level.SEVERE, null, ex);
                content = new Content("The message could not be shown: " + ex);
            }
            Content read = content;
            SwingThread.RunOnEdt(() -> {
                if (current == request) {
                    loading = false;
                    show(read);
                }
            });
        });
        thread.start();
    }

    /** The preview was closed: a read still running is not shown, and the data is not kept in memory. */
    public void Clear() {
        request++;
        loading = false;
        clear();
    }

    private void clear() {
        show(new Content((String) null));
    }

    // Edit, copy and delete need a message that was read
    private void setMessageEnabled(boolean enabled) {
        for (Component button : messageButtons.getComponents()) {
            button.setEnabled(enabled);
        }
    }

    private void showProblem(String text) {
        problem.setText(text);
        problem.setVisible(text != null);
    }

    private void show(Content content) {
        setMessageEnabled(content.found);
        showProblem(content.problem);
        sizeLabel.setText(content.size);
        // Filled without showing each item that the combo box selects meanwhile
        views = new LinkedHashMap<>();
        showAs.removeAllItems();
        for (String view : content.views.keySet()) {
            showAs.addItem(view);
        }
        showAs.setSelectedItem(content.view);
        showAs.setEnabled(showAs.getItemCount() > 1);
        views = content.views;
        showData();

        descriptor.Show(content.descriptor, "");
        properties.Show(content.properties, content.found ? "This message has no properties." : "");
        tabs.setTitleAt(2, content.properties.isEmpty() ? "Properties" : "Properties (" + content.properties.size() + ")");
        hasDeadLetterHeader = content.deadLetter != null;
        int index = tabs.indexOfComponent(deadLetterScroll);
        if (hasDeadLetterHeader) {
            deadLetter.Show(content.deadLetter, "");
            if (index < 0) {
                tabs.addTab("Dead letter header", deadLetterScroll);
            }
        } else if (index >= 0) {
            tabs.removeTabAt(index);
        }
    }

    private void showData() {
        String view = (String) showAs.getSelectedItem();
        String text = view == null ? null : views.get(view);
        dataPane.setContentType(XML.equals(view) ? XML : TEXT);
        dataPane.setText(text == null ? "" : text);
        dataPane.setCaretPosition(0);
    }

    /** What is shown of a message, prepared outside the event thread. */
    private static class Content {
        final Map<String, String> views = new LinkedHashMap<>();
        final Map<String, String> descriptor = new LinkedHashMap<>();
        final Map<String, String> properties = new LinkedHashMap<>();
        Map<String, String> deadLetter;
        String view = TEXT;
        String size = " ";
        String problem;
        final boolean found;

        Content(String problem) {
            this.problem = problem;
            this.found = false;
        }

        Content(MQMessage message) {
            this.found = true;
            readDescriptor(message);
            for (Map.Entry<String, Object> property : MessageFile.Properties(message).entrySet()) {
                Object value = property.getValue();
                properties.put(property.getKey(), value instanceof byte[] ? MQUtility.BytesToHex((byte[]) value) : String.valueOf(value));
            }
            MQUtility.MessageHeaders headers = MQUtility.ParseHeaders(message);
            if (headers.Problem != null) {
                // Without the explanation the header bytes at the start of the data would look like data
                problem = "The headers of this message could not all be read: " + headers.Problem + ". "
                        + (headers.Headers.isEmpty() ? "The data is shown from the first byte." : "The data is shown from the first header that could not be read.");
            }
            MQDLH dlh = MQUtility.FindHeader(headers.Headers, MQDLH.class);
            if (dlh != null) {
                readDeadLetter(dlh);
            }
            Charset charset = MQUtility.DataCharset(message, headers.Headers);
            size = MQFormat.Bytes(message.getTotalMessageLength()) + " · " + charset.name() + " (" + message.characterSet + ")";
            readData(message);
        }

        private void readData(MQMessage message) {
            String hex = "";
            try {
                message.seek(0);
                byte[] bytes = new byte[message.getMessageLength()];
                message.readFully(bytes);
                hex = MQUtility.HexDump(bytes, HEX_MAX_BYTES);
                message.seek(0);
            } catch (IOException ex) {
                Logger.getLogger(MessagePreviewPanel.class.getName()).log(Level.SEVERE, null, ex);
            }
            // PCF is binary: its parameters are shown as text
            String pcf = MQUtility.DecodePcf(message);
            String text = pcf != null ? pcf : MQUtility.GetMessageStringContent(message, null);
            if (pcf == null && JsonFormat.IsJson(text)) {
                view = JSON;
                views.put(JSON, JsonFormat.IsCompact(text) ? JsonFormat.Pretty(text) : text);
            } else if (pcf == null && XMLHelper.IsXML(text)) {
                view = XML;
                views.put(XML, XmlSyntax.IsCompact(text) ? XMLHelper.XMLStringFormat(text) : text);
            } else if (pcf == null && MQUtility.IsBinary(text) && !hex.isEmpty()) {
                view = HEX;
            }
            views.put(TEXT, text);
            views.put(HEX, hex);
        }

        private void readDescriptor(MQMessage message) {
            descriptor.put("Message ID", MQUtility.BytesToHex(message.messageId));
            descriptor.put("Correlation ID", MQUtility.BytesToHex(message.correlationId));
            descriptor.put("Group ID", MQUtility.BytesToHex(message.groupId));
            descriptor.put("Put by", MQFormat.Text(message.putApplicationName));
            descriptor.put("Put application type", MQFormat.Constant(message.putApplicationType, "MQAT_"));
            descriptor.put("User", MQFormat.Text(message.userId));
            descriptor.put("Put time", message.putDateTime == null ? "" : DateFormat.getDateTimeInstance().format(message.putDateTime.getTime()));
            descriptor.put("Message type", MQFormat.Constant(message.messageType, "MQMT_"));
            descriptor.put("Persistence", MQFormat.Constant(message.persistence, "MQPER_"));
            descriptor.put("Priority", String.valueOf(message.priority));
            descriptor.put("Expiry", message.expiry == MQConstants.MQEI_UNLIMITED ? "Unlimited" : DateTimeHelper.GetCurrentAddSecondTimeStamp(message.expiry / 10));
            descriptor.put("Format", MQFormat.Text(message.format));
            descriptor.put("CCSID", String.valueOf(message.characterSet));
            descriptor.put("Encoding", String.valueOf(message.encoding));
            descriptor.put("Reply to queue", MQFormat.Text(message.replyToQueueName));
            descriptor.put("Reply to queue manager", MQFormat.Text(message.replyToQueueManagerName));
            descriptor.put("Report", String.valueOf(message.report));
            descriptor.put("Feedback", message.feedback == MQConstants.MQFB_NONE ? "none" : MQFormat.Constant(message.feedback, "MQFB_"));
            descriptor.put("Backout count", String.valueOf(message.backoutCount));
            descriptor.put("Sequence number", String.valueOf(message.messageSequenceNumber));
            descriptor.put("Offset", String.valueOf(message.offset));
            descriptor.put("Original length", message.originalLength == MQConstants.MQOL_UNDEFINED ? "Undefined" : String.valueOf(message.originalLength));
            descriptor.put("Message flags", String.valueOf(message.messageFlags));
            descriptor.put("Accounting token", MQUtility.BytesToHex(message.accountingToken));
            descriptor.put("Application identity data", MQFormat.Text(message.applicationIdData));
            descriptor.put("Application origin data", MQFormat.Text(message.applicationOriginData));
        }

        private void readDeadLetter(MQDLH dlh) {
            deadLetter = new LinkedHashMap<>();
            String name = MQConstants.lookup(dlh.getReason(), "MQRC_.*");
            if (name == null) {
                // Messages sent by a channel can also have a feedback code as reason
                name = MQConstants.lookup(dlh.getReason(), "MQFB_.*");
            }
            deadLetter.put("Reason", name == null ? String.valueOf(dlh.getReason()) : name + " (" + dlh.getReason() + ")");
            deadLetter.put("Destination queue", MQFormat.Text(dlh.getDestQName()));
            deadLetter.put("Destination queue manager", MQFormat.Text(dlh.getDestQMgrName()));
            deadLetter.put("Put by", MQFormat.Text(dlh.getPutApplName()));
            deadLetter.put("Put application type", MQFormat.Constant(dlh.getPutApplType(), "MQAT_"));
            deadLetter.put("Put date", MQFormat.Text(dlh.getPutDate()));
            deadLetter.put("Put time", MQFormat.Text(dlh.getPutTime()));
            deadLetter.put("Format", MQFormat.Text(dlh.getFormat()));
            deadLetter.put("CCSID", String.valueOf(dlh.getCodedCharSetId()));
            deadLetter.put("Encoding", String.valueOf(dlh.getEncoding()));
        }
    }

    /** Names and values of a tab; the values can be selected and copied, and wrap when they are long. */
    private static class Fields extends JPanel implements Scrollable {

        Fields() {
            super(new GridBagLayout());
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(14, 16, 16, 16));
        }

        void Show(Map<String, String> fields, String none) {
            removeAll();
            int row = 0;
            for (Map.Entry<String, String> field : fields.entrySet()) {
                GridBagConstraints c = new GridBagConstraints();
                c.gridy = row++;
                c.gridx = 0;
                c.anchor = GridBagConstraints.NORTHWEST;
                c.insets = new Insets(0, 0, 11, 16);
                JLabel name = Widgets.Muted(field.getKey());
                add(name, c);
                c.gridx = 1;
                c.weightx = 1;
                c.fill = GridBagConstraints.HORIZONTAL;
                c.insets = new Insets(0, 0, 11, 0);
                JTextArea value = new JTextArea();
                // Setting the text must not scroll the tab to this value
                ((DefaultCaret) value.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
                value.setText(field.getValue());
                value.setEditable(false);
                value.setLineWrap(true);
                value.setOpaque(false);
                value.putClientProperty(FlatClientProperties.STYLE, "font: $Label.font; margin: 0,0,0,0");
                value.setBorder(BorderFactory.createEmptyBorder());
                value.setMinimumSize(new Dimension(1, 1));
                value.getAccessibleContext().setAccessibleName(field.getKey());
                add(value, c);
            }
            GridBagConstraints rest = new GridBagConstraints();
            rest.gridy = row;
            rest.gridwidth = 2;
            rest.weightx = 1;
            rest.weighty = 1;
            rest.anchor = GridBagConstraints.NORTHWEST;
            add(Widgets.Muted(fields.isEmpty() ? none : ""), rest);
            revalidate();
            repaint();
            scrollRectToVisible(new Rectangle(0, 0, 1, 1));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(360, 300);
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return visible.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getPreferredSize().height < getParent().getHeight();
        }
    }
}
