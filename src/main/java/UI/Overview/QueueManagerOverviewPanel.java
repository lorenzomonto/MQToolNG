package UI.Overview;

import MQApi.Overview.HealthCheck;
import MQApi.Overview.HealthCheck.Severity;
import MQApi.Overview.MQFormat;
import MQApi.Overview.QueueManagerHealth;
import MQApi.Overview.QueueManagerOverview;
import MQApi.Overview.QueueManagerOverview.QueueDepth;
import UI.Helpers.IconManager;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import com.ibm.mq.constants.MQConstants;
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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Page shown when a queue manager is selected in the tree: key figures, what needs attention,
 * busiest queues, services, recovery log and key settings.
 */
public class QueueManagerOverviewPanel extends Fluid.Page {

    /** What the page asks the main window to do. */
    public interface Actions {
        void Refresh();
        /** Refresh, with the choice of the automatic refresh. */
        JComponent RefreshButton();
        void ShowProperties();
        void Connect();
        void ShowQueues();
        void ShowChannels();
        void ShowQueue(String queueName);
        void BrowseQueue(String queueName);
        /** The events of the queue manager, read from its event queues: those of the queue first. */
        void ShowEvents(String eventQueue);
        /** The connection settings, to enable TLS. */
        void SetUpTls();
        /** False for a queue manager administered through another one: its messages cannot be read. */
        boolean CanBrowseMessages();
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Actions actions;
    private final IconManager iconManager = new IconManager();
    // Showing the passed checks too; kept on refresh
    private boolean showPassed;
    private String openedFor;
    // Checks whose long detail was opened with "Show all" (by title); kept on refresh
    private final Set<String> openDetails = new HashSet<>();
    private QueueManagerOverview overview;
    private List<HealthCheck> checks;
    private String queueManagerName;

    public QueueManagerOverviewPanel(Actions actions) {
        super(18);
        this.actions = actions;
        setBorder(BorderFactory.createEmptyBorder(20, 24, 24, 24));
    }

    // --- States ---

    public void ShowLoading(String name) {
        showProgress(name, "Loading " + name + "…");
    }

    public void ShowConnecting(String name) {
        showProgress(name, "Connecting to " + name + "…");
    }

    private void showProgress(String name, String text) {
        queueManagerName = name;
        removeAll();
        JPanel center = centered();
        JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        progress.setPreferredSize(new Dimension(200, 4));
        center.add(Widgets.Styled(text, "font: +2"), gbc(0));
        center.add(progress, gbc(1));
        add(center);
        revalidate();
        repaint();
    }

    public void ShowNotConnected(String name, String address) {
        queueManagerName = name;
        removeAll();
        JPanel center = centered();
        JLabel icon = new JLabel(IconManager.InColor(iconManager.QueueMgrDisconnectedIcon(), Widgets.Muted("").getForeground()));
        center.add(Widgets.Styled(name, "font: bold +6"), gbc(0));
        center.add(Widgets.Muted(address + " · not connected"), gbc(1));
        JButton connect = new JButton("Connect", iconManager.ConnectIcon());
        connect.addActionListener(e -> actions.Connect());
        GridBagConstraints c = gbc(2);
        c.insets = new Insets(16, 0, 0, 0);
        center.add(connect, c);
        add(center);
        revalidate();
        repaint();
    }

    public void ShowError(String name, String message) {
        queueManagerName = name;
        removeAll();
        JPanel center = centered();
        center.add(Widgets.Styled("The information of " + name + " could not be read", "font: bold +2"), gbc(0));
        center.add(Widgets.Muted(message), gbc(1));
        JButton retry = new JButton("Try again", iconManager.RefreshIcon());
        retry.addActionListener(e -> actions.Refresh());
        GridBagConstraints c = gbc(2);
        c.insets = new Insets(16, 0, 0, 0);
        center.add(retry, c);
        add(center);
        revalidate();
        repaint();
    }

    public void ShowOverview(String name, QueueManagerOverview overview) {
        this.queueManagerName = name;
        this.overview = overview;
        this.checks = QueueManagerHealth.Evaluate(overview);
        if (!name.equals(openedFor)) {
            showPassed = false;
            openDetails.clear();
            openedFor = name;
        }
        rebuild();
    }

