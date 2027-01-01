package UI.Overview;

import MQApi.Overview.HealthCheck;
import MQApi.Overview.HealthCheck.Severity;
import MQApi.Overview.MQFormat;
import MQApi.Overview.QueueManagerHealth;
import MQApi.Overview.QueueManagerOverview;
import UI.Helpers.IconManager;
import UI.Models.QueueManagerSummary;
import UI.Models.TreeNodeObject;
import UI.Models.TreeNodeObject.TreeNodeObjectType;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import com.ibm.mq.constants.MQConstants;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.tree.DefaultMutableTreeNode;

/**
 * Start page: a card for each connected queue manager, what needs attention on all of them, and the
 * queue managers that are not connected.
 */
public class QueueManagersPanel extends Fluid.Page {

    /** What the page asks the main window to do, on the queue manager of a node of the list. */
    public interface Actions {
        JComponent RefreshButton();
        void Add();
        void Connect(DefaultMutableTreeNode node);
        void Edit(DefaultMutableTreeNode node);
        /** Opens the queue manager page or one of its lists. */
        void Open(DefaultMutableTreeNode node, TreeNodeObjectType type);
        void ShowQueue(DefaultMutableTreeNode node, String queueName);
        void BrowseQueue(DefaultMutableTreeNode node, String queueName);
        void ShowEvents(DefaultMutableTreeNode node, String eventQueue);
        boolean CanBrowseMessages(DefaultMutableTreeNode node);
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter STARTED = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH);

    private final Actions actions;
    private final JLabel subtitle = Widgets.Muted("");
    private final Fluid.Columns cards = new Fluid.Columns(290, 16, false);
    private final Fluid.Stack attention = new Fluid.Stack(0);
    private final Fluid.Stack notConnected = new Fluid.Stack(0);
    private final Fluid.Stack notConnectedRows = new Fluid.Stack(0);
    private final JLabel notConnectedCount = Widgets.Muted("");
    private final JTextField filterField = new JTextField();
    private final JLabel empty = Widgets.Muted("No queue manager yet. Add one, or import them from MQ Explorer (File menu).");
    private List<DefaultMutableTreeNode> nodes = new ArrayList<>();