    private void rebuild() {
        removeAll();
        add(header());
        add(keyFigures());
        Fluid.Columns middle = new Fluid.Columns(380, 28, true);
        middle.add(attention());
        middle.add(topQueues());
        add(middle);
        Fluid.Columns facts = new Fluid.Columns(250, 28, true);
        facts.setBorder(new Widgets.TopLine("App.line", 16, 0));
        facts.add(services());
        facts.add(log());
        facts.add(settings());
        add(facts);
        add(footer());
        revalidate();
        repaint();
    }

    // --- Sections ---

    private JComponent header() {
        Fluid.Stack titles = new Fluid.Stack(4);
        JPanel nameRow = new JPanel();
        nameRow.setOpaque(false);
        nameRow.setLayout(new BoxLayout(nameRow, BoxLayout.X_AXIS));
        nameRow.add(Widgets.Styled(queueManagerName, "font: bold +9"));
        Integer status = overview.StatusInt(MQConstants.MQIACF_Q_MGR_STATUS);
        if (status != null) {
            boolean running = status == MQConstants.MQQMSTA_RUNNING;
            nameRow.add(Box.createHorizontalStrut(12));
            nameRow.add(new Widgets.Pill(MQFormat.Constant(status, "MQQMSTA_"), running ? Widgets.GREEN : Widgets.ORANGE, false));
        }
        long problems = QueueManagerHealth.Count(checks, Severity.PROBLEM);
        if (problems > 0) {
            nameRow.add(Box.createHorizontalStrut(8));
            nameRow.add(new Widgets.Pill(problems + (problems == 1 ? " problem" : " problems"), Widgets.RED, false));
        }
        titles.add(nameRow);
        titles.add(new Fluid.Text(subtitle()));

        List<JComponent> buttonList = new ArrayList<>();
        if (actions.CanBrowseMessages()) {
            buttonList.add(Widgets.Button("Events", () -> actions.ShowEvents(null)));
        }
        buttonList.add(Widgets.Button("Properties", actions::ShowProperties));
        buttonList.add(actions.RefreshButton());
        JPanel buttons = Widgets.ButtonRow(buttonList.toArray(new JComponent[0]));
        return new Fluid.Row(8, null, titles, buttons);
    }

    private String subtitle() {
        StringBuilder text = new StringBuilder();
        String version = MQFormat.Version(overview.ConfigText(MQConstants.MQCA_VERSION));
        if (version != null) {
            text.append("IBM MQ ").append(version);
        }
        Integer platform = overview.ConfigInt(MQConstants.MQIA_PLATFORM);
        if (platform != null) {
            text.append(" · ").append(MQFormat.Platform(platform));
        }
        String host = overview.StatusText(MQConstants.MQCACF_HOST_NAME);
        if (host != null && !host.isEmpty()) {
            text.append(" · host ").append(host);
        }
        String started = MQFormat.DateTime(overview.StatusText(MQConstants.MQCACF_Q_MGR_START_DATE), overview.StatusText(MQConstants.MQCACF_Q_MGR_START_TIME));
        if (!started.isEmpty()) {
            text.append(" · since ").append(started);
        }
        if (overview.Encrypted != null) {
            text.append(overview.Encrypted ? " · TLS" : " · not encrypted");
        }
        return text.toString();
    }

    private JComponent keyFigures() {
        Strip figures = new Strip();
        figures.add(figure("Messages", count(overview.LocalQueues < 0 ? -1 : overview.ApplicationMessages), null,
                "in " + MQFormat.Number(overview.ApplicationQueuesWithMessages) + (overview.ApplicationQueuesWithMessages == 1 ? " queue" : " queues"),
                actions::ShowQueues));
        figures.add(figure("Local queues", count(overview.LocalQueues), null,
                overview.LocalQueues < 0 ? "not available" : "system queues included", actions::ShowQueues));
        long notRunning = QueueManagersPanel.ChannelsDown(overview);
        figures.add(figure("Channels running", QueueManagersPanel.Channels(overview), notRunning > 0 ? Widgets.RED : null,
                notRunning == 0 ? "none retrying or stopped" : notRunning + " retrying or stopped", actions::ShowChannels));
        QueueDepth dlq = overview.DeadLetterQueue;
        String dlqName = overview.ConfigText(MQConstants.MQCA_DEAD_LETTER_Q_NAME);
        boolean deadLetters = dlq != null && dlq.Current > 0;
        figures.add(figure("Dead letters", dlq == null ? "–" : MQFormat.Number(dlq.Current), deadLetters ? Widgets.ORANGE : null,
                dlqName == null || dlqName.isEmpty() ? "no dead-letter queue" : dlqName,
                dlq == null ? null : deadLetters && actions.CanBrowseMessages() ? () -> actions.BrowseQueue(dlqName) : () -> actions.ShowQueue(dlqName)));
        Integer connections = overview.StatusInt(MQConstants.MQIACF_CONNECTION_COUNT);
        Integer maxHandles = overview.ConfigInt(MQConstants.MQIA_MAX_HANDLES);
        figures.add(figure("Connections", connections == null ? "–" : MQFormat.Number(connections), null,
                maxHandles == null ? "" : "max handles " + MQFormat.Number(maxHandles), null));
        return figures;
    }

    private static String count(int value) {
        return value < 0 ? "–" : MQFormat.Number(value);
    }

    /** One box for all the key figures, with a line between them. */
    private static class Strip extends Fluid.Columns {
        Strip() {
            super(150, 1, true);
            setBorder(BorderFactory.createEmptyBorder(1, 1, 1, 1));
        }

        @Override
        protected void paintChildren(Graphics g) {
            super.paintChildren(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(UIManager.getColor("App.softLine"));
            for (Component cell : getComponents()) {
                if (cell.getX() > 1) {
                    g2.fillRect(cell.getX() - 1, cell.getY(), 1, cell.getHeight());
                }
                if (cell.getY() > 1) {
                    g2.fillRect(cell.getX() - 1, cell.getY() - 1, cell.getWidth() + 1, 1);
                }
            }
            g2.setColor(UIManager.getColor("App.line"));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, 20, 20));
            g2.dispose();
        }
    }

    /** Key figure: title, the value (in valueColor when it signals a problem), a detail line; a click opens what it counts. */
    private static JComponent figure(String title, String value, Color valueColor, String detail, Runnable open) {
        Fluid.Stack figure = new Fluid.Stack(2);
        figure.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        figure.add(Widgets.Muted(title));
        JLabel valueLabel = Widgets.Styled(value, "font: bold +11");
        if (valueColor != null) {
            Widgets.SetInk(valueLabel, valueColor);
        }
        figure.add(valueLabel);
        figure.add(Widgets.Styled(detail.isEmpty() ? " " : detail, "font: -1; foreground: $Label.disabledForeground"));
        figure.setToolTipText(title + ": " + value + (detail.isEmpty() ? "" : " · " + detail));
        if (open != null) {
            onClick(figure, open);
        }
        return figure;
    }