    public QueueManagersPanel(Actions actions) {
        super(22);
        this.actions = actions;
        setBorder(BorderFactory.createEmptyBorder(20, 24, 24, 24));

        Fluid.Stack titles = new Fluid.Stack(4);
        titles.add(Widgets.Styled("Queue managers", "font: bold +9"));
        titles.add(subtitle);
        add(new Fluid.Row(8, null, titles, Widgets.ButtonRow(actions.RefreshButton(), Widgets.Primary("Add queue manager", actions::Add))));
        add(empty);
        add(cards);
        add(attention);

        filterField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Filter by name or address");
        filterField.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, new IconManager().SearchIcon());
        filterField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        filterField.setPreferredSize(UIScale.scale(new Dimension(220, 32)));
        filterField.registerKeyboardAction(e -> filterField.setText(""), KeyStroke.getKeyStroke("ESCAPE"), WHEN_FOCUSED);
        filterField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                updateNotConnected();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                updateNotConnected();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.X_AXIS));
        heading.add(heading("Not connected"));
        heading.add(Box.createHorizontalStrut(8));
        heading.add(notConnectedCount);
        Fluid.Row headingRow = new Fluid.Row(8, null, heading, filterField);
        headingRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        notConnected.add(headingRow);
        notConnected.add(notConnectedRows);
        add(notConnected);
    }

    private static JLabel heading(String text) {
        return Widgets.Styled(text, "font: bold +2");
    }

    /** Shows the state of the queue managers (every node, in the order of the page). */
    public void Show(List<DefaultMutableTreeNode> nodes) {
        this.nodes = nodes;
        List<DefaultMutableTreeNode> connected = nodes.stream().filter(n -> object(n).IsConnected()).collect(Collectors.toList());
        LocalDateTime updated = connected.stream().map(n -> object(n).Summary).filter(s -> s != null)
                .map(s -> s.Overview.LoadedAt).filter(t -> t != null).max(LocalDateTime::compareTo).orElse(null);
        subtitle.setText(connected.size() + " of " + nodes.size() + " connected"
                + (updated == null ? "" : " · updated " + updated.format(TIME)));
        empty.setVisible(nodes.isEmpty());
        cards.removeAll();
        for (DefaultMutableTreeNode node : connected) {
            cards.add(card(node));
        }
        cards.setVisible(!connected.isEmpty());
        updateAttention(connected);
        updateNotConnected();
        revalidate();
        repaint();
    }

    private static TreeNodeObject object(DefaultMutableTreeNode node) {
        return (TreeNodeObject) node.getUserObject();
    }

    // --- Connected queue managers ---

    private JComponent card(DefaultMutableTreeNode node) {
        TreeNodeObject object = object(node);
        QueueManagerSummary summary = object.Summary;
        boolean available = summary != null && summary.IsAvailable();
        Fluid.Stack content = new Fluid.Stack(12);
        Fluid.Stack names = new Fluid.Stack(2);
        JLabel name = Widgets.Styled(object.Name, "font: bold +3");
        names.add(name);
        names.add(Widgets.Muted(object.ConnectionDetail.Address()));
        content.add(new Fluid.Row(10, null, names, available ? state(summary.Checks) : null));

        Fluid.Columns figures = new Fluid.Columns(70, 12, true);
        QueueManagerOverview overview = available ? summary.Overview : null;
        boolean problem = available && ChannelsDown(overview) > 0;
        figures.add(figure(available && overview.LocalQueues >= 0 ? MQFormat.Number(overview.ApplicationMessages) : "–", "messages", false));
        figures.add(figure(available ? Channels(overview) : "–", "channels up", problem));
        Integer connections = available ? overview.StatusInt(MQConstants.MQIACF_CONNECTION_COUNT) : null;
        figures.add(figure(connections == null ? "–" : MQFormat.Number(connections), "connections", false));
        content.add(figures);

        String note = summary == null ? "Loading…" : available ? description(summary)
                : "Could not be read: " + String.join(", ", summary.Overview.Errors.values());
        content.add(Widgets.Styled(note, "font: -1; foreground: $Label.disabledForeground"));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(0, -8, 0, 0));
        buttons.add(Widgets.Button("Overview", () -> actions.Open(node, TreeNodeObjectType.QueueManager)));
        buttons.add(Widgets.Button("Queues", () -> actions.Open(node, TreeNodeObjectType.Queues)));
        buttons.add(Widgets.Button("Channels", () -> actions.Open(node, TreeNodeObjectType.Channel)));
        content.add(buttons);
        for (Component button : buttons.getComponents()) {
            // Smaller than in a header, so that the three fit in the card
            ((JComponent) button).putClientProperty(FlatClientProperties.STYLE, "margin: 4,12,4,12");
        }
        return new FluidCard(content);
    }

    /** Card whose height follows its width. */
    private static class FluidCard extends Widgets.Card implements Fluid.HeightForWidth {
        private final Fluid.Stack content;

        FluidCard(Fluid.Stack content) {
            this.content = content;
            add(content);
        }

        @Override
        public int HeightFor(int width) {
            java.awt.Insets insets = getInsets();
            return content.HeightFor(width - insets.left - insets.right) + insets.top + insets.bottom;
        }
    }

    /** "3 problems", "1 warning" or "All good". */
    private static JLabel state(List<HealthCheck> checks) {
        long problems = QueueManagerHealth.Count(checks, Severity.PROBLEM);
        long warnings = QueueManagerHealth.Count(checks, Severity.WARNING);
        if (problems > 0) {
            return new Widgets.Pill(problems + (problems == 1 ? " problem" : " problems"), Widgets.RED, false);
        }
        return warnings > 0 ? new Widgets.Pill(warnings + (warnings == 1 ? " warning" : " warnings"), Widgets.ORANGE, false)
                : new Widgets.Pill("All good", Widgets.GREEN, false);
    }

    static long ChannelsDown(QueueManagerOverview overview) {
        return overview.ChannelStatus.values().stream()
                .filter(s -> s == MQConstants.MQCHS_RETRYING || s == MQConstants.MQCHS_STOPPED).count();
    }

    /** "1 / 9": the running channels of the defined ones. */
    static String Channels(QueueManagerOverview overview) {
        if (overview.Errors.containsKey("Channel status")) {
            return "–";
        }
        return MQFormat.Number(overview.RunningChannels()) + (overview.DefinedChannels < 0 ? "" : " / " + MQFormat.Number(overview.DefinedChannels));
    }

    private static JComponent figure(String value, String text, boolean problem) {
        Fluid.Stack figure = new Fluid.Stack(1);
        JLabel valueLabel = Widgets.Styled(value, "font: bold +9");
        if (problem) {
            Widgets.SetInk(valueLabel, Widgets.RED);
        }
        figure.add(valueLabel);
        figure.add(Widgets.Styled(text, "font: -1; foreground: $Label.disabledForeground"));
        return figure;
    }

    // "IBM MQ 9.4 · running since 30 Dec, 20:01"
    private static String description(QueueManagerSummary summary) {
        LocalDateTime started = MQFormat.ParseDateTime(summary.Overview.StatusText(MQConstants.MQCACF_Q_MGR_START_DATE),
                summary.Overview.StatusText(MQConstants.MQCACF_Q_MGR_START_TIME));
        String version = summary.Version == null ? "" : "IBM MQ " + summary.Version;
        String since = started == null ? "" : "running since " + started.format(STARTED);
        return version + (version.isEmpty() || since.isEmpty() ? "" : " · ") + since;
    }

    // --- Needs attention ---

    private void updateAttention(List<DefaultMutableTreeNode> connected) {
        attention.removeAll();
        attention.add(heading("Needs attention"));
        attention.add(Widgets.Spacer(8));
        boolean loading = false;
        int count = 0;
        for (Severity severity : new Severity[]{Severity.PROBLEM, Severity.WARNING}) {
            for (DefaultMutableTreeNode node : connected) {
                QueueManagerSummary summary = object(node).Summary;
                if (summary == null) {
                    loading = true;
                    continue;
                }
                for (HealthCheck check : summary.Checks) {
                    if (check.Level == severity) {
                        attention.add(attentionRow(node, check));
                        count++;
                    }
                }
            }
        }
        if (count == 0) {
            attention.add(Widgets.Muted(loading ? "Loading…" : "Nothing on the connected queue managers"));
        }
        attention.setVisible(!connected.isEmpty());
    }

    private JComponent attentionRow(DefaultMutableTreeNode node, HealthCheck check) {
        boolean critical = check.Level == Severity.PROBLEM;
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        left.setOpaque(false);
        JPanel pill = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        pill.setOpaque(false);
        pill.add(new Widgets.Pill(critical ? "Critical" : "Warning", critical ? Widgets.RED : Widgets.ORANGE, false));
        fixedWidth(pill, 84);
        left.add(pill);
        JLabel name = Widgets.Styled(object(node).Name, "font: bold");
        name.setBorder(BorderFactory.createEmptyBorder(1, 0, 0, 0));
        name.setToolTipText(object(node).Name);
        fixedWidth(name, Math.max(72, Math.min(160, nameWidth())));
        left.add(name);
        String detail = check.Detail == null ? "" : ": " + check.Detail;
        String text = check.Title + detail;
        Fluid.Text message = new Fluid.Text(text.length() > 220 ? text.substring(0, 219) + "…" : text);
        message.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.foreground");
        Fluid.Row row = new Fluid.Row(12, left, message, link(node, check));
        row.setBorder(new Widgets.TopLine("App.softLine", 8, 8));
        return row;
    }

    // Width of the longest name, to align the texts after it
    private int nameWidth() {
        JLabel label = Widgets.Styled("", "font: bold");
        int width = 0;
        for (DefaultMutableTreeNode node : nodes) {
            if (object(node).IsConnected()) {
                label.setText(object(node).Name);
                width = Math.max(width, label.getPreferredSize().width);
            }
        }
        return width + 4;
    }

    private static void fixedWidth(JComponent component, int width) {
        component.setPreferredSize(new Dimension(UIScale.scale(width), component.getPreferredSize().height));
    }

    private JButton link(DefaultMutableTreeNode node, HealthCheck check) {
        switch (check.Action) {
            case SHOW_CHANNELS:
                return Widgets.Link("Show channels", () -> actions.Open(node, TreeNodeObjectType.Channel));
            case SHOW_QUEUE:
                return Widgets.Link("Show queue", () -> actions.ShowQueue(node, check.Target));
            case BROWSE_QUEUE:
                return actions.CanBrowseMessages(node) ? Widgets.Link("Browse", () -> actions.BrowseQueue(node, check.Target))
                        : Widgets.Link("Show queue", () -> actions.ShowQueue(node, check.Target));
            case SHOW_EVENTS:
                return actions.CanBrowseMessages(node) ? Widgets.Link("Show events", () -> actions.ShowEvents(node, check.Target)) : null;
            default:
                return Widgets.Link("Show details", () -> actions.Open(node, TreeNodeObjectType.QueueManager));
        }
    }

    // --- Not connected queue managers ---

    private void updateNotConnected() {
        String filter = filterField.getText().trim().toLowerCase(Locale.ROOT);
        notConnectedRows.removeAll();
        int total = 0;
        int shown = 0;
        for (DefaultMutableTreeNode node : nodes) {
            TreeNodeObject object = object(node);
            if (object.IsConnected()) {
                continue;
            }
            total++;
            if (String.valueOf(object.Name).toLowerCase(Locale.ROOT).contains(filter)
                    || object.ConnectionDetail.Address().toLowerCase(Locale.ROOT).contains(filter)) {
                shown++;
                notConnectedRows.add(notConnectedRow(node));
            }
        }
        if (shown == 0) {
            notConnectedRows.add(Widgets.Muted("No queue manager matches this filter."));
        }
        notConnectedCount.setText(filter.isEmpty() ? String.valueOf(total) : shown + " of " + total);
        notConnected.setVisible(total > 0);
        notConnected.revalidate();
        notConnected.repaint();
    }

    private JComponent notConnectedRow(DefaultMutableTreeNode node) {
        TreeNodeObject object = object(node);
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        left.setOpaque(false);
        JLabel name = new JLabel(object.Name);
        name.setToolTipText(object.Name);
        fixedWidth(name, 150);
        JLabel address = Widgets.Muted(object.ConnectionDetail.Address());
        address.setToolTipText(object.ConnectionDetail.Address());
        fixedWidth(address, 200);
        left.add(name);
        left.add(address);
        JLabel state = new JLabel(object.Connecting ? "Connecting…" : object.LastError != null ? "Last attempt: " + object.LastError : "");
        state.setToolTipText(object.LastError);
        if (object.Connecting) {
            state.putClientProperty(FlatClientProperties.STYLE, "foreground: $App.linkForeground");
        } else {
            Widgets.SetInk(state, Widgets.ORANGE);
        }
        JPanel links = new JPanel(new FlowLayout(FlowLayout.TRAILING, 16, 0));
        links.setOpaque(false);
        JButton edit = Widgets.Link("Edit", () -> actions.Edit(node));
        JButton connect = Widgets.Link("Connect", () -> actions.Connect(node));
        connect.setFont(connect.getFont().deriveFont(java.awt.Font.BOLD));
        for (JButton button : new JButton[]{edit, connect}) {
            button.setEnabled(!object.Connecting);
            button.setHorizontalAlignment(SwingConstants.TRAILING);
            links.add(button);
        }
        Fluid.Row row = new Fluid.Row(0, left, state, links);
        row.setBorder(new Widgets.TopLine("App.softLine", 7, 7));
        return row;
    }
}