    private static void onClick(JComponent component, Runnable action) {
        component.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        component.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isLeftMouseButton(e) && component.contains(e.getPoint())) {
                    action.run();
                }
            }
        });
    }

    private static Fluid.Stack section(String title, String style) {
        Fluid.Stack section = new Fluid.Stack(0);
        JLabel heading = Widgets.Styled(title, style);
        heading.setBorder(BorderFactory.createEmptyBorder(0, 0, 9, 0));
        section.add(heading);
        return section;
    }

    private JComponent attention() {
        Fluid.Stack section = section("Needs attention", "font: bold +2");
        AttentionList list = new AttentionList(openDetails);
        List<HealthCheck> visible = checks.stream()
                .filter(c -> showPassed || c.Level != Severity.OK)
                .collect(Collectors.toList());
        if (visible.isEmpty()) {
            list.AddRow(Severity.OK, "Everything looks fine", null, null);
        }
        for (HealthCheck check : visible) {
            list.AddRow(check.Level, check.Title, check.Detail, actionFor(check));
        }
        section.add(list);
        long passed = QueueManagerHealth.Count(checks, Severity.OK);
        if (passed > 0) {
            JButton toggle = Widgets.Link(passed + (passed == 1 ? " check" : " checks") + " passed · " + (showPassed ? "hide" : "show"), () -> {
                showPassed = !showPassed;
                rebuild();
            });
            toggle.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground; margin: 0,0,0,0; borderWidth: 0; focusWidth: 0; innerFocusWidth: 0");
            toggle.setHorizontalAlignment(SwingConstants.LEADING);
            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setBorder(new Widgets.TopLine("App.softLine", 6, 0));
            row.add(toggle, BorderLayout.WEST);
            section.add(row);
        }
        return section;
    }

    private JButton actionFor(HealthCheck check) {
        switch (check.Action) {
            case SHOW_QUEUE:
                return Widgets.Link("Show queue", () -> actions.ShowQueue(check.Target));
            case BROWSE_QUEUE:
                return actions.CanBrowseMessages() ? Widgets.Link("Browse", () -> actions.BrowseQueue(check.Target))
                        : Widgets.Link("Show queue", () -> actions.ShowQueue(check.Target));
            case SHOW_EVENTS:
                return actions.CanBrowseMessages() ? Widgets.Link("Show events", () -> actions.ShowEvents(check.Target)) : null;
            case SHOW_CHANNELS:
                return Widgets.Link("Show channels", actions::ShowChannels);
            case SET_UP_TLS:
                return Widgets.Link("Set up TLS", actions::SetUpTls);
            default:
                return null;
        }
    }

    private JComponent topQueues() {
        Fluid.Stack section = section("Fullest queues", "font: bold +2");
        if (overview.TopQueues.isEmpty()) {
            section.add(Widgets.Muted(overview.LocalQueues < 0 ? "Not available" : "No messages in application queues"));
        }
        for (QueueDepth queue : overview.TopQueues) {
            JPanel right = new JPanel(new BorderLayout(12, 0));
            right.setOpaque(false);
            Widgets.FillBar bar = new Widgets.FillBar(queue.Fill(), Widgets.FillColor(queue.Percent()), 6);
            bar.setPreferredSize(new Dimension(UIScale.scale(120), 20));
            right.add(bar, BorderLayout.CENTER);
            JLabel depth = new JLabel(MQFormat.Number(queue.Current) + " / " + MQFormat.Number(queue.Max), SwingConstants.TRAILING);
            depth.setPreferredSize(new Dimension(Math.max(UIScale.scale(96), depth.getPreferredSize().width), 20));
            right.add(depth, BorderLayout.EAST);
            Fluid.Row row = new Fluid.Row(12, null, new JLabel(queue.Name), right);
            row.setBorder(new Widgets.TopLine("App.softLine", 9, 9));
            row.setToolTipText(queue.Name + ": " + queue.Percent() + "% full");
            onClick(row, () -> actions.ShowQueue(queue.Name));
            section.add(row);
        }
        return section;
    }

    private JComponent services() {
        Fluid.Stack section = section("Services", "font: bold");
        Widgets.KeyValueGrid grid = new Widgets.KeyValueGrid();
        addService(grid, "Command server", overview.StatusInt(MQConstants.MQIACF_CMD_SERVER_STATUS));
        addService(grid, "Channel initiator", overview.StatusInt(MQConstants.MQIACF_CHINIT_STATUS));
        for (QueueManagerOverview.Listener listener : overview.Listeners) {
            addService(grid, "Listener " + (listener.Port != null ? "port " + listener.Port : listener.Name), listener.Status);
        }
        section.add(grid.getComponentCount() == 0 ? Widgets.Muted("Not available") : grid);
        return section;
    }

    private static void addService(Widgets.KeyValueGrid grid, String name, Integer status) {
        if (status == null) {
            return;
        }
        boolean running = status == MQConstants.MQSVC_STATUS_RUNNING;
        JLabel key = Widgets.Muted(name);
        key.setIcon(new Widgets.Dot(running ? Widgets.GREEN : Widgets.RED, 10));
        key.setIconTextGap(8);
        JLabel value = new JLabel(MQFormat.Constant(status, "MQSVC_STATUS_"), SwingConstants.TRAILING);
        value.putClientProperty(FlatClientProperties.STYLE, "font: bold");
        Widgets.SetInk(value, running ? Widgets.GREEN : Widgets.RED);
        grid.Add(key, value);
    }

    private JComponent log() {
        Fluid.Stack section = section("Recovery log", "font: bold");
        Integer inUse = overview.StatusInt(MQConstants.MQIACF_LOG_IN_USE);
        if (inUse == null || inUse < 0) {
            section.add(Widgets.Muted("Not available"));
            return section;
        }
        Widgets.KeyValueGrid grid = new Widgets.KeyValueGrid();
        JLabel value = new JLabel(inUse + "%", SwingConstants.TRAILING);
        if (inUse > QueueManagerHealth.LOG_WARNING_PERCENT) {
            value.putClientProperty(FlatClientProperties.STYLE, "font: bold");
            Widgets.SetInk(value, Widgets.ORANGE);
        }
        grid.Add("In use", value);
        grid.Add("Type", MQFormat.Constant(overview.StatusInt(MQConstants.MQIACF_LOG_TYPE), "MQLOGTYPE_"));
        Integer diskInUse = overview.StatusInt(MQConstants.MQIACF_LOG_FS_IN_USE);
        if (diskInUse != null && diskInUse >= 0) {
            grid.Add("Disk free", (100 - diskInUse) + "%");
        }
        Integer primary = overview.StatusInt(MQConstants.MQIACF_LOG_PRIMARIES);
        Integer secondary = overview.StatusInt(MQConstants.MQIACF_LOG_SECONDARIES);
        if (primary != null && secondary != null) {
            grid.Add("Primary / secondary", primary + " / " + secondary + " extents");
        }
        Integer extent = overview.StatusInt(MQConstants.MQIACF_LOG_EXTENT_SIZE);
        if (extent != null) {
            grid.Add("Extent size", MQFormat.Number(extent) + " pages");
        }
        section.add(grid);
        return section;
    }

    private JComponent settings() {
        Fluid.Stack section = section("Key settings", "font: bold");
        Widgets.KeyValueGrid grid = new Widgets.KeyValueGrid();
        grid.Add("Dead-letter queue", MQFormat.Text(overview.ConfigText(MQConstants.MQCA_DEAD_LETTER_Q_NAME)));
        Integer ccsid = overview.ConfigInt(MQConstants.MQIA_CODED_CHAR_SET_ID);
        if (ccsid != null) {
            grid.Add("CCSID", ccsid == 1208 ? "1208 (UTF-8)" : String.valueOf(ccsid));
        }
        Integer maxLength = overview.ConfigInt(MQConstants.MQIA_MAX_MSG_LENGTH);
        if (maxLength != null) {
            grid.Add("Max message length", maxLength % (1024 * 1024) == 0 ? (maxLength / (1024 * 1024)) + " MB" : MQFormat.Number(maxLength) + " bytes");
        }
        Integer channelAuth = overview.ConfigInt(MQConstants.MQIA_CHLAUTH_RECORDS);
        if (channelAuth != null) {
            String rules = overview.ChannelAuthRules >= 0 ? " · " + overview.ChannelAuthRules + " rules" : "";
            grid.Add("Channel auth", MQFormat.Constant(channelAuth, "MQCHLA_") + rules);
        }
        grid.Add("Connection auth", MQFormat.Text(overview.ConfigText(MQConstants.MQCA_CONN_AUTH)));
        String repository = overview.ConfigText(MQConstants.MQCA_REPOSITORY_NAME);
        grid.Add("Cluster", repository == null || repository.isEmpty() ? "Not a repository" : "Repository for " + repository);
        section.add(grid);
        return section;
    }

    private JComponent footer() {
        String text = "Updated " + overview.LoadedAt.format(TIME);
        if (!overview.Errors.isEmpty()) {
            text += " · not available: " + overview.Errors.entrySet().stream()
                    .map(e -> e.getKey() + " (" + e.getValue() + ")").collect(Collectors.joining(", "));
        }
        Fluid.Text footer = new Fluid.Text(text);
        footer.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $Label.disabledForeground");
        return footer;
    }

    // --- Layout helpers ---

    private static JPanel centered() {
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(120, 0, 0, 0));
        return center;
    }

    private static GridBagConstraints gbc(int row) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = row;
        c.insets = new Insets(4, 0, 4, 0);
        return c;
    }
}
