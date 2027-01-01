/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package UI;

import MQApi.Connection.MQConnection;
import MQApi.Connection.SecurePasswordStore;
import MQApi.Connection.TlsSettings;
import MQApi.Connection.SessionPasswords;
import UI.Dialogs.PasswordPrompt;
import MQApi.Enums.ChannelType;
import MQApi.Enums.MQObjectType;
import MQApi.Enums.QueueType;
import MQApi.Enums.StatusType;
import MQApi.Logs.LogWriter;
import MQApi.MQTest;
import MQApi.Models.Query.ConnectionDetailModel;
import MQApi.PCF.MQPCF;
import MQApi.QueryModel.MQCommandResult;
import MQApi.QueryModel.MQSubListResult;
import MQApi.TextWriter;
import MQApi.Utilities.MQUtility;
import Tasks.*;
import Tasks.TaskInterface.StopableTask;
import UI.Dialogs.BackupRestoreMessageDialog;
import UI.Dialogs.BrowseMessageDialog;
import UI.Dialogs.ChannelProperitiesDialog;
import UI.Dialogs.StatusDialog;
import UI.Dialogs.ClearMessagesDialog;
import UI.Dialogs.DialogFactory;
import UI.Dialogs.HelpDialog;
import UI.Dialogs.MessageEditDialog;
import UI.Dialogs.QueueMonitorDialog;
import UI.Helpers.*;
import UI.Models.*;
import UI.Misc.CustomTableCellRender;
import UI.Misc.CustomTreeCellRenderer;
import UI.Dialogs.QueueProperitiesDialog;
import UI.Dialogs.ResetChannelDialog;
import UI.Dialogs.ResolveChannelDialog;
import UI.Dialogs.StopChannelDialog;
import UI.Misc.CustomTreeRender;
import UI.Misc.ExceptionHandler;
import UI.Misc.RefreshSplitButton;
import UI.ReferenceObjects.ToolStatusReference;
import com.ibm.mq.MQException;
import com.ibm.mq.MQQueueManager;
import java.awt.Color;
import java.awt.ComponentOrientation;
import java.awt.Dimension;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Timer;
import java.util.TimerTask;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JDialog;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.tree.DefaultMutableTreeNode;
import java.awt.Cursor;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;
import javax.swing.JButton;
import MQApi.Overview.QueueManagerOverview;
import UI.Overview.QueueManagerOverviewPanel;
import UI.Overview.QueueManagerPropertiesDialog;
import UI.Overview.QueueManagersPanel;
import javax.swing.BorderFactory;
import javax.swing.Box;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.fonts.inter.FlatInterFont;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.tree.TreePath;
import javax.swing.JFileChooser;
import javax.swing.JMenu;
import com.formdev.flatlaf.FlatDarculaLaf;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatIntelliJLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.themes.FlatMacDarkLaf;
import com.formdev.flatlaf.themes.FlatMacLightLaf;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.SwingUtilities;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.filechooser.FileFilter;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 *
 * @author jzhou
 */
public class MainWindow extends javax.swing.JFrame {

    /**
     * Creates new form MainWindow
     */
    ToolStatusReference chToolRef = new ToolStatusReference();
    private ArrayList<ConnectionDetailModel> ConnectionDetailModels;
    private final String SettingFilePath = "ConnectionSettings.xml";
    private boolean queueManagerEditPanelEditMode = false;
    //private Timer timer;
    IconManager iconManager = new IconManager();
    private String activedSearchString = "";
    StopableTask CurrentUpdateTask= null;
    private SettingsModel settingsModel = new SettingsModel();
    private final Set<DefaultMutableTreeNode> connectingNodes = new HashSet<DefaultMutableTreeNode>();
    private final javax.swing.JLabel ContentTitleLabel = new javax.swing.JLabel();
    private final UI.Dialogs.TlsSettingsPanel tlsSettingsPanel = new UI.Dialogs.TlsSettingsPanel();
    // For queue managers that do not check the password of the user: it is never asked
    private final javax.swing.JCheckBox NoPasswordCheckBox = new javax.swing.JCheckBox("No password: send only the user");
    // Connect directly, or through a queue manager already configured (like MQ Explorer)
    private final javax.swing.JComboBox<ViaChoice> ViaComboBox = new javax.swing.JComboBox<>();
    private final javax.swing.JLabel ViaHintLabel = new javax.swing.JLabel();
    // Rows of the dialog for the direct connection settings, hidden when connecting through another queue manager
    private final java.util.List<java.awt.Component> directConnectionRows = new ArrayList<>();
    private final java.util.List<java.awt.Component> viaRows = new ArrayList<>();

    /** An entry of the Connect list: directly (no connection) or through a direct connection. */
    private static class ViaChoice {
        final ConnectionDetailModel Connection;

        ViaChoice(ConnectionDetailModel connection){
            Connection = connection;
        }

        @Override
        public String toString(){
            return Connection == null ? "Directly"
                    : "Through " + Connection.QueueManager + " (" + Connection.Host + ":" + Connection.Port + ")";
        }
    }
    // Queue manager page, shown in place of the table when a queue manager is selected
    // Shown at the top of the window when a new version is available
    private final UI.Misc.UpdateBanner updateBanner = new UI.Misc.UpdateBanner(version -> {
        settingsModel.SkippedVersion = version;
        XMLHelper.WriteSettingModelToXml(settingsModel);
    });
    private final javax.swing.JCheckBoxMenuItem checkUpdatesMenuItem = new javax.swing.JCheckBoxMenuItem("Check for updates at startup");
    private final QueueManagerOverviewPanel overviewPanel = new QueueManagerOverviewPanel(new OverviewActions());
    // Around the scroll pane of the main page
    private final UI.Misc.LoadingLayer loadingLayer = new UI.Misc.LoadingLayer();
    // The node whose list is in the table; null when the table is empty
    private DefaultMutableTreeNode listNode;
    private boolean listLoading;
    // Counts, badges and quick actions drawn over the queue manager list
    private final UI.Misc.QueueManagerTreeLayer treeLayer = new UI.Misc.QueueManagerTreeLayer(new TreeActions());
    private final javax.swing.JTextField treeFilterField = new javax.swing.JTextField();
    private DefaultMutableTreeNode overviewNode;
    // Automatic refresh of the page shown (list or queue manager page), 0 when off
    private int autoRefreshSeconds = 0;
    private final javax.swing.Timer autoRefreshTimer = new javax.swing.Timer(1000, e -> autoRefresh());
    private RefreshSplitButton listRefreshButton;
    private RefreshSplitButton overviewRefreshButton;
    private RefreshSplitButton homeRefreshButton;
    // A load of the queue manager page is running: an automatic refresh waits for it
    private boolean overviewLoading;
    private QueueManagerOverview overviewData;
    private String pendingSearch;
    // Page of all the queue managers, shown at startup
    private final QueueManagersPanel homePanel = new QueueManagersPanel(new HomeActions());
    // Queue managers whose summary is being read for that page
    private final Set<DefaultMutableTreeNode> summaryLoading = new HashSet<DefaultMutableTreeNode>();
    // Toolbar of the lists: the checkboxes share the state of the toggle buttons
    private final javax.swing.JLabel ContentTitlePrefixLabel = new javax.swing.JLabel();
    private final javax.swing.JCheckBox systemCheckBox = new javax.swing.JCheckBox("System");
    private final javax.swing.JCheckBox temporaryCheckBox = new javax.swing.JCheckBox("Temporary");
    private UI.Misc.QueueFilterChips queueChips;
    private String listUpdated;
    // The queue manager in the connection dialog, and whether its settings were saved
    private DefaultMutableTreeNode editedNode;
    private boolean connectionDetailSaved;
    public MainWindow() {      
        Dimension dim = Toolkit.getDefaultToolkit().getScreenSize();
        this.setLocation(dim.width/2-this.getSize().width/2 - 450, dim.height/2-this.getSize().height/2 - 350);
        initComponents();
        initCustomProperties();
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        ConnectionDetailDialog = new javax.swing.JDialog();
        jLabel1 = new javax.swing.JLabel();
        PortTextBox = new javax.swing.JTextField();
        jLabel2 = new javax.swing.JLabel();
        jLabel3 = new javax.swing.JLabel();
        jLabel4 = new javax.swing.JLabel();
        HostTextBox = new javax.swing.JTextField();
        QueueManagerTextBox = new javax.swing.JTextField();
        ChannelTextBox = new javax.swing.JTextField();
        AddtButton = new javax.swing.JButton();
        CancelBitton = new javax.swing.JButton();
        jLabel6 = new javax.swing.JLabel();
        UserTextBox = new javax.swing.JTextField();
        jLabel7 = new javax.swing.JLabel();
        PasswordTextBox = new javax.swing.JPasswordField();
        SkinsButtonGroup = new javax.swing.ButtonGroup();
        SplitPane = new javax.swing.JSplitPane();
        TreeViewPanel = new javax.swing.JPanel();
        jScrollPane1 = new javax.swing.JScrollPane();
        TreeView = new javax.swing.JTree() {
            @Override
            public String getToolTipText(MouseEvent event) {
                // Connection details of a queue manager node (never the password)
                String actionTip = treeLayer == null ? null : treeLayer.ActionTip(event.getPoint());
                if(actionTip != null){
                    return actionTip;
                }
                TreePath path = TreeView.getPathForLocation(event.getX(), event.getY());
                if(path == null){
                    return null;
                }
                TreeNodeObject nodeObject = (TreeNodeObject)((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
                if(nodeObject.ConnectionDetail == null){
                    return null;
                }
                return nodeObject.LastError == null ? nodeObject.ConnectionDetail.toString()
                        : nodeObject.ConnectionDetail.toString() + "\nLast connection: " + nodeObject.LastError;
            }

            @Override
            public boolean getScrollableTracksViewportWidth() {
                // Rows as wide as the list: the counts and buttons are drawn on its right side
                return true;
            }
    };
    ContentPanel = new javax.swing.JPanel();
    jScrollPane2 = new javax.swing.JScrollPane();
    ContentTable = new javax.swing.JTable(){
        @Override
        public Class getColumnClass(int column)
        {
            int rowCount = getRowCount();
            Object value = null;
            for(int i = 0 ; i < rowCount; i++){
                value = getValueAt(i, column);
                if(value != null){
                    return value.getClass();
                }
            }
            return Object.class;
        }
    };
    FilterPanel = new javax.swing.JPanel();
    FilterToolbar = new javax.swing.JToolBar();
    RefreshButton = new javax.swing.JButton();
    jSeparator1 = new javax.swing.JToolBar.Separator();
    ShowSystemObjectToggleButton = new javax.swing.JToggleButton();
    ShowTempObjectToggle = new javax.swing.JToggleButton();
    jSeparator2 = new javax.swing.JToolBar.Separator();
    SearchButton = new javax.swing.JButton();
    SearchTextField = new javax.swing.JTextField();
    jPanel1 = new javax.swing.JPanel();
    UpdateTimeStampLabel = new javax.swing.JLabel();
    MainMenuBar = new javax.swing.JMenuBar();
    FileMenu = new javax.swing.JMenu();
    TestMenuItem = new javax.swing.JMenuItem();
    AddQueueManagerMenuItem = new javax.swing.JMenuItem("Add Queue Manager",iconManager.DeviceManager());
    jMenu1 = new javax.swing.JMenu();
    jMenu2 = new javax.swing.JMenu();
    SmartSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    AeroSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    BernsteinSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    LunaSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    McwinSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    AcrylSkinMenuItem = new javax.swing.JRadioButtonMenuItem();
    MainWindowMenu = new javax.swing.JMenu();
    ChannelStatusToolMenuItem = new javax.swing.JMenuItem();
    SaveQmgrToCsvConverterMenuItem = new javax.swing.JMenuItem();
    HelpMenu = new javax.swing.JMenu();
    AboutMenuItem = new javax.swing.JMenuItem();

    ConnectionDetailDialog.setMinimumSize(new java.awt.Dimension(340, 230));
    ConnectionDetailDialog.setModal(true);
    ConnectionDetailDialog.setResizable(false);

    jLabel1.setText("Host:");

    jLabel2.setText("Queue Manager:");

    jLabel3.setText("Channel:");

    jLabel4.setText("Port:");

    AddtButton.setText("Ok");
    AddtButton.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            AddtButtonActionPerformed(evt);
        }
    });

    CancelBitton.setText("Cancel");
    CancelBitton.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            CancelBittonActionPerformed(evt);
        }
    });

    jLabel6.setText("User:");

    jLabel7.setText("Password:");

    javax.swing.GroupLayout ConnectionDetailDialogLayout = new javax.swing.GroupLayout(ConnectionDetailDialog.getContentPane());
    ConnectionDetailDialog.getContentPane().setLayout(ConnectionDetailDialogLayout);
    ConnectionDetailDialogLayout.setHorizontalGroup(
        ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(ConnectionDetailDialogLayout.createSequentialGroup()
            .addContainerGap()
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addGroup(ConnectionDetailDialogLayout.createSequentialGroup()
                    .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel3, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addGap(10, 10, 10))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel2, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel4, javax.swing.GroupLayout.PREFERRED_SIZE, 1, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel6, javax.swing.GroupLayout.PREFERRED_SIZE, 1, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ConnectionDetailDialogLayout.createSequentialGroup()
                            .addComponent(jLabel7, javax.swing.GroupLayout.PREFERRED_SIZE, 1, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)))
                    .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(HostTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(QueueManagerTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(ChannelTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(PortTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(UserTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(PasswordTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, 280, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGap(10, 10, 10))
                .addGroup(ConnectionDetailDialogLayout.createSequentialGroup()
                    .addGap(0, 0, Short.MAX_VALUE)
                    .addComponent(AddtButton, javax.swing.GroupLayout.PREFERRED_SIZE, 98, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                    .addComponent(CancelBitton, javax.swing.GroupLayout.PREFERRED_SIZE, 96, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addContainerGap())))
    );
    ConnectionDetailDialogLayout.setVerticalGroup(
        ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(ConnectionDetailDialogLayout.createSequentialGroup()
            .addContainerGap()
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(jLabel1)
                .addComponent(HostTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(jLabel2)
                .addComponent(QueueManagerTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(jLabel3)
                .addComponent(ChannelTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(PortTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(jLabel4))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(UserTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addComponent(jLabel6))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(jLabel7)
                .addComponent(PasswordTextBox, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
            .addGroup(ConnectionDetailDialogLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                .addComponent(CancelBitton)
                .addComponent(AddtButton))
            .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
    );

    ConnectionDetailDialogLayout.linkSize(javax.swing.SwingConstants.VERTICAL, new java.awt.Component[] {ChannelTextBox, HostTextBox, PortTextBox, QueueManagerTextBox, UserTextBox});

    setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
    setMinimumSize(new java.awt.Dimension(900, 700));
    addWindowListener(new java.awt.event.WindowAdapter() {
        public void windowClosing(java.awt.event.WindowEvent evt) {
            formWindowClosing(evt);
        }
    });

    TreeViewPanel.setPreferredSize(new java.awt.Dimension(200, 466));

    TreeView.addMouseListener(new java.awt.event.MouseAdapter() {
        public void mouseClicked(java.awt.event.MouseEvent evt) {
            TreeViewMouseClicked(evt);
        }
        public void mouseEntered(java.awt.event.MouseEvent evt) {
            TreeViewMouseEntered(evt);
        }
    });
    TreeView.addTreeSelectionListener(new javax.swing.event.TreeSelectionListener() {
        public void valueChanged(javax.swing.event.TreeSelectionEvent evt) {
            TreeViewValueChanged(evt);
        }
    });
    jScrollPane1.setViewportView(TreeView);
    TreeView.setCellRenderer(new CustomTreeCellRenderer());
    javax.swing.ToolTipManager.sharedInstance().registerComponent(TreeView);
    //    javax.swing.ToolTipManager.sharedInstance().setDismissDelay(1000);
    //    javax.swing.ToolTipManager.sharedInstance().setReshowDelay(100);

    javax.swing.GroupLayout TreeViewPanelLayout = new javax.swing.GroupLayout(TreeViewPanel);
    TreeViewPanel.setLayout(TreeViewPanelLayout);
    TreeViewPanelLayout.setHorizontalGroup(
        TreeViewPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGap(0, 200, Short.MAX_VALUE)
        .addGroup(TreeViewPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 200, Short.MAX_VALUE))
    );
    TreeViewPanelLayout.setVerticalGroup(
        TreeViewPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGap(0, 679, Short.MAX_VALUE)
        .addGroup(TreeViewPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 679, Short.MAX_VALUE))
    );

    SplitPane.setLeftComponent(TreeViewPanel);

    jScrollPane2.setPreferredSize(new java.awt.Dimension(450, 440));

    ContentTable.setModel(new javax.swing.table.DefaultTableModel(
        new Object [][] {
            {null, null, null, null},
            {null, null, null, null},
            {null, null, null, null},
            {null, null, null, null}
        },
        new String [] {
            "Title 1", "Title 2", "Title 3", "Title 4"
        }
    ));
    ContentTable.setAutoResizeMode(javax.swing.JTable.AUTO_RESIZE_OFF);
    ContentTable.addMouseListener(new java.awt.event.MouseAdapter() {
        public void mouseClicked(java.awt.event.MouseEvent evt) {
            ContentTableMouseClicked(evt);
        }
    });
    jScrollPane2.setViewportView(ContentTable);

    FilterPanel.setPreferredSize(new java.awt.Dimension(338, 35));

    FilterToolbar.setFloatable(false);
    FilterToolbar.setRollover(true);
    FilterToolbar.setPreferredSize(new java.awt.Dimension(110, 35));
    FilterToolbar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

    RefreshButton.setIcon(iconManager.RefreshIcon());
    RefreshButton.setToolTipText("Refresh");
    RefreshButton.setFocusable(false);
    RefreshButton.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
    RefreshButton.setPreferredSize(new java.awt.Dimension(25, 25));
    RefreshButton.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
    RefreshButton.addMouseListener(new java.awt.event.MouseAdapter() {
        public void mouseClicked(java.awt.event.MouseEvent evt) {
            RefreshButtonMouseClicked(evt);
        }
    });
    FilterToolbar.add(RefreshButton);
    FilterToolbar.add(jSeparator1);

    ShowSystemObjectToggleButton.setIcon(iconManager.Root());
    ShowSystemObjectToggleButton.setToolTipText("Show system objects");
    ShowSystemObjectToggleButton.setFocusable(false);
    ShowSystemObjectToggleButton.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
    ShowSystemObjectToggleButton.setPreferredSize(new java.awt.Dimension(25, 25));
    ShowSystemObjectToggleButton.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
    ShowSystemObjectToggleButton.addItemListener(new java.awt.event.ItemListener() {
        public void itemStateChanged(java.awt.event.ItemEvent evt) {
            ShowSystemObjectToggleButtonItemStateChanged(evt);
        }
    });
    FilterToolbar.add(ShowSystemObjectToggleButton);

    ShowTempObjectToggle.setIcon(iconManager.TemporaryObjectIcon());
    ShowTempObjectToggle.setToolTipText("Show temporary objects");
    ShowTempObjectToggle.setFocusable(false);
    ShowTempObjectToggle.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
    ShowTempObjectToggle.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
    ShowTempObjectToggle.addItemListener(new java.awt.event.ItemListener() {
        public void itemStateChanged(java.awt.event.ItemEvent evt) {
            ShowTempObjectToggleItemStateChanged(evt);
        }
    });
    ShowTempObjectToggle.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            ShowTempObjectToggleActionPerformed(evt);
        }
    });
    FilterToolbar.add(ShowTempObjectToggle);
    FilterToolbar.add(jSeparator2);

    SearchButton.setIcon(iconManager.SearchIcon());
    SearchButton.setToolTipText("Search");
    SearchButton.setFocusable(false);
    SearchButton.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
    SearchButton.setPreferredSize(new java.awt.Dimension(25, 25));
    SearchButton.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
    SearchButton.addMouseListener(new java.awt.event.MouseAdapter() {
        public void mouseClicked(java.awt.event.MouseEvent evt) {
            SearchButtonMouseClicked(evt);
        }
    });
    FilterToolbar.add(SearchButton);

    SearchTextField.setMaximumSize(new java.awt.Dimension(280, 32));
    SearchTextField.setMinimumSize(new java.awt.Dimension(280, 32));
    SearchTextField.setPreferredSize(new java.awt.Dimension(280, 32));
    FilterToolbar.add(SearchTextField);

    javax.swing.GroupLayout FilterPanelLayout = new javax.swing.GroupLayout(FilterPanel);
    FilterPanel.setLayout(FilterPanelLayout);
    FilterPanelLayout.setHorizontalGroup(
        FilterPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addComponent(FilterToolbar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
    );
    FilterPanelLayout.setVerticalGroup(
        FilterPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, FilterPanelLayout.createSequentialGroup()
            .addGap(0, 0, Short.MAX_VALUE)
            .addComponent(FilterToolbar, javax.swing.GroupLayout.PREFERRED_SIZE, 44, javax.swing.GroupLayout.PREFERRED_SIZE))
    );

    jPanel1.setMinimumSize(new java.awt.Dimension(346, 35));

    UpdateTimeStampLabel.setPreferredSize(new java.awt.Dimension(320, 25));

    javax.swing.GroupLayout jPanel1Layout = new javax.swing.GroupLayout(jPanel1);
    jPanel1.setLayout(jPanel1Layout);
    jPanel1Layout.setHorizontalGroup(
        jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(jPanel1Layout.createSequentialGroup()
            .addContainerGap()
            .addComponent(UpdateTimeStampLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
    );
    jPanel1Layout.setVerticalGroup(
        jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(jPanel1Layout.createSequentialGroup()
            .addGap(5, 5, 5)
            .addGroup(jPanel1Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                .addComponent(UpdateTimeStampLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
            .addContainerGap())
    );

    javax.swing.GroupLayout ContentPanelLayout = new javax.swing.GroupLayout(ContentPanel);
    ContentPanel.setLayout(ContentPanelLayout);
    ContentPanelLayout.setHorizontalGroup(
        ContentPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 693, Short.MAX_VALUE)
        .addComponent(FilterPanel, javax.swing.GroupLayout.DEFAULT_SIZE, 693, Short.MAX_VALUE)
        .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
    );
    ContentPanelLayout.setVerticalGroup(
        ContentPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, ContentPanelLayout.createSequentialGroup()
            .addComponent(FilterPanel, javax.swing.GroupLayout.PREFERRED_SIZE, 44, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(0, 0, 0)
            .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 613, Short.MAX_VALUE)
            .addGap(0, 0, 0)
            .addComponent(jPanel1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
            .addGap(0, 0, 0))
    );

    SplitPane.setRightComponent(ContentPanel);

    FileMenu.setText("File");

    TestMenuItem.setText("Test");
    TestMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            TestMenuItemActionPerformed(evt);
        }
    });
    FileMenu.add(TestMenuItem);

    AddQueueManagerMenuItem.setText("Add queue manager");
    AddQueueManagerMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            AddQueueManagerMenuItemActionPerformed(evt);
        }
    });
    FileMenu.add(AddQueueManagerMenuItem);

    MainMenuBar.add(FileMenu);

    jMenu1.setText("Settings");

    jMenu2.setText("Skins");

    SkinsButtonGroup.add(SmartSkinMenuItem);
    SmartSkinMenuItem.setSelected(true);
    SmartSkinMenuItem.setText("Light");
    SmartSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(SmartSkinMenuItem);

    SkinsButtonGroup.add(AeroSkinMenuItem);
    AeroSkinMenuItem.setText("Dark");
    AeroSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(AeroSkinMenuItem);

    SkinsButtonGroup.add(BernsteinSkinMenuItem);
    BernsteinSkinMenuItem.setText("IntelliJ");
    BernsteinSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(BernsteinSkinMenuItem);

    SkinsButtonGroup.add(LunaSkinMenuItem);
    LunaSkinMenuItem.setText("Darcula");
    LunaSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(LunaSkinMenuItem);

    SkinsButtonGroup.add(McwinSkinMenuItem);
    McwinSkinMenuItem.setText("macOS Light");
    McwinSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(McwinSkinMenuItem);

    SkinsButtonGroup.add(AcrylSkinMenuItem);
    AcrylSkinMenuItem.setText("macOS Dark");
    AcrylSkinMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SkinsButtonMenuItem1ActionPerformed(evt);
        }
    });
    jMenu2.add(AcrylSkinMenuItem);

    jMenu1.add(jMenu2);

    MainMenuBar.add(jMenu1);

    MainWindowMenu.setText("Tools");

    ChannelStatusToolMenuItem.setText("Channel Status Tool");
    ChannelStatusToolMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            ChannelStatusToolMenuItemActionPerformed(evt);
        }
    });
    MainWindowMenu.add(ChannelStatusToolMenuItem);

    SaveQmgrToCsvConverterMenuItem.setText("SaveQmgr to CSV Converter");
    SaveQmgrToCsvConverterMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            SaveQmgrToCsvConverterMenuItemActionPerformed(evt);
        }
    });
    MainWindowMenu.add(SaveQmgrToCsvConverterMenuItem);

    MainMenuBar.add(MainWindowMenu);

    HelpMenu.setText("Help");

    AboutMenuItem.setText("About");
    AboutMenuItem.addActionListener(new java.awt.event.ActionListener() {
        public void actionPerformed(java.awt.event.ActionEvent evt) {
            AboutMenuItemActionPerformed(evt);
        }
    });
    HelpMenu.add(AboutMenuItem);

    MainMenuBar.add(HelpMenu);

    setJMenuBar(MainMenuBar);

    javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
    getContentPane().setLayout(layout);
    layout.setHorizontalGroup(
        layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addComponent(SplitPane)
    );
    layout.setVerticalGroup(
        layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
        .addComponent(SplitPane)
    );

    pack();
    }// </editor-fold>//GEN-END:initComponents

// Popup menu creation    
    private JPopupMenu getTreeViewQueueManagerFolderPopupMenu(){
        JPopupMenu popup = new JPopupMenu();
        JMenuItem addQueueManageMenuItem = new JMenuItem("Add Queue Manager",iconManager.DeviceManager());
        addQueueManageMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                queueManagerEditPanelEditMode = false;
                addQueueManageMenuItemActionPerformed(evt);
            }
        });
        popup.add(addQueueManageMenuItem);
        
        return popup;
    } 
    
    private JPopupMenu getTreeViewQueuePopupMenu(){
        JPopupMenu popup = new JPopupMenu();
        JMenu CreateQueueMenu = new JMenu("Create");
        CreateQueueMenu.setIcon(iconManager.AddNewIcon());
        JMenuItem CreateLocalQueueMenuItem = new JMenuItem("Local queue", iconManager.Queue());
        JMenuItem CreateRemoteQueueMenuItem = new JMenuItem("Remote queue", iconManager.Queue());
        JMenuItem CreateAliasQueueMenuItem = new JMenuItem("Alias queue", iconManager.Queue());
        JMenuItem CreateModelQueueMenuItem = new JMenuItem("Model queue", iconManager.Queue());
        JMenuItem DeleteCSQOEXXMenuItem = new JMenuItem("Delete CSQOREXX", iconManager.Delete());
        JMenuItem QueueMonitorMenuItem = new JMenuItem("Queue monitor", iconManager.MonitorIcon());
        JMenuItem exportQueuePropertiesMenuItem = new JMenuItem("Export queue properties", iconManager.CSVIcon());
        
        CreateLocalQueueMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createQueue(QueueType.Local);
            }
        });
        CreateRemoteQueueMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createQueue(QueueType.Remote);
            }
        });
        CreateAliasQueueMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createQueue(QueueType.Alias);
            }
        });
        CreateModelQueueMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createQueue(QueueType.Model);
            }
        });
        DeleteCSQOEXXMenuItem.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                deleteCRQOREXX();
            }
        });
        QueueMonitorMenuItem.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                startQueueMonitor();
            }
        });
        exportQueuePropertiesMenuItem.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                exportProperties(MQObjectType.Queue);
            }
        });
        
        CreateQueueMenu.add(CreateLocalQueueMenuItem);
        CreateQueueMenu.add(CreateRemoteQueueMenuItem);
        CreateQueueMenu.add(CreateAliasQueueMenuItem);
        CreateQueueMenu.add(CreateModelQueueMenuItem);
        popup.add(CreateQueueMenu);
        popup.add(DeleteCSQOEXXMenuItem);
        popup.add(QueueMonitorMenuItem);
        popup.add(exportQueuePropertiesMenuItem);
        return popup;
    }
  
    private JPopupMenu getTreeViewChannelPopupMenu(){
        JPopupMenu popup = new JPopupMenu();
        JMenuItem exportQueuePropertiesMenuItem = new JMenuItem("Export channel properties",iconManager.CSVIcon());
        JMenuItem exportQueueStatusMenuItem = new JMenuItem("Export channel status",iconManager.CSVIcon());
        JMenu CreateChannelMenu = new JMenu("Create");
        CreateChannelMenu.setIcon(iconManager.AddNewIcon());
        JMenuItem CreateSenderChannelMenuItem = new JMenuItem("Sender channel", iconManager.Channel());
        JMenuItem CreateReceiverChannelMenuItem = new JMenuItem("Receiver channel", iconManager.Channel());
        JMenuItem CreateServerChannelMenuItem = new JMenuItem("Server channel", iconManager.Channel());
        JMenuItem CreateRequesterChannelMenuItem = new JMenuItem("Requester channel", iconManager.Channel());
        JMenuItem CreateServerConnectionChannelMenuItem = new JMenuItem("Server connection channel", iconManager.Channel());
        JMenuItem CreateClusterSenderMenuItem = new JMenuItem("Cluster-sender", iconManager.Channel());
        JMenuItem CreateClusterReceiverMenuItem = new JMenuItem("Cluster-receiver", iconManager.Channel());
        exportQueuePropertiesMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                exportProperties(MQObjectType.Channel);
            }
        });
        
        exportQueueStatusMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                exportProperties(MQObjectType.ChannelStatus);
            }
        });
        CreateSenderChannelMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Sender);
            }
        });
        CreateReceiverChannelMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Receiver);
            }
        });
        CreateServerChannelMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Server);
            }
        });
        CreateRequesterChannelMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Requester);
            }
        });
        CreateServerConnectionChannelMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Server_Connection);
            }
        });
        CreateClusterSenderMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Cluster_Sender);
            }
        });
        CreateClusterReceiverMenuItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                createChannel(ChannelType.Cluster_Receiver);
            }
        });
        CreateChannelMenu.add(CreateSenderChannelMenuItem);
        CreateChannelMenu.add(CreateReceiverChannelMenuItem);
        CreateChannelMenu.add(CreateServerChannelMenuItem);
        CreateChannelMenu.add(CreateRequesterChannelMenuItem);
        CreateChannelMenu.add(CreateServerConnectionChannelMenuItem);
        CreateChannelMenu.add(CreateClusterSenderMenuItem);
        CreateChannelMenu.add(CreateClusterReceiverMenuItem);
        popup.add(CreateChannelMenu);
        popup.add(exportQueuePropertiesMenuItem);
        popup.add(exportQueueStatusMenuItem);
        return popup;
    }
    
    private JPopupMenu getTreeViewQueueManagerPopupMenu(boolean isConnected){
        JPopupMenu popup = new JPopupMenu();
        JMenuItem connectMenuItem = new JMenuItem("Connect", iconManager.ConnectIcon());
        JMenuItem disconnectMenuItem = new JMenuItem("Disconnect",iconManager.DisconnectIcon());
        JMenuItem editMenuItem = new JMenuItem("Edit",iconManager.EditIcon());
        JMenuItem deleteMenuItem = new JMenuItem("Delete",iconManager.Delete());
        
        connectMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                connectQueueManager((DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent());
            }
        });
        disconnectMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                try {
                    TreeHelper.DisconnectQueueManager(TreeView);
                } catch (MQException ex) {
                    LogWriter.WriteToLog("MainWindow", "getTreeViewQueueManagerPopupMenu", ex);
                    showErrorMessage(ex.getMessage());
                }
                showTableData(true);
            }
        });
        editMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                editQueueManager((DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent());
            }
        });
        deleteMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                deleteQueueManagerNode();
            }
        });
        
        if(!isConnected){
            popup.add(connectMenuItem);
            popup.add(editMenuItem);
            popup.add(deleteMenuItem);          
        }
        else{
            JMenuItem exportConfigMenuItem = new JMenuItem("Export configuration (MQSC)…", iconManager.ExportConfigIcon());
            JMenuItem compareMenuItem = new JMenuItem("Compare with another queue manager…", iconManager.CompareIcon());
            JMenuItem authorityMenuItem = new JMenuItem("Authority records…", iconManager.AuthorityIcon());
            JMenuItem eventsMenuItem = new JMenuItem("Events…", iconManager.EventsIcon());
            eventsMenuItem.addActionListener(e -> showQueueManagerEvents());
            TreeNodeObject selectedNode = selectedQueueManagerNode();
            if(selectedNode != null && selectedNode.ConnectionDetail != null && selectedNode.ConnectionDetail.IsRemote()){
                // The event queues are local queues of the remote queue manager
                eventsMenuItem.setEnabled(false);
                eventsMenuItem.setToolTipText(REMOTE_MESSAGES_TIP);
            }
            exportConfigMenuItem.addActionListener(e -> showConfigExport());
            compareMenuItem.addActionListener(e -> showConfigCompare());
            authorityMenuItem.addActionListener(e -> showQueueManagerAuthorities());
            if(TreeHelper.ConnectedQueueManagerNodes().size() < 2){
                compareMenuItem.setEnabled(false);
                compareMenuItem.setToolTipText("Connect another queue manager to compare them");
            }
            popup.add(exportConfigMenuItem);
            popup.add(compareMenuItem);
            popup.add(authorityMenuItem);
            popup.add(eventsMenuItem);
            popup.add(new JPopupMenu.Separator());
            popup.add(disconnectMenuItem);
        }        
        return popup;
    } 
        
    private static final String REMOTE_MESSAGES_TIP = "Not available through an intermediate queue manager: MQ can read only the queues of the queue manager it is connected to";

    private JPopupMenu getQueueListTablePopupMenu(Object type){
        if(type instanceof QueueType){
            QueueType queueType = (QueueType)type;
            
            JPopupMenu popup = new JPopupMenu();
            JMenuItem putMenuItem = new JMenuItem("Put Message", iconManager.PutMessageIcon());
            JMenuItem browseMsgMenuItem = new JMenuItem("Browse Messages", iconManager.BrowseMessageIcon());
            JMenuItem deleteMsgMenuItem = new JMenuItem("Clear messages",iconManager.DeleteMessageIcon());
            JMenuItem propertistMenuItem = new JMenuItem("Properties",iconManager.PropertiesIcon());
            JMenuItem deleteMenuItem = new JMenuItem("Delete queue",iconManager.Delete());
            JMenuItem backupMessageMenuItem = new JMenuItem("Backup messages to file", iconManager.BackupMessageIcon());
            JMenuItem saveMessageContentMenuItem = new JMenuItem("Save message content to file", iconManager.SaveContentIcon());
            JMenuItem restoreMessageMenuItem = new JMenuItem("Restore messages from file",iconManager.RestoreMessageIcon());
            JMenuItem queueHandleStatusMenuItem = new JMenuItem("Queue handle status",iconManager.StatusIcon());
            JMenuItem queueStatusMenuItem = new JMenuItem("Queue status",iconManager.StatusIcon());
            putMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showPutMessageDialog();
                }
            });
            browseMsgMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showBrowseMessageDialog();
                }
            });
            deleteMsgMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showClearMessageDialog();
                }
            });
            backupMessageMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showBackUpRestoreMessageDialog(BackupRestoreMessageDialog.Usage_Backup);
                }
            });
            saveMessageContentMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showBackUpRestoreMessageDialog(BackupRestoreMessageDialog.Usage_SaveMsgContent);
                }
            });
            restoreMessageMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showBackUpRestoreMessageDialog(BackupRestoreMessageDialog.Usage_Restore);
                }
            });
            propertistMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showSetupQueuePropertiesDialog();
                }
            });
            deleteMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    deleteQueue();
                }
            });
            queueHandleStatusMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showStatusDialog(StatusType.QueueHandleStatus);
                }
            });
            queueStatusMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showStatusDialog(StatusType.QueueStatus);
                }
            });
            if(MQConnection.IsRemote(TreeHelper.GetCurrentSelectedQueueManager(TreeView))){
                // MQ opens the queues of another queue manager only to put messages
                for(JMenuItem item : new JMenuItem[]{browseMsgMenuItem, saveMessageContentMenuItem, backupMessageMenuItem, restoreMessageMenuItem}){
                    item.setEnabled(false);
                    item.setToolTipText(REMOTE_MESSAGES_TIP);
                }
            }
            switch(queueType){
                case Local:                   
                    popup.add(putMenuItem);
                    popup.add(browseMsgMenuItem);
                    popup.add(saveMessageContentMenuItem);
                    popup.add(backupMessageMenuItem);
                    popup.add(restoreMessageMenuItem);
                    popup.add(deleteMsgMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(deleteMenuItem);
                    popup.add(new JPopupMenu.Separator()); 
                    popup.add(queueStatusMenuItem);
                    popup.add(queueHandleStatusMenuItem);
                    popup.add(new JPopupMenu.Separator());                    
                    popup.add(propertistMenuItem);
                    break;
                case Remote:
                    popup.add(putMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(deleteMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(propertistMenuItem);
                    break;
                case Alias:
                    popup.add(putMenuItem);
                    popup.add(browseMsgMenuItem);
                    popup.add(backupMessageMenuItem);
                    popup.add(restoreMessageMenuItem);
                    popup.add(deleteMsgMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(deleteMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(propertistMenuItem);
                    break;
                case Model:
                    popup.add(deleteMenuItem);
                    popup.add(new JPopupMenu.Separator());
                    popup.add(propertistMenuItem);
                    break;
            }
            JMenuItem authorityMenuItem = new JMenuItem("Authorities…", iconManager.AuthorityIcon());
            authorityMenuItem.addActionListener(e -> showObjectAuthorities("QUEUE"));
            popup.insert(authorityMenuItem, popup.getComponentIndex(propertistMenuItem));
            if(queueType == QueueType.Local || queueType == QueueType.Alias){
                JMenuItem depthChartMenuItem = new JMenuItem("Depth chart…", iconManager.MonitorIcon());
                depthChartMenuItem.addActionListener(e -> showDepthChart(queueType == QueueType.Alias));
                popup.insert(depthChartMenuItem, popup.getComponentIndex(authorityMenuItem));
            }

            return popup;       
        }
        return null;
    }
    
    private JPopupMenu getChannelListTablePopupMenu(Object type){
        if(type instanceof ChannelType){
            ChannelType channelType = (ChannelType)type;
            
            JPopupMenu popup = new JPopupMenu();
            JMenuItem startMenuItem = new JMenuItem("Start", iconManager.StartIcon());
            JMenuItem stopMenuItem = new JMenuItem("Stop", iconManager.StopIcon());
            JMenuItem resetMenuItem = new JMenuItem("Reset", iconManager.RefreshIcon());
            JMenuItem resolveMenuItem = new JMenuItem("Resolve", iconManager.ResolveIcon());
            JMenuItem deleteMenuItem = new JMenuItem("Delete", iconManager.Delete());
            JMenuItem propertiesMenuItem = new JMenuItem("Properties",iconManager.PropertiesIcon());
            JMenuItem statusMenuItem = new JMenuItem("Channel status",iconManager.StatusIcon());
            JMenuItem statusSavedMenuItem = new JMenuItem("Channel saved status",iconManager.StatusIcon());
            stopMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showStopChannelDialog();
                }
            });
            propertiesMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showSetupChannelPropertiesDialog();
                }
            });
            startMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    startChannel();
                }
            });
            resetMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showResetChannelDialog();
                }
            });
            resolveMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    showResolveChannelDialog();
                }
            });
            deleteMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                    deleteChannel();
                }
            });           
            statusMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                   showStatusDialog(StatusType.ChannelStatus);
                }
            });
            statusSavedMenuItem.addActionListener(new java.awt.event.ActionListener() {
                public void actionPerformed(java.awt.event.ActionEvent evt) {
                   showStatusDialog(StatusType.ChannelSavedStatus);
                }
            });
            popup.add(startMenuItem);
            popup.add(stopMenuItem);
            popup.add(new JPopupMenu.Separator());
            switch(channelType){
                case Cluster_Receiver:
                case Receiver:
                case Requester:
                    popup.add(resetMenuItem);
                    break;
                case Cluster_Sender:
                case Sender:
                case Server:
                    popup.add(resetMenuItem);
                    popup.add(resolveMenuItem);
                    break;
                case Server_Connection:
                    break;
            }
            popup.add(deleteMenuItem);
            popup.add(new JPopupMenu.Separator());
            popup.add(statusMenuItem);
            popup.add(statusSavedMenuItem);
            popup.add(new JPopupMenu.Separator());           
            JMenuItem authorityMenuItem = new JMenuItem("Authorities…", iconManager.AuthorityIcon());
            authorityMenuItem.addActionListener(e -> showObjectAuthorities(channelType == ChannelType.Client_connection ? "CLNTCONN" : "CHANNEL"));
            popup.add(authorityMenuItem);
            popup.add(propertiesMenuItem);
            return popup; 
        }
        return null;
        
              
    }

    private JPopupMenu getTreeViewSubPopupMenu(){
        JPopupMenu popup = new JPopupMenu();
        JMenuItem exportInactiveSubsReportMenuItem = new JMenuItem("Generate inactive subs report", iconManager.CSVIcon());
        
        exportInactiveSubsReportMenuItem.addActionListener(new java.awt.event.ActionListener() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                generateInactiveSubsReport();
            }
        });
        
        popup.add(exportInactiveSubsReportMenuItem);
        return popup;
    }
        
 // Private methods
    
    private void initCustomProperties(){
        List<Image> icons = new ArrayList<Image>();
        icons.add(iconManager.MainIcon16().getImage());
        icons.add(iconManager.MainIcon32().getImage());
        this.setIconImages(icons); 
        this.setTitle(AppInfo.NAME);
        //this.timer = new Timer();
        this.TreeViewPanel.setMinimumSize(new Dimension(200,400));
        this.SplitPane.setDividerLocation(200);
        this.HostTextBox.setText("");
        this.QueueManagerTextBox.setText("");
        this.ChannelTextBox.setText("SYSTEM.ADMIN.SVRCONN");
        this.PortTextBox.setText("1414");
        TreeHelper.InitTreeView(TreeView);
        TableHelper.InitTable(ContentTable);
        ConnectionDetailModels = XMLHelper.ReadConnectionModelFromXml(SettingFilePath);
        SessionPasswords.SetSaver(() -> XMLHelper.WriteConnectionModelToXml(ConnectionDetailModels, SettingFilePath));
        
        showContentTableLoading(false);
        this.ShowTempObjectToggle.setVisible(false);
        
        TreeView.setCellRenderer(new CustomTreeRender());
        initModernLook();
        setupConnectionDetailDialog();
        //ContentTable.setDefaultRenderer(TableListObject.class, new CustomTableCellRender()); 
        this.TestMenuItem.setVisible(false);
        settingsModel = XMLHelper.ReadSettingsModelFromXml();
        UIManager.put("Tree.paintLines", Boolean.FALSE);
        changeSkins(settingsModel.SkinName);
        initQueueManagerSetting();
        TreeHelper.SelectHome(TreeView);
        checkUpdatesMenuItem.setSelected(settingsModel.CheckForUpdates);
        if(settingsModel.CheckForUpdates){
            checkForUpdates(false);
        }
    }

    /**
     * Asks GitHub for the latest release, in the background. At startup it is silent unless a newer
     * version is found (and not skipped by the user); from the Help menu it always says the result.
     */
    private void checkForUpdates(boolean manual){
        String current = UI.Helpers.UpdateCheck.CurrentVersion();
        if(current == null){
            if(manual){
                JOptionPane.showMessageDialog(this, "The version of this build is not known (not started from the release).",
                        "Check for updates", JOptionPane.INFORMATION_MESSAGE);
            }
            return;
        }
        new javax.swing.SwingWorker<UI.Helpers.UpdateCheck.Release, Void>(){
            @Override
            protected UI.Helpers.UpdateCheck.Release doInBackground() throws Exception {
                return UI.Helpers.UpdateCheck.FetchLatest();
            }

            @Override
            protected void done(){
                UI.Helpers.UpdateCheck.Release latest;
                try {
                    latest = get();
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    Logger.getLogger(MainWindow.class.getName()).log(Level.FINE, "Update check failed", cause);
                    if(manual){
                        JOptionPane.showMessageDialog(MainWindow.this, "Could not check for updates: " + cause.getMessage()
                                + "\n\nThe releases are on " + UI.Helpers.UpdateCheck.RELEASES_PAGE,
                                "Check for updates", JOptionPane.WARNING_MESSAGE);
                    }
                    return;
                }
                boolean newer = UI.Helpers.UpdateCheck.Compare(latest.Version, current) > 0;
                if(newer && (manual || !latest.Version.equals(settingsModel.SkippedVersion))){
                    updateBanner.Show(latest, current);
                }
                else if(manual){
                    JOptionPane.showMessageDialog(MainWindow.this, "You are using the latest version (" + current + ").",
                            "Check for updates", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }.execute();
    }
    
    private void initModernLook(){
        // File > Import from MQ Explorer, after "Add queue manager"
        JMenuItem importMenuItem = new JMenuItem("Import from MQ Explorer…");
        importMenuItem.addActionListener(e -> importFromMQExplorer());
        FileMenu.add(importMenuItem, FileMenu.getPopupMenu().getComponentIndex(AddQueueManagerMenuItem) + 1);
        // Update notice above the tree and the content
        getContentPane().removeAll();
        getContentPane().setLayout(new java.awt.BorderLayout());
        getContentPane().add(updateBanner, java.awt.BorderLayout.NORTH);
        getContentPane().add(SplitPane, java.awt.BorderLayout.CENTER);
        jMenu1.addSeparator();
        jMenu1.add(checkUpdatesMenuItem);
        checkUpdatesMenuItem.addActionListener(e -> {
            settingsModel.CheckForUpdates = checkUpdatesMenuItem.isSelected();
            XMLHelper.WriteSettingModelToXml(settingsModel);
        });
        JMenuItem checkNowMenuItem = new JMenuItem("Check for updates…");
        checkNowMenuItem.addActionListener(e -> checkForUpdates(true));
        HelpMenu.add(checkNowMenuItem, 0);
        this.setSize(1280, 800);
        this.setLocationRelativeTo(null);
        this.SplitPane.setDividerLocation(260);
        this.TreeView.setBorder(BorderFactory.createEmptyBorder(0, 0, 6, 0));
        // Sidebar look: no border around the tree
        jScrollPane1.setBorder(BorderFactory.createEmptyBorder());
        initQueueManagerList();

        initListPage();
        updateContentTitle();
    }

    // Lists of objects: title, filters and refresh above the table, number of rows below
    private void initListPage(){
        // Search: Enter applies the filter, the clear button removes it
        this.SearchTextField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Filter by name");
        this.SearchTextField.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, iconManager.SearchIcon());
        this.SearchTextField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        this.SearchTextField.putClientProperty(FlatClientProperties.TEXT_FIELD_CLEAR_CALLBACK, (Runnable) () -> {
            SearchTextField.setText("");
            applySearch();
        });
        this.SearchTextField.addActionListener(e -> applySearch());

        this.SearchTextField.setPreferredSize(new Dimension(190, 32));
        listRefreshButton = new RefreshSplitButton(new AutoRefreshSetting(), () -> showTableData(true));

        systemCheckBox.setModel(ShowSystemObjectToggleButton.getModel());
        systemCheckBox.setToolTipText("Show system objects");
        temporaryCheckBox.setModel(ShowTempObjectToggle.getModel());
        temporaryCheckBox.setToolTipText("Show temporary queues");
        queueChips = new UI.Misc.QueueFilterChips(ContentTable, this::updateListStatus);
        for(javax.swing.JComponent component : new javax.swing.JComponent[]{systemCheckBox, temporaryCheckBox}){
            component.setOpaque(false);
        }

        ContentTitlePrefixLabel.putClientProperty(FlatClientProperties.STYLE, "font: +5; foreground: $Label.disabledForeground");
        ContentTitleLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +5");
        javax.swing.JPanel titleRow = toolbarRow(16, 12, 10);
        titleRow.add(ContentTitlePrefixLabel);
        titleRow.add(ContentTitleLabel);
        titleRow.add(Box.createHorizontalGlue());
        titleRow.add(Box.createHorizontalStrut(8));
        titleRow.add(SearchTextField);
        titleRow.add(Box.createHorizontalStrut(8));
        titleRow.add(listRefreshButton);
        SearchTextField.setMaximumSize(SearchTextField.getPreferredSize());
        javax.swing.JPanel filterRow = toolbarRow(16, 0, 12);
        filterRow.add(queueChips);
        filterRow.add(Box.createHorizontalGlue());
        filterRow.add(systemCheckBox);
        filterRow.add(Box.createHorizontalStrut(12));
        filterRow.add(temporaryCheckBox);
        FilterPanel.removeAll();
        FilterPanel.setPreferredSize(null);
        FilterPanel.setLayout(new java.awt.BorderLayout());
        FilterPanel.putClientProperty(FlatClientProperties.STYLE, "background: $Table.background");
        FilterPanel.add(titleRow, java.awt.BorderLayout.NORTH);
        FilterPanel.add(filterRow, java.awt.BorderLayout.CENTER);

        UpdateTimeStampLabel.setPreferredSize(null);
        UpdateTimeStampLabel.setHorizontalAlignment(javax.swing.SwingConstants.LEADING);
        UpdateTimeStampLabel.setText(" ");
        UpdateTimeStampLabel.setOpaque(true);
        UpdateTimeStampLabel.putClientProperty(FlatClientProperties.STYLE, "font: -1; foreground: $Label.disabledForeground; background: $Table.background");
        UpdateTimeStampLabel.setBorder(BorderFactory.createCompoundBorder(new UI.Overview.Widgets.TopLine("App.line", 0, 0),
                BorderFactory.createEmptyBorder(8, 16, 8, 16)));
        jScrollPane2.setBorder(BorderFactory.createEmptyBorder());
        loadingLayer.Layer().setView(jScrollPane2);
        ContentPanel.removeAll();
        ContentPanel.setLayout(new java.awt.BorderLayout());
        ContentPanel.add(FilterPanel, java.awt.BorderLayout.NORTH);
        ContentPanel.add(loadingLayer.Layer(), java.awt.BorderLayout.CENTER);
        ContentPanel.add(UpdateTimeStampLabel, java.awt.BorderLayout.SOUTH);
        ContentTable.putClientProperty(FlatClientProperties.STYLE, "showCellFocusIndicator: false");
    }

    private static javax.swing.JPanel toolbarRow(int side, int top, int bottom){
        javax.swing.JPanel row = new javax.swing.JPanel();
        row.setLayout(new javax.swing.BoxLayout(row, javax.swing.BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(top, side, bottom, side));
        return row;
    }

    // Filter of the queue manager list and the list with its quick actions
    private void initQueueManagerList(){
        TreeView.setRowHeight(0); // section headers are taller than the rows
        jScrollPane1.setViewportView(new javax.swing.JLayer<>(TreeView, treeLayer));
        jScrollPane1.setHorizontalScrollBarPolicy(javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        treeFilterField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Name or address");
        treeFilterField.putClientProperty(FlatClientProperties.TEXT_FIELD_LEADING_ICON, iconManager.SearchIcon());
        treeFilterField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        treeFilterField.setPreferredSize(new Dimension(100, 32));
        treeFilterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                TreeHelper.SetFilter(TreeView, treeFilterField.getText());
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                TreeHelper.SetFilter(TreeView, treeFilterField.getText());
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
            }
        });
        // Without the filter all the queue managers are shown again
        treeFilterField.registerKeyboardAction(e -> treeFilterField.setText(""),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), javax.swing.JComponent.WHEN_FOCUSED);

        javax.swing.JPanel header = new javax.swing.JPanel(new java.awt.BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        header.add(treeFilterField, java.awt.BorderLayout.CENTER);

        TreeViewPanel.removeAll();
        TreeViewPanel.setLayout(new java.awt.BorderLayout());
        TreeViewPanel.putClientProperty(FlatClientProperties.STYLE, "border: 0,0,0,0; background: $Tree.background");
        TreeViewPanel.add(header, java.awt.BorderLayout.NORTH);
        TreeViewPanel.add(jScrollPane1, java.awt.BorderLayout.CENTER);
    }

    /** Quick actions of the queue manager rows (the node is already selected). */
    private class TreeActions implements UI.Misc.QueueManagerTreeLayer.Actions {
        @Override
        public void Connect(DefaultMutableTreeNode node) {
            connectQueueManager(node);
        }

        @Override
        public void Edit(DefaultMutableTreeNode node) {
            editQueueManager(node);
        }

        @Override
        public void Refresh(DefaultMutableTreeNode node) {
            showTableData(true);
        }

        @Override
        public void ShowMenu(DefaultMutableTreeNode node, javax.swing.JComponent invoker, int x, int y) {
            getTreeViewQueueManagerPopupMenu(((TreeNodeObject) node.getUserObject()).IsConnected()).show(invoker, x, y);
        }
    }

    /** quiet: an automatic refresh, which does not wait for the queue managers still being read. */
    private void showHome(boolean loadNewData, boolean quiet){
        resetTimmer();
        clearList();
        showContentTableLoading(false);
        overviewNode = null;
        overviewData = null;
        showPage(homePanel);
        if(loadNewData && !(quiet && !summaryLoading.isEmpty())){
            for(DefaultMutableTreeNode node : TreeHelper.ConnectedQueueManagerNodes()){
                loadSummary(node);
            }
        }
        refreshHome();
    }

    // Shows again the state of the queue managers, if their page is open
    private void refreshHome(){
        if(TreeHelper.IsHomeSelected(TreeView)){
            homePanel.Show(TreeHelper.QueueManagerNodes());
            homeRefreshButton.SetRefreshEnabled(summaryLoading.isEmpty());
        }
    }

    // Reads the version, checks and counts of a connected queue manager; each one on its own, a slow one does not delay the others
    private void loadSummary(DefaultMutableTreeNode node){
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        final MQQueueManager queueManager = nodeObject.QueueManager;
        if(!nodeObject.IsConnected() || !summaryLoading.add(node)){
            return;
        }
        new SwingWorker<QueueManagerOverview, Void>() {
            @Override
            protected QueueManagerOverview doInBackground() {
                return QueueManagerOverview.Load(queueManager);
            }

            @Override
            protected void done() {
                summaryLoading.remove(node);
                try {
                    if(nodeObject.QueueManager == queueManager){
                        updateSummary(node, get());
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    LogWriter.WriteToLog(ex.getCause());
                }
                refreshHome();
            }
        }.execute();
    }

    private void updateSummary(DefaultMutableTreeNode node, QueueManagerOverview overview){
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        if(!nodeObject.IsConnected()){
            return;
        }
        overview.Encrypted = nodeObject.ConnectionDetail.IsTlsEnabled();
        nodeObject.Summary = UI.Models.QueueManagerSummary.From(overview);
    }

    private void clearList(){
        CurrentUpdateTask = null;
        listNode = null;
        TableHelper.ToggleContentTable(ContentTable, false);
    }

    private void showTableView(){
        overviewNode = null;
        overviewData = null;
        showPage(ContentTable);
    }

    // The table with its toolbar, or a page that has its own title and buttons
    private void showPage(javax.swing.JComponent page){
        if(jScrollPane2.getViewport().getView() != page){
            jScrollPane2.setViewportView(page);
        }
        FilterPanel.setVisible(page == ContentTable);
        UpdateTimeStampLabel.setVisible(page == ContentTable);
    }

    private void showQueueManagerOverview(DefaultMutableTreeNode node){
        showQueueManagerOverview(node, false);
    }

    /** quiet: an automatic refresh of the page shown, which stays visible while it is read again. */
    private void showQueueManagerOverview(DefaultMutableTreeNode node, boolean quiet){
        resetTimmer();
        clearList();
        showContentTableLoading(false);
        boolean samePage = overviewNode == node && overviewData != null;
        quiet = quiet && samePage;
        overviewNode = node;
        if(!quiet){
            overviewData = null;
        }
        showPage(overviewPanel);
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        String name = nodeObject.ConnectionDetail.QueueManager;
        if(!nodeObject.IsConnected()){
            if(nodeObject.Connecting){
                overviewPanel.ShowConnecting(name);
            }
            else{
                overviewPanel.ShowNotConnected(name, nodeObject.ConnectionDetail.Address());
            }
            return;
        }
        if(!quiet){
            overviewPanel.ShowLoading(name);
        }
        overviewLoading = true;
        final MQQueueManager queueManager = nodeObject.QueueManager;
        new SwingWorker<QueueManagerOverview, Void>() {
            @Override
            protected QueueManagerOverview doInBackground() {
                return QueueManagerOverview.Load(queueManager);
            }

            @Override
            protected void done() {
                overviewLoading = false;
                if(overviewNode != node){
                    return; // another node was selected meanwhile
                }
                try {
                    overviewData = get();
                    overviewData.Encrypted = nodeObject.ConnectionDetail.IsTlsEnabled();
                    if(overviewData.Config.isEmpty() && overviewData.Status.isEmpty()){
                        overviewPanel.ShowError(name, String.join(", ", overviewData.Errors.values()));
                    }
                    else{
                        overviewPanel.ShowOverview(name, overviewData);
                    }
                    updateSummary(node, overviewData);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    LogWriter.WriteToLog(ex.getCause());
                    overviewPanel.ShowError(name, String.valueOf(ex.getCause().getMessage()));
                }
            }
        }.execute();
    }

    private class OverviewActions implements QueueManagerOverviewPanel.Actions {
        @Override
        public void Refresh() {
            showTableData(true);
        }

        @Override
        public javax.swing.JComponent RefreshButton() {
            overviewRefreshButton = new RefreshSplitButton(new AutoRefreshSetting(), () -> showTableData(true));
            return overviewRefreshButton;
        }

        @Override
        public void ShowProperties() {
            if(overviewData != null && overviewNode != null){
                TreeNodeObject nodeObject = (TreeNodeObject) overviewNode.getUserObject();
                new QueueManagerPropertiesDialog(MainWindow.this, nodeObject.ConnectionDetail.QueueManager, overviewData).setVisible(true);
            }
        }

        @Override
        public void Connect() {
            connectQueueManager(overviewNode);
        }

        @Override
        public void ShowQueues() {
            openNode(overviewNode, TreeNodeObject.TreeNodeObjectType.Queues);
        }

        @Override
        public void ShowChannels() {
            openNode(overviewNode, TreeNodeObject.TreeNodeObjectType.Channel);
        }

        @Override
        public void ShowQueue(String queueName) {
            showQueue(overviewNode, queueName);
        }

        @Override
        public boolean CanBrowseMessages() {
            return canBrowseMessages(overviewNode);
        }

        @Override
        public void ShowEvents(String eventQueue) {
            showEvents(overviewNode, eventQueue);
        }

        @Override
        public void BrowseQueue(String queueName) {
            browseQueue(overviewNode, queueName);
        }

        @Override
        public void SetUpTls() {
            setUpTls(overviewNode);
        }
    }

    private class HomeActions implements QueueManagersPanel.Actions {
        @Override
        public javax.swing.JComponent RefreshButton() {
            homeRefreshButton = new RefreshSplitButton(new AutoRefreshSetting(), () -> showTableData(true));
            return homeRefreshButton;
        }

        @Override
        public void Add() {
            queueManagerEditPanelEditMode = false;
            addQueueManageMenuItemActionPerformed(null);
        }

        @Override
        public void Connect(DefaultMutableTreeNode node) {
            connectQueueManager(node);
        }

        @Override
        public void Edit(DefaultMutableTreeNode node) {
            editQueueManager(node);
        }

        @Override
        public void Open(DefaultMutableTreeNode node, TreeNodeObject.TreeNodeObjectType type) {
            openNode(node, type);
        }

        @Override
        public void ShowQueue(DefaultMutableTreeNode node, String queueName) {
            showQueue(node, queueName);
        }

        @Override
        public void BrowseQueue(DefaultMutableTreeNode node, String queueName) {
            browseQueue(node, queueName);
        }

        @Override
        public void ShowEvents(DefaultMutableTreeNode node, String eventQueue) {
            showEvents(node, eventQueue);
        }

        @Override
        public boolean CanBrowseMessages(DefaultMutableTreeNode node) {
            return canBrowseMessages(node);
        }
    }

    // Opens the page of a queue manager, or one of its lists
    private void openNode(DefaultMutableTreeNode node, TreeNodeObject.TreeNodeObjectType type){
        if(node == null){
            return;
        }
        if(node.getRoot() != TreeView.getModel().getRoot()){
            treeFilterField.setText(""); // hidden by the filter of the list
        }
        TreeHelper.Select(TreeView, node, type);
    }

    private void showQueue(DefaultMutableTreeNode node, String queueName){
        pendingSearch = queueName;
        openNode(node, TreeNodeObject.TreeNodeObjectType.Queues);
        pendingSearch = null;
    }

    private boolean canBrowseMessages(DefaultMutableTreeNode node){
        return node == null || !MQConnection.IsRemote(((TreeNodeObject) node.getUserObject()).QueueManager);
    }

    private void showEvents(DefaultMutableTreeNode node, String eventQueue){
        if(node == null){
            return;
        }
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        if(nodeObject.IsConnected() && !MQConnection.IsRemote(nodeObject.QueueManager)){
            UI.Events.QueueManagerEventsDialog dialog = new UI.Events.QueueManagerEventsDialog(this, nodeObject.QueueManager, nodeObject.Name);
            dialog.ShowQueue(eventQueue);
            dialog.setVisible(true);
        }
    }

    private void browseQueue(DefaultMutableTreeNode node, String queueName){
        if(node == null){
            return;
        }
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        if(MQConnection.IsRemote(nodeObject.QueueManager)){
            JOptionPane.showMessageDialog(this, REMOTE_MESSAGES_TIP + ".", "Browse messages", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        TableListObject queue = new TableListObject();
        queue.ObjectName = queueName;
        queue.TableType = MQApi.Enums.TableContentType.QueueList;
        queue.Type = MQApi.Enums.QueueType.Local;
        BrowseMessageDialog dialog = new BrowseMessageDialog(this, false, nodeObject.QueueManager, queue);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    // The settings that decide the encryption: those of the intermediate queue manager when it is reached through one
    private void setUpTls(DefaultMutableTreeNode node){
        if(node == null){
            return;
        }
        ConnectionDetailModel detail = ((TreeNodeObject) node.getUserObject()).ConnectionDetail;
        DefaultMutableTreeNode direct = node;
        for(DefaultMutableTreeNode other : TreeHelper.QueueManagerNodes()){
            if(detail.IsRemote() && detail.IsThrough(((TreeNodeObject) other.getUserObject()).ConnectionDetail)){
                direct = other;
            }
        }
        if(!editQueueManager(direct)){
            return;
        }
        java.util.List<DefaultMutableTreeNode> connected = TreeHelper.ConnectedQueueManagerNodes();
        connected.retainAll(java.util.Arrays.asList(direct, node));
        if(connected.isEmpty() || JOptionPane.showConfirmDialog(this, "Reconnect now to use the new settings?",
                "Connection settings", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION){
            return;
        }
        for(DefaultMutableTreeNode target : connected){
            try {
                TreeHelper.DisconnectQueueManager(TreeView, target);
            } catch (MQException ex) {
                LogWriter.WriteToLog("MainWindow", "setUpTls", ex);
            }
            connectQueueManager(target);
        }
    }

    private void applySearch(){
        if(SearchTextField.isEnabled()){
            this.activedSearchString = this.SearchTextField.getText();
            showTableData(false);
        }
    }

    // Shows "<queue manager> / <object type>" for the selected tree node
    private void updateContentTitle(){
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        DefaultMutableTreeNode queueManagerNode = TreeHelper.QueueManagerNodeOf(node);
        // A folder takes the name of its queue manager
        ContentTitlePrefixLabel.setText(queueManagerNode == null || queueManagerNode == node ? ""
                : ((TreeNodeObject) queueManagerNode.getUserObject()).ConnectionDetail.QueueManager + " / ");
        ContentTitleLabel.setText(node == null ? "" : node.getUserObject().toString());
    }

    private void initQueueManagerSetting(){
        for(ConnectionDetailModel connectionDetail : ConnectionDetailModels){
            TreeHelper.AddQueueManagerNodeToTreeView(TreeView, connectionDetail);
        }
    }
    
    private ConnectionDetailModel GetConnectionDetailModel(){
        ConnectionDetailModel connection = new ConnectionDetailModel();
        connection.Channel = this.ChannelTextBox.getText();
        connection.Host = this.HostTextBox.getText();
        try{
            int portNum = Integer.parseInt(this.PortTextBox.getText());
            connection.Port = Integer.toString(portNum);
        }
        catch (Exception ex){
           connection.Port = "1414"; 
        }
        connection.QueueManager = this.QueueManagerTextBox.getText();
        connection.User = this.UserTextBox.getText();
        savePassword(connection);
        tlsSettingsPanel.Save(connection);
        if(selectedVia() != null){
            connection.ConnectThrough(selectedVia());
        }
        return connection;
    }    
    
    private void showErrorMessage(String message){
        JOptionPane.showMessageDialog(this, message, "Error",JOptionPane.ERROR_MESSAGE );
    }
    
    /** True when the settings were saved. */
    private boolean editQueueManager(DefaultMutableTreeNode node){
        ConnectionDetailModel model = node == null ? null : ((TreeNodeObject) node.getUserObject()).ConnectionDetail;
        connectionDetailSaved = false;
        if(model != null){
            editedNode = node;
            queueManagerEditPanelEditMode = true;
           this.HostTextBox.setText(model.Host);
           this.QueueManagerTextBox.setText(model.QueueManager);
           this.ChannelTextBox.setText(model.Channel);
           this.PortTextBox.setText(model.Port);
           this.UserTextBox.setText(model.User);
           this.PasswordTextBox.setText(model.Password);
           setNoPassword(model.IsNoPassword());
           tlsSettingsPanel.Load(model);
           fillViaChoices(model);
           showConnectionDetailDialog("Edit queue manager");
        }
        return connectionDetailSaved;
    }
    
    private void deleteQueueManagerNode(){
        ConnectionDetailModel selected = TreeHelper.GetCurrentSelectedConnectionDetail(TreeView);
        if(selected == null || JOptionPane.showConfirmDialog(this, "Are you sure that you want to delete the connection to " + selected.QueueManager
                + "?\nThe queue manager itself is not changed.", "Warning", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION){
            return;
        }
        ConnectionDetailModel deletedModel =  TreeHelper.DeleteQueueManagerNodeFromTreeView(TreeView);
        ConnectionDetailModels.remove(deletedModel);
        XMLHelper.WriteConnectionModelToXml(ConnectionDetailModels, SettingFilePath);
    }

    private boolean CheckQueueManagerConnection(DefaultMutableTreeNode queueManagerNode){
        return true;
    }
    
    private void resetTimmer(){
//        this.timer.cancel();
//        this.timer = new Timer();
    }
    
    private void showPutMessageDialog(){
        //PutMessageDialog dialog = DialogFactory.CreateOperationalDialog(PutMessageDialog.class, this, false ,TreeView, ContentTable);
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        String queueName = TableHelper.GetCurrentTableSelectRowObject(ContentTable).ObjectName;
        MessageEditDialog dialog = DialogFactory.CreateMessageNewDialog(this, true, queueManager,queueName);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }
    
    private void showBrowseMessageDialog(){  
        BrowseMessageDialog dialog = DialogFactory.CreateOperationalDialog(BrowseMessageDialog.class, this, false ,TreeView, ContentTable);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }
    
    private void showClearMessageDialog(){
        ClearMessagesDialog dialog = DialogFactory.CreateOperationalDialog(ClearMessagesDialog.class, this, false ,TreeView, ContentTable);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);        
    }
    
    private void showBackUpRestoreMessageDialog(int option){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable);
        BackupRestoreMessageDialog dialog = DialogFactory.CreateBackupRestoreMessageDialog(this, true,queueManager, selectedObject, null);
        dialog.SetUsage(option);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true); 
    }
       
    /** The interval of the automatic refresh, the same for all the pages. */
    private class AutoRefreshSetting implements RefreshSplitButton.Setting {
        @Override
        public int Seconds() {
            return autoRefreshSeconds;
        }

        @Override
        public void SetSeconds(int seconds) {
            autoRefreshSeconds = seconds;
            autoRefreshTimer.stop();
            if(seconds > 0){
                autoRefreshTimer.setDelay(seconds * 1000);
                autoRefreshTimer.setInitialDelay(seconds * 1000);
                autoRefreshTimer.start();
            }
            for(RefreshSplitButton button : new RefreshSplitButton[]{listRefreshButton, overviewRefreshButton, homeRefreshButton}){
                if(button != null){
                    button.Update();
                }
            }
        }
    }

    // Reads the page shown again, unless it is still being read or the window is minimized
    private void autoRefresh(){
        if((getExtendedState() & java.awt.Frame.ICONIFIED) != 0 || TreeView.getSelectionPath() == null){
            return;
        }
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getSelectionPath().getLastPathComponent();
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        if(!nodeObject.IsConnected() && nodeObject.Type == TreeNodeObject.TreeNodeObjectType.QueueManager){
            return;
        }
        if(nodeObject.Type == TreeNodeObject.TreeNodeObjectType.Home){
            showHome(true, true);
        }
        else if(nodeObject.Type == TreeNodeObject.TreeNodeObjectType.QueueManager){
            if(!overviewLoading){
                showQueueManagerOverview(node, true);
            }
        }
        else if(!listLoading && SearchTextField.isEnabled()){
            showTableData(true, true);
        }
    }

    private void showTableData(boolean loadNewData){
        showTableData(loadNewData, false);
    }

    /** quiet: an automatic refresh, which does not cover the list with the loading message. */
    private void showTableData(boolean loadNewData, boolean quiet){
        TreePath path = TreeView.getSelectionPath();
        if(path != null){
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
            TreeNodeObject nodeObject = (TreeNodeObject)node.getUserObject();           
            if(CurrentUpdateTask != null){
                CurrentUpdateTask.StopTask();
            }
            if(nodeObject.Type == TreeNodeObject.TreeNodeObjectType.Home){
                showHome(loadNewData, quiet);
                return;
            }
            if(nodeObject.Type == TreeNodeObject.TreeNodeObjectType.QueueManager){
                showQueueManagerOverview(node);
                return;
            }
            // The list of another page is not shown while this one loads
            if(listNode != node){
                clearList();
            }
            showTableView();
            String search = this.activedSearchString;
            boolean showSystem = ShowSystemObjectToggleButton.isSelected();
            switch(nodeObject.Type){
                case Queues:{
                    displayList(node, new UpdateQueueListTask(this, TreeView, ContentTable, node, search, ShowTempObjectToggle.isSelected(), showSystem, loadNewData), loadNewData, quiet);
                    break;
                }
                case Channel:{
                    displayList(node, new UpdateChannelListTask(this, TreeView, ContentTable, node, search, showSystem, loadNewData), loadNewData, quiet);
                    break;
                }
                case ChannelAuth:{
                    displayList(node, new UpdateChannelAuthListTask(this, TreeView, ContentTable, node, search, showSystem, loadNewData), loadNewData, quiet);
                    break;
                }
                case Pub:{
                    displayList(node, new UpdatePubListTask(this, TreeView, ContentTable, node, search, showSystem, loadNewData), loadNewData, quiet);
                    break;
                }
                case Sub:{
                    displayList(node, new UpdateSubListTask(this, TreeView, ContentTable, node, search, showSystem, loadNewData), loadNewData, quiet);
                    break;
                }
                default:{
                    resetTimmer();
                    clearList();
                    showContentTableLoading(false);
                    break;
                }
            }
        }        
    }

    private void displayList(DefaultMutableTreeNode node, UpdateContentTableTaskBase task, boolean isNewData, boolean quiet){
        resetTimmer();
        CurrentUpdateTask = task;
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        showContentTableLoading(true);
        if(!quiet){
            loadingLayer.Start("Loading " + nodeObject.toString().toLowerCase(java.util.Locale.ROOT) + "…", listNode == node);
        }
        boolean queues = nodeObject.Type == TreeNodeObject.TreeNodeObjectType.Queues;
        queueChips.setVisible(queues);
        temporaryCheckBox.setVisible(queues);
        // A task that was replaced meanwhile must not end the loading of the page that replaced it
        task.AddTaskActionSuccessListener(e -> {
            if(CurrentUpdateTask != task){
                return;
            }
            listNode = node;
            if(isNewData){
                listUpdated = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss"));
            }
            showContentTableLoading(false);
            queueChips.UpdateCounts();
            updateListStatus();
        });
        task.AddTaskActionFailListener(e -> {
            if(CurrentUpdateTask == task){
                showContentTableLoading(false);
            }
        });
        new Thread(() -> {
            try{
                task.run();
            }
            catch(RuntimeException ex){
                LogWriter.WriteToLog(ex);
                SwingUtilities.invokeLater(() -> {
                    if(CurrentUpdateTask == task){
                        showContentTableLoading(false);
                        showErrorMessage("The list could not be read: " + ex);
                    }
                });
            }
        }).start();
    }

    // "17 queues · updated 20:02:31" below the list
    private void updateListStatus(){
        if(listNode == null){
            UpdateTimeStampLabel.setText(" ");
            return;
        }
        int shown = ContentTable.getRowCount();
        int total = ContentTable.getModel().getRowCount();
        String name = objectName(((TreeNodeObject) listNode.getUserObject()).Type);
        UpdateTimeStampLabel.setText((shown == total ? "" : shown + " of ") + total + " " + name + (total == 1 ? "" : "s") + " · updated " + listUpdated);
    }

    private static String objectName(TreeNodeObject.TreeNodeObjectType type){
        switch(type){
            case Queues:
                return "queue";
            case Channel:
                return "channel";
            case ChannelAuth:
                return "channel auth";
            case Pub:
                return "topic";
            default:
                return "subscription";
        }
    }

    private void exportProperties(MQObjectType type){
        JFileChooser fileChooser = new JFileChooser();
        FileFilter filter = new FileNameExtensionFilter("csv files","csv");
        fileChooser.setFileFilter(filter);
        int returnVal = fileChooser.showSaveDialog(this);
        if(returnVal == JFileChooser.APPROVE_OPTION){
            File file = fileChooser.getSelectedFile();
            String fileName = file.getPath();
            MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
            ArrayList<Object> result = null;
            switch(type){
                case Queue:
                    result = (ArrayList<Object>)(Object)MQPCF.GetQueueList(queueManager, "*", null, true).GetFilterDataModels(this.activedSearchString, ShowTempObjectToggle.isSelected(), ShowSystemObjectToggleButton.isSelected());
                    break;
                case Channel:
                    result = (ArrayList<Object>)(Object)MQPCF.GetChannelList(queueManager, "*", null, true).GetFilterDataModels(this.activedSearchString, ShowSystemObjectToggleButton.isSelected());
                    break;
                case ChannelStatus:
                    result = (ArrayList<Object>)(Object)MQPCF.GetChannelStatusList(queueManager, "*", null, false).DataModels;
                    break;
            }            
            if(result != null && result.size() > 0){                
                try{
                    TextWriter.WriteModelToCSV(result, fileName, false);
                    JOptionPane.showMessageDialog(this, "File saved successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
                }catch(Exception ex){
                    LogWriter.WriteToLog("MainWindow", "exportProperties", ex);
                    JOptionPane.showMessageDialog(this, "Error on saving file.", "File Error", JOptionPane.ERROR_MESSAGE);
                }
   
            }
            else{
                 JOptionPane.showMessageDialog(this, "The list is empty", "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
    
    private void generateInactiveSubsReport(){
        JFileChooser fileChooser = new JFileChooser();
        FileFilter filter = new FileNameExtensionFilter("csv files","csv");
        fileChooser.setFileFilter(filter);
        int returnVal = fileChooser.showSaveDialog(this);
        if(returnVal == JFileChooser.APPROVE_OPTION){
            File file = fileChooser.getSelectedFile();
            String fileName = file.getPath();
            MQSubListResult inactiveSubs = MQPCF.GetInactiveSubList(TreeHelper.GetCurrentSelectedQueueManager(TreeView));
            
            if(inactiveSubs.QuerySuccess && inactiveSubs.DataModels.isEmpty()){
                JOptionPane.showMessageDialog(this, "There are no inactive subscriptions.", "Inactive subscriptions", JOptionPane.INFORMATION_MESSAGE);
            }
            else if(inactiveSubs.QuerySuccess){
                try{
                    TextWriter.WriteModelToCSV((ArrayList<Object>)(Object)inactiveSubs.DataModels, fileName, false);
                    JOptionPane.showMessageDialog(this, "File saved successfully.", "Success", JOptionPane.INFORMATION_MESSAGE);
                }catch(IOException | HeadlessException ex){
                    LogWriter.WriteToLog("MainWindow", "generateInactiveSubsReport", ex);
                    JOptionPane.showMessageDialog(this, "Error on saving file.", "File Error", JOptionPane.ERROR_MESSAGE);
                }
            }
            else{
                 JOptionPane.showMessageDialog(this, inactiveSubs.ErrorMessage, "Warning", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
        
    private void deleteCRQOREXX(){
        int dialogResult = JOptionPane.showConfirmDialog (this, "Are you sure that you want to delete all CSQOREXX queue?","Warning",JOptionPane.YES_NO_OPTION);
        if(dialogResult == JOptionPane.YES_OPTION){
            MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
            MQPCF.DeleteCRQOREXX(queueManager);
            showTableData(true);
            JOptionPane.showMessageDialog(this, "Delete command accepted.", "Success", JOptionPane.INFORMATION_MESSAGE);       
        }
    }
    
    private void startQueueMonitor(){
        try {
            ConnectionDetailModel connectionDetail = TreeHelper.GetCurrentConnectionDetail(TreeView);
            MQQueueManager queueManager = MQConnection.GetMQQueueManager(connectionDetail);
            QueueMonitorDialog dialog = new QueueMonitorDialog(null, false, queueManager);
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);  
        } catch (MQException ex) {           
            LogWriter.WriteToLog(ex.fillInStackTrace());
            JOptionPane.showMessageDialog(this, MQUtility.getMQReturnMessage(ex.completionCode, ex.getReason()),"Error", JOptionPane.ERROR_MESSAGE);
        }
    }
    
    private void showSetupQueuePropertiesDialog(){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable); 
        QueueProperitiesDialog dialog = DialogFactory.CreateQueueSetupProperitiesDialog(this,true,queueManager,selectedObject.ObjectName);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);  
    }
    
    private void showSetupChannelPropertiesDialog(){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable); 
        ChannelProperitiesDialog dialog = DialogFactory.CreateChannelSetupProperitiesDialog(this,true,queueManager,selectedObject.ObjectName);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);  

    }
    
    private void createQueue(QueueType type){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        QueueProperitiesDialog dialog = DialogFactory.CreateQueueSetupProperitiesDialog(this, true, queueManager, type);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);        
    }  
    
    private void createChannel(ChannelType type){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        ChannelProperitiesDialog dialog = DialogFactory.CreateChannelSetupProperitiesDialog(this, true, queueManager, type);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);        
    }  
    
    private void startChannel(){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable);
        MQCommandResult result = MQPCF.StartChannel(queueManager, selectedObject.ObjectName);
        if(result.QuerySuccess){
            JOptionPane.showMessageDialog(this, "Start command accepted", "Success", JOptionPane.INFORMATION_MESSAGE);
            showTableData(true);
        }
        else{
            JOptionPane.showMessageDialog(this, result.ErrorMessage, "Error", JOptionPane.ERROR_MESSAGE);
        }
        
    }
    
    private void showStopChannelDialog(){
        StopChannelDialog dialog = DialogFactory.CreateOperationalDialog(StopChannelDialog.class, this, true ,TreeView, ContentTable);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);        
    }
    
    private void showResetChannelDialog(){
        ResetChannelDialog dialog = DialogFactory.CreateOperationalDialog(ResetChannelDialog.class, this, true ,TreeView, ContentTable);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);      
    }
    
    private void showResolveChannelDialog(){
        ResolveChannelDialog dialog = DialogFactory.CreateOperationalDialog(ResolveChannelDialog.class, this, true ,TreeView, ContentTable);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                showTableData(true);
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);      
    }
    
    // The queue manager node of the selection in the list
    private TreeNodeObject selectedQueueManagerNode(){
        DefaultMutableTreeNode node = TreeHelper.QueueManagerNodeOf((DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent());
        return node == null ? null : (TreeNodeObject) node.getUserObject();
    }

    private void showConfigExport(){
        TreeNodeObject node = selectedQueueManagerNode();
        if(node != null && node.IsConnected()){
            UI.Config.ConfigExportDialog.Show(this, node.QueueManager, node.Name, "MQToolNG " + AppInfo.Version());
        }
    }

    private void showConfigCompare(){
        TreeNodeObject node = selectedQueueManagerNode();
        if(node == null || !node.IsConnected()){
            return;
        }
        // Connected queue managers by name; the same name twice (two connections) gets its address
        java.util.Map<String, MQQueueManager> connected = new java.util.LinkedHashMap<>();
        String selectedKey = node.Name;
        for(DefaultMutableTreeNode connectedNode : TreeHelper.ConnectedQueueManagerNodes()){
            TreeNodeObject other = (TreeNodeObject) connectedNode.getUserObject();
            String key = connected.containsKey(other.Name) ? other.Name + " (" + other.ConnectionDetail.Address() + ")" : other.Name;
            connected.put(key, other.QueueManager);
            if(other == node){
                selectedKey = key;
            }
        }
        new UI.Config.ConfigCompareDialog(this, selectedKey, connected).setVisible(true);
    }

    private void showQueueManagerAuthorities(){
        TreeNodeObject node = selectedQueueManagerNode();
        if(node != null && node.IsConnected()){
            new UI.Config.AuthorityDialog(this, node.QueueManager, node.Name, null, null).setVisible(true);
        }
    }

    private void showQueueManagerEvents(){
        TreeNodeObject node = selectedQueueManagerNode();
        if(node != null && node.IsConnected()){
            new UI.Events.QueueManagerEventsDialog(this, node.QueueManager, node.Name).setVisible(true);
        }
    }

    private void showObjectAuthorities(String objectType){
        TreeNodeObject node = selectedQueueManagerNode();
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable);
        if(node != null && node.IsConnected() && selectedObject != null){
            new UI.Config.AuthorityDialog(this, node.QueueManager, node.Name, selectedObject.ObjectName, objectType).setVisible(true);
        }
    }

    private void showDepthChart(boolean alias){
        TreeNodeObject node = selectedQueueManagerNode();
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable);
        if(node == null || !node.IsConnected() || selectedObject == null){
            return;
        }
        // An alias has no depth: the chart is of its base queue
        String queueName = alias ? MQApi.PCF.MQPCF.ResolveAliasBaseQueueName(node.QueueManager, selectedObject.ObjectName) : selectedObject.ObjectName;
        new UI.Config.QueueDepthChartDialog(this, node.QueueManager, node.Name, queueName).setVisible(true);
    }

    private void showStatusDialog(StatusType type){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable);   
        StatusDialog dialog = DialogFactory.CreateStatusDialog(this,true,queueManager,selectedObject.ObjectName, type);
        dialog.AddDialogActionListener(new ActionListener() {

            @Override
            public void actionPerformed(ActionEvent e) {
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true); 
    }
    
    private void deleteQueue(){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable); 
        String messages = "";
        if(selectedObject.Type == QueueType.Local){
            int depth = MQUtility.GetQueueDepth(queueManager, selectedObject.ObjectName);
            messages = depth == 0 ? "" : depth == 1 ? "\nThe message on it will be deleted too." : "\nThe " + depth + " messages on it will be deleted too.";
        }
        int dialogResult = JOptionPane.showConfirmDialog (this, "Are you sure that you want to delete queue " + selectedObject.ObjectName +"?" + messages,"Warning",JOptionPane.YES_NO_OPTION);
        if(dialogResult == JOptionPane.YES_OPTION){
            MQCommandResult result = MQPCF.DeleteQueue(queueManager, selectedObject.ObjectName, (QueueType)selectedObject.Type);
            if(result.QuerySuccess){
                JOptionPane.showMessageDialog(this,"Queue has been deleted", "Success", JOptionPane.INFORMATION_MESSAGE);
                showTableData(true);
            }
            else{
                JOptionPane.showMessageDialog(this,result.ErrorMessage, "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
    
    private void deleteChannel(){
        MQQueueManager queueManager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
        TableListObject selectedObject = TableHelper.GetCurrentTableSelectRowObject(ContentTable); 
        int dialogResult = JOptionPane.showConfirmDialog (this, "Are you sure that you want to delete channel " + selectedObject.ObjectName +"?","Warning",JOptionPane.YES_NO_OPTION);
        if(dialogResult == JOptionPane.YES_OPTION){
            MQCommandResult result = MQPCF.DeleteChannel(queueManager, selectedObject.ObjectName);
            if(result.QuerySuccess){
                JOptionPane.showMessageDialog(this,"Channel has been deleted", "Success", JOptionPane.INFORMATION_MESSAGE);
                showTableData(true);
            }
            else{
                JOptionPane.showMessageDialog(this,result.ErrorMessage, "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
    
    private void treeSelectionChangeActionPerform(TreeSelectionEvent e){
        updateContentTitle();

        String search = pendingSearch != null ? pendingSearch : "";
        pendingSearch = null;
        this.SearchTextField.setText(search);
        this.activedSearchString = search;
        queueChips.Reset();
        showTableData(true);
    }    
    
    private void showContentTableLoading(boolean isLoading){
        listLoading = isLoading;
        if(!isLoading){
            loadingLayer.Stop();
        }
        boolean enabled = TreeHelper.ShowSearchBarForCurrentNote(TreeView) && !isLoading;
        if(listRefreshButton != null){
            listRefreshButton.SetRefreshEnabled(enabled);
        }
        for(javax.swing.JComponent filter : new javax.swing.JComponent[]{ShowSystemObjectToggleButton, ShowTempObjectToggle, systemCheckBox, temporaryCheckBox, SearchTextField}){
            filter.setEnabled(enabled);
        }
    }
    
    // Opens the connection in the background so the window stays responsive while connecting
    private void connectQueueManager(final DefaultMutableTreeNode node){
        if(node == null || connectingNodes.contains(node)){
            return;
        }
        final TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        if(nodeObject.IsConnected()){
            return;
        }
        // Key store passwords that are not available here (not saved on this system, or saved for another
        // Windows user or computer): asked now, kept in memory for this session
        ConnectionDetailModel tlsDetail = nodeObject.ConnectionDetail;
        if(TlsSettings.TrustStoreNeedsPassword(tlsDetail)){
            String secret = PasswordPrompt.AskSecret("Trust store", "Password of the trust store file " + new java.io.File(tlsDetail.TrustStore).getName());
            if(secret == null){
                return;
            }
            tlsDetail.TrustStorePassword = secret;
        }
        if(TlsSettings.KeyStoreNeedsPassword(tlsDetail)){
            String secret = PasswordPrompt.AskSecret("Client certificate", "Password of the key store file " + new java.io.File(tlsDetail.KeyStore).getName());
            if(secret == null){
                return;
            }
            tlsDetail.KeyStorePassword = secret;
        }
        // No saved password: ask for it at every connection, it is kept in memory only while connected
        if(SessionPasswords.NeedsPassword(nodeObject.ConnectionDetail)){
            SessionPasswords.Forget(nodeObject.ConnectionDetail);
            if(!SessionPasswords.AskAndRemember(nodeObject.ConnectionDetail)){
                return;
            }
        }
        connectingNodes.add(node);
        nodeObject.Connecting = true;
        nodeObject.LastError = null;
        TreeHelper.RepaintNode(TreeView, node);
        treeLayer.ConnectingChanged();
        if(overviewNode == node){
            overviewPanel.ShowConnecting(nodeObject.ConnectionDetail.QueueManager);
        }
        refreshHome();
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        final ConnectionDetailModel connectionDetail = nodeObject.ConnectionDetail;
        new SwingWorker<MQQueueManager, Void>() {
            @Override
            protected MQQueueManager doInBackground() throws MQException {
                return MQConnection.GetMQQueueManager(connectionDetail);
            }

            @Override
            protected void done() {
                connectingNodes.remove(node);
                nodeObject.Connecting = false;
                setCursor(Cursor.getDefaultCursor());
                try {
                    TreeHelper.AddConnectedQueueManagerNode(TreeView, node, get());
                    if(TreeHelper.IsHomeSelected(TreeView)){
                        loadSummary(node);
                        refreshHome();
                    }
                    else{
                        showTableData(true);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    // Shown in the row too, until it connects or its settings change
                    int reason = ex.getCause() instanceof MQException ? ((MQException) ex.getCause()).getReason() : 0;
                    if(connectionDetail.IsRemote() && reason == com.ibm.mq.constants.MQConstants.MQRC_NO_MSG_AVAILABLE){
                        nodeObject.LastError = "No answer through " + connectionDetail.ViaQueueManager.trim();
                    }
                    else{
                        nodeObject.LastError = reason != 0 ? UI.Misc.CustomTreeRender.ShortReason(reason) : "Connection failed";
                    }
                    TreeHelper.RepaintNode(TreeView, node);
                    if(overviewNode == node){
                        overviewPanel.ShowNotConnected(connectionDetail.QueueManager, connectionDetail.Address());
                    }
                    refreshHome();
                    if(ex.getCause() instanceof MQException){
                        MQException mqEx = (MQException) ex.getCause();
                        LogWriter.WriteToLog("MainWindow", "getTreeViewQueueManagerPopupMenu", mqEx);
                        String message = mqEx.exceptionSource instanceof String
                                ? (String)mqEx.exceptionSource
                                : MQUtility.getMQReturnMessage(mqEx.getCompCode(), mqEx.getReason());
                        String hint = TlsSettings.Hint(mqEx.getReason(), connectionDetail.IsTlsEnabled());
                        showErrorMessage(hint == null ? message : message + "\n\n" + hint);
                    }
                    else{
                        LogWriter.WriteToLog(ex.getCause());
                        showErrorMessage(String.valueOf(ex.getCause().getMessage()));
                    }
                }
            }
        }.execute();
    }

    
 //Event handlers   
    private void ChannelStatusToolMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ChannelStatusToolMenuItemActionPerformed
        if(!chToolRef.IsOpen){
            ChannelStatusTool chTool = new ChannelStatusTool(this, false, chToolRef);
            chTool.setLocationRelativeTo(this);
            chTool.setVisible(true);
        }
    }//GEN-LAST:event_ChannelStatusToolMenuItemActionPerformed

    private void TreeViewMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_TreeViewMouseClicked
        if(evt.getButton() == MouseEvent.BUTTON3){
            // The row under the mouse on the whole width of the list, not only on its text
            int row = TreeView.getClosestRowForLocation(evt.getX(), evt.getY());
            java.awt.Rectangle rowBounds = row < 0 ? null : TreeView.getRowBounds(row);
            TreePath pathForLocation = rowBounds != null && evt.getY() >= rowBounds.y && evt.getY() < rowBounds.y + rowBounds.height
                    ? TreeView.getPathForRow(row) : null;
            if(pathForLocation == null || ((DefaultMutableTreeNode) pathForLocation.getLastPathComponent()).getLevel() == 1){
                // Empty space, a section header or "All queue managers": only "Add queue manager", the selection stays
                getTreeViewQueueManagerFolderPopupMenu().show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                return;
            }
            if(pathForLocation != null){
                TreeView.setSelectionPath(pathForLocation);
                DefaultMutableTreeNode selectedNode = (DefaultMutableTreeNode) pathForLocation.getLastPathComponent();
                TreeNodeObject node = (TreeNodeObject)selectedNode.getUserObject();
                switch(node.Type){
                    case QueueManagerFolder:
                        JPopupMenu popupManagerFolder = getTreeViewQueueManagerFolderPopupMenu();
                        popupManagerFolder.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                        break;
                    case QueueManager:
                        JPopupMenu popupManager = getTreeViewQueueManagerPopupMenu(node.IsConnected());
                        popupManager.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                        break;
                    case Queues:
                        JPopupMenu popupQueue = getTreeViewQueuePopupMenu();
                        popupQueue.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                        break;
                    case Channel:
                        JPopupMenu channelQueue = getTreeViewChannelPopupMenu();
                        channelQueue.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                        break;   
                    case Sub:
                        JPopupMenu popupSub = getTreeViewSubPopupMenu();
                        popupSub.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
                        break;
                    default:
                        break;
                }              
            }
        }
    }//GEN-LAST:event_TreeViewMouseClicked
       
    private void CancelBittonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_CancelBittonActionPerformed
        ConnectionDetailDialog.setVisible(false);
    }//GEN-LAST:event_CancelBittonActionPerformed

    private void AddtButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_AddtButtonActionPerformed
        if(!isConnectionDetailValid()){
            return;
        }
        if(!queueManagerEditPanelEditMode){
            ConnectionDetailModel connectionDetail = GetConnectionDetailModel();
            TreeHelper.AddQueueManagerNodeToTreeView(TreeView, connectionDetail);
            ConnectionDetailModels.add(connectionDetail);
        }
        else{
            ConnectionDetailModel model = ((TreeNodeObject) editedNode.getUserObject()).ConnectionDetail;
            // The queue managers administered through this one, to give them its new settings
            java.util.List<ConnectionDetailModel> throughThis = new ArrayList<>();
            for(ConnectionDetailModel other : ConnectionDetailModels){
                if(other.IsThrough(model)){
                    throughThis.add(other);
                }
            }
            ConnectionDetailModel via = selectedVia();
            model.QueueManager = this.QueueManagerTextBox.getText();
            if(via != null){
                model.ConnectThrough(via);
            }
            else{
                model.ViaQueueManager = null;
                model.Channel = this.ChannelTextBox.getText();
                model.Host = this.HostTextBox.getText();
                model.Port = this.PortTextBox.getText();
                model.User = this.UserTextBox.getText();
                savePassword(model);
                tlsSettingsPanel.Save(model);
                for(ConnectionDetailModel other : throughThis){
                    other.ConnectThrough(model);
                }
            }
            TreeHelper.RefreshTreeView(TreeView, editedNode, model);
            if(overviewNode == editedNode && !((TreeNodeObject) editedNode.getUserObject()).IsConnected()){
                showTableData(false); // its name and address
            }
        }
        XMLHelper.WriteConnectionModelToXml(ConnectionDetailModels, SettingFilePath);
        connectionDetailSaved = true;
        ConnectionDetailDialog.setVisible(false);  
        updateContentTitle();
        refreshHome();
    }//GEN-LAST:event_AddtButtonActionPerformed

    private void ContentTableMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_ContentTableMouseClicked
        if(evt.getButton() == MouseEvent.BUTTON3){
            TableHelper.SetSelectedRow(ContentTable, evt.getPoint());
            TableListObject objectModel = TableHelper.GetCurrentTableSelectRowObject(ContentTable);
            if(objectModel != null){
                switch(objectModel.TableType){
                    case QueueList :
                        JPopupMenu queuePopup = getQueueListTablePopupMenu(objectModel.Type);
                        queuePopup.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);  
                        break;
                    case ChannelList :
                        JPopupMenu channelPopup = getChannelListTablePopupMenu(objectModel.Type);
                        channelPopup.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);  
                        break;
                    default:
                       break;                       
                }
            }
        }      
    }//GEN-LAST:event_ContentTableMouseClicked

    private void TestMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_TestMenuItemActionPerformed
        MQQueueManager manager = TreeHelper.GetCurrentSelectedQueueManager(TreeView);
//        try {
//            MQTest.GetMessage(manager, "SYSTEM.ADMIN.ACCOUNTING.QUEUE");
//            //MQCommandParser.ProcessFiles(new String[]{"mqcommand.txt", "mqcommand2.txt"});
//        } catch (MQException ex) {
//            Logger.getLogger(MainWindow.class.getName()).log(Level.SEVERE, null, ex);
//        }
    
        //MQTest.test5(manager,"LQ.TEST2");
        MQUtility.SortOutDLQ(manager, "LQ.TEST1");
        
    }//GEN-LAST:event_TestMenuItemActionPerformed

    private void RefreshButtonMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_RefreshButtonMouseClicked
       showTableData(true);
    }//GEN-LAST:event_RefreshButtonMouseClicked

    private void SearchButtonMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_SearchButtonMouseClicked
        this.activedSearchString = this.SearchTextField.getText();
        showTableData(false);
    }//GEN-LAST:event_SearchButtonMouseClicked

    private void ShowSystemObjectToggleButtonItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_ShowSystemObjectToggleButtonItemStateChanged
       showTableData(false);
    }//GEN-LAST:event_ShowSystemObjectToggleButtonItemStateChanged

    private void ShowTempObjectToggleItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_ShowTempObjectToggleItemStateChanged
       showTableData(false);
    }//GEN-LAST:event_ShowTempObjectToggleItemStateChanged

    private void TreeViewValueChanged(javax.swing.event.TreeSelectionEvent evt) {//GEN-FIRST:event_TreeViewValueChanged
        if(TreeHelper.IsArranging()){
            return; // the list is rebuilt: the same node is selected again
        }
        treeSelectionChangeActionPerform(evt);
    }//GEN-LAST:event_TreeViewValueChanged

    private void formWindowClosing(java.awt.event.WindowEvent evt) {//GEN-FIRST:event_formWindowClosing
        LogWriter.Close();
    }//GEN-LAST:event_formWindowClosing

    private void AboutMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_AboutMenuItemActionPerformed
        HelpDialog dialog = new HelpDialog(this, true);
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);   
        dialog.setResizable(true);
    }//GEN-LAST:event_AboutMenuItemActionPerformed

    private void AddQueueManagerMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_AddQueueManagerMenuItemActionPerformed
        queueManagerEditPanelEditMode = false;
        addQueueManageMenuItemActionPerformed(evt);        
    }//GEN-LAST:event_AddQueueManagerMenuItemActionPerformed

    private void SaveQmgrToCsvConverterMenuItemActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_SaveQmgrToCsvConverterMenuItemActionPerformed
            SaveQMGRToCSVConverter tool = new SaveQMGRToCSVConverter(this, true);
            tool.setLocationRelativeTo(this);
            tool.setVisible(true);
    }//GEN-LAST:event_SaveQmgrToCsvConverterMenuItemActionPerformed

    private void SkinsButtonMenuItem1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_SkinsButtonMenuItem1ActionPerformed
        JMenuItem item = (JMenuItem)evt.getSource();
        String selectName = item.getText();
        changeSkins(selectName);
    }//GEN-LAST:event_SkinsButtonMenuItem1ActionPerformed

    private void ShowTempObjectToggleActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ShowTempObjectToggleActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_ShowTempObjectToggleActionPerformed

    private void TreeViewMouseEntered(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_TreeViewMouseEntered
        // Was debug output only (it printed the connection details, password included)
    }//GEN-LAST:event_TreeViewMouseEntered
    
    private void changeSkins(String name){
        JRadioButtonMenuItem selectedItem;
        switch(name == null ? "" : name){
            case "Dark":
                FlatDarkLaf.setup();
                selectedItem = AeroSkinMenuItem;
                break;
            case "IntelliJ":
                FlatIntelliJLaf.setup();
                selectedItem = BernsteinSkinMenuItem;
                break;
            case "Darcula":
                FlatDarculaLaf.setup();
                selectedItem = LunaSkinMenuItem;
                break;
            case "macOS Light":
                FlatMacLightLaf.setup();
                selectedItem = McwinSkinMenuItem;
                break;
            case "macOS Dark":
                FlatMacDarkLaf.setup();
                selectedItem = AcrylSkinMenuItem;
                break;
            default: // "Light", and skin names saved by older versions (JTattoo)
                name = "Light";
                FlatLightLaf.setup();
                selectedItem = SmartSkinMenuItem;
                break;
        }
        selectedItem.setSelected(true);
        settingsModel.SkinName = name;
        XMLHelper.WriteSettingModelToXml(settingsModel);
        UI.Helpers.SelectionStyle.Apply();
        FlatLaf.updateUI();
        // The list and the other pages take turns in the same scroll pane: the one not shown is
        // outside the window and would keep the previous theme
        SwingUtilities.updateComponentTreeUI(ContentTable);
        SwingUtilities.updateComponentTreeUI(ContentTable.getTableHeader());
        SwingUtilities.updateComponentTreeUI(overviewPanel);
        SwingUtilities.updateComponentTreeUI(homePanel);
        // Some of their colors are chosen when they are filled
        refreshHome();
        if(overviewNode != null && overviewData != null && !overviewLoading){
            overviewPanel.ShowOverview(((TreeNodeObject) overviewNode.getUserObject()).ConnectionDetail.QueueManager, overviewData);
        }
    }
     
    private void importFromMQExplorer(){
        java.util.List<ConnectionDetailModel> imported = UI.Dialogs.MQExplorerImportDialog.Show(this, ConnectionDetailModels);
        if(imported.isEmpty()){
            return;
        }
        for(ConnectionDetailModel connection : imported){
            TreeHelper.AddQueueManagerNodeToTreeView(TreeView, connection);
            ConnectionDetailModels.add(connection);
        }
        TreeHelper.SelectHome(TreeView);
        refreshHome();
        XMLHelper.WriteConnectionModelToXml(ConnectionDetailModels, SettingFilePath);
    }

    private void addQueueManageMenuItemActionPerformed(java.awt.event.ActionEvent evt){
        tlsSettingsPanel.Load(null);
        fillViaChoices(null);
        showConnectionDetailDialog("Add queue manager");
    }

    // Host and queue manager are required, the port must be a TCP port number
    private boolean isConnectionDetailValid(){
        String problem = null;
        javax.swing.JComponent field = null;
        ConnectionDetailModel via = selectedVia();
        if(via != null){
            // The connection settings are those of the intermediate queue manager
            if(QueueManagerTextBox.getText().trim().isEmpty()){
                problem = "Enter the name of the queue manager to administer through " + via.QueueManager + ".";
                field = QueueManagerTextBox;
            }
            else if(QueueManagerTextBox.getText().trim().equals(via.QueueManager.trim())){
                problem = "This is the queue manager connected to: choose another one, or connect directly.";
                field = QueueManagerTextBox;
            }
        }
        else if(HostTextBox.getText().trim().isEmpty()){
            problem = "Enter the host of the queue manager.";
            field = HostTextBox;
        }
        else if(QueueManagerTextBox.getText().trim().isEmpty()){
            problem = "Enter the name of the queue manager.";
            field = QueueManagerTextBox;
        }
        else{
            try{
                int port = Integer.parseInt(PortTextBox.getText().trim());
                if(port < 1 || port > 65535){
                    throw new NumberFormatException();
                }
            }
            catch(NumberFormatException ex){
                problem = "The port must be a number between 1 and 65535.";
                field = PortTextBox;
            }
        }
        if(problem == null){
            return true;
        }
        field.putClientProperty(FlatClientProperties.OUTLINE, FlatClientProperties.OUTLINE_ERROR);
        final javax.swing.JComponent invalid = field;
        field.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override
            public void focusLost(java.awt.event.FocusEvent e) {
                invalid.putClientProperty(FlatClientProperties.OUTLINE, null);
                invalid.removeFocusListener(this);
            }
        });
        JOptionPane.showMessageDialog(ConnectionDetailDialog, problem, "Queue manager", JOptionPane.WARNING_MESSAGE);
        field.requestFocusInWindow();
        return false;
    }

    private void setupConnectionDetailDialog(){
        // Connection fields and TLS section in the same two columns (labels, fields), buttons below
        javax.swing.JLabel[] labels = {new javax.swing.JLabel("Connect:"), jLabel1, jLabel2, new javax.swing.JLabel(), jLabel3, jLabel4, jLabel6, jLabel7, new javax.swing.JLabel()};
        javax.swing.JComponent[] inputs = {ViaComboBox, HostTextBox, QueueManagerTextBox, ViaHintLabel, ChannelTextBox, PortTextBox, UserTextBox, PasswordTextBox, NoPasswordCheckBox};
        ViaComboBox.setToolTipText("<html>Through a queue manager: the commands reach this queue manager through the channels of the<br>"
                + "one already configured, as in MQ Explorer. Messages can be put but not browsed.</html>");
        ViaComboBox.addActionListener(e -> updateViaRows());
        ViaHintLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
        NoPasswordCheckBox.setToolTipText("<html>For queue managers that do not check the password (CHCKCLNT OPTIONAL or NONE):<br>"
                + "the user is sent without password and no password is asked when connecting</html>");
        NoPasswordCheckBox.addActionListener(e -> setNoPassword(NoPasswordCheckBox.isSelected()));
        int labelWidth = tlsSettingsPanel.LabelWidth();
        for(javax.swing.JLabel label : labels){
            label.setPreferredSize(null);
            labelWidth = Math.max(labelWidth, label.getPreferredSize().width);
        }
        tlsSettingsPanel.SetLabelWidth(labelWidth);
        javax.swing.JPanel fields = new javax.swing.JPanel(new java.awt.GridBagLayout());
        for(int i = 0; i < labels.length; i++){
            java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
            c.gridy = i;
            c.anchor = java.awt.GridBagConstraints.WEST;
            c.insets = new java.awt.Insets(3, 0, 3, 12);
            labels[i].setPreferredSize(new Dimension(labelWidth, labels[i].getPreferredSize().height));
            fields.add(labels[i], c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = java.awt.GridBagConstraints.HORIZONTAL;
            c.insets = new java.awt.Insets(3, 0, 3, 0);
            if(inputs[i] != ViaHintLabel){
                // The hint wraps: its height follows its text
                inputs[i].setPreferredSize(null);
                inputs[i].setPreferredSize(new Dimension(360, inputs[i].getPreferredSize().height));
            }
            fields.add(inputs[i], c);
            if(inputs[i] == ViaHintLabel){
                viaRows.add(labels[i]);
                viaRows.add(inputs[i]);
            }
            else if(inputs[i] != ViaComboBox && inputs[i] != QueueManagerTextBox){
                directConnectionRows.add(labels[i]);
                directConnectionRows.add(inputs[i]);
            }
        }
        directConnectionRows.add(tlsSettingsPanel);
        JButton ok = new JButton("OK");
        ok.addActionListener(e -> AddtButtonActionPerformed(e));
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> CancelBittonActionPerformed(e));
        javax.swing.JPanel buttons = new javax.swing.JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 8, 0));
        buttons.add(ok);
        buttons.add(cancel);
        javax.swing.JPanel root = new javax.swing.JPanel(new java.awt.BorderLayout(0, 12));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 14));
        root.add(fields, java.awt.BorderLayout.NORTH);
        root.add(tlsSettingsPanel, java.awt.BorderLayout.CENTER);
        root.add(buttons, java.awt.BorderLayout.SOUTH);
        ConnectionDetailDialog.setContentPane(root);
        ConnectionDetailDialog.getRootPane().setDefaultButton(ok);
        // Esc cancels, like the Cancel button
        ConnectionDetailDialog.getRootPane().registerKeyboardAction(e -> CancelBittonActionPerformed(e),
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    // The Connect choices: directly, or through each direct connection (not the one edited)
    private void fillViaChoices(ConnectionDetailModel editing){
        ViaComboBox.removeAllItems();
        ViaComboBox.addItem(new ViaChoice(null));
        ViaChoice selected = null;
        for(ConnectionDetailModel connection : ConnectionDetailModels){
            if(connection == editing || connection.IsRemote()){
                continue;
            }
            ViaChoice choice = new ViaChoice(connection);
            ViaComboBox.addItem(choice);
            if(editing != null && editing.IsThrough(connection) && selected == null){
                selected = choice;
            }
        }
        if(editing != null && editing.IsRemote() && selected == null){
            // Its intermediate connection was deleted or changed: the settings copied in it still work
            selected = new ViaChoice(editing.ViaConnection());
            ViaComboBox.addItem(selected);
        }
        ViaComboBox.setSelectedItem(selected != null ? selected : ViaComboBox.getItemAt(0));
        updateViaRows();
    }

    private ConnectionDetailModel selectedVia(){
        ViaChoice choice = (ViaChoice) ViaComboBox.getSelectedItem();
        return choice != null ? choice.Connection : null;
    }

    // Through another queue manager its host, channel, user and TLS are used: their fields are hidden
    private void updateViaRows(){
        ConnectionDetailModel via = selectedVia();
        for(java.awt.Component row : directConnectionRows){
            row.setVisible(via == null);
        }
        for(java.awt.Component row : viaRows){
            row.setVisible(via != null);
        }
        if(via != null){
            ViaHintLabel.setText("<html><body style='width: 300px'>The client connects to " + via.QueueManager + " with its settings (host, channel, user, TLS)."
                    + " The commands reach this queue manager through the channels of " + via.QueueManager
                    + ", which must run in both directions. Messages can be put but not browsed.</body></html>");
        }
        if(ConnectionDetailDialog.isVisible()){
            ConnectionDetailDialog.pack();
        }
    }

    private void setNoPassword(boolean noPassword){
        NoPasswordCheckBox.setSelected(noPassword);
        PasswordTextBox.setEnabled(!noPassword);
        if(noPassword){
            PasswordTextBox.setText("");
        }
        PasswordTextBox.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, noPassword ? "Not needed"
                : SecurePasswordStore.IsAvailable() ? "Saved encrypted, or empty to be asked"
                : "Not saved; empty to be asked when connecting");
    }

    private void savePassword(ConnectionDetailModel connection){
        connection.NoPassword = NoPasswordCheckBox.isSelected() ? "true" : "false";
        connection.Password = NoPasswordCheckBox.isSelected() ? "" : new String(this.PasswordTextBox.getPassword());
    }

    private void showConnectionDetailDialog(String title){
        ConnectionDetailDialog.setTitle(title);
        setNoPassword(NoPasswordCheckBox.isSelected());
        // Size the dialog to its content: its fixed minimum size was made for the old look and feel
        ConnectionDetailDialog.pack();
        ConnectionDetailDialog.setLocationRelativeTo(this);
        ConnectionDetailDialog.setVisible(true);
    }
                
    public static void main(String args[]) {      
        // HTTP requests (update check) go through the proxy configured in the system
        System.setProperty("java.net.useSystemProxies", "true");
        ExceptionHandler.registerExceptionHandler(Thread.currentThread().getId());
        FlatInterFont.install();
        com.formdev.flatlaf.fonts.jetbrains_mono.FlatJetBrainsMonoFont.install();
        FlatLaf.setPreferredFontFamily(FlatInterFont.FAMILY);
        FlatLaf.registerCustomDefaultsSource("UI.themes");
        // FlatLaf title bar (with the menu bar inside it) on Windows and Linux; macOS keeps its native one
        JFrame.setDefaultLookAndFeelDecorated(true);
        JDialog.setDefaultLookAndFeelDecorated(true);
        FlatLightLaf.setup();
        SessionPasswords.SetPrompt(PasswordPrompt::Ask);
        java.awt.EventQueue.invokeLater(new Runnable() {
            public void run() {
                new MainWindow().setVisible(true);
            }
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JMenuItem AboutMenuItem;
    private javax.swing.JRadioButtonMenuItem AcrylSkinMenuItem;
    private javax.swing.JMenuItem AddQueueManagerMenuItem;
    private javax.swing.JButton AddtButton;
    private javax.swing.JRadioButtonMenuItem AeroSkinMenuItem;
    private javax.swing.JRadioButtonMenuItem BernsteinSkinMenuItem;
    private javax.swing.JButton CancelBitton;
    private javax.swing.JMenuItem ChannelStatusToolMenuItem;
    private javax.swing.JTextField ChannelTextBox;
    private javax.swing.JDialog ConnectionDetailDialog;
    private javax.swing.JPanel ContentPanel;
    private javax.swing.JTable ContentTable;
    private javax.swing.JMenu FileMenu;
    private javax.swing.JPanel FilterPanel;
    private javax.swing.JToolBar FilterToolbar;
    private javax.swing.JMenu HelpMenu;
    private javax.swing.JTextField HostTextBox;
    private javax.swing.JRadioButtonMenuItem LunaSkinMenuItem;
    private javax.swing.JMenuBar MainMenuBar;
    private javax.swing.JMenu MainWindowMenu;
    private javax.swing.JRadioButtonMenuItem McwinSkinMenuItem;
    private javax.swing.JPasswordField PasswordTextBox;
    private javax.swing.JTextField PortTextBox;
    private javax.swing.JTextField QueueManagerTextBox;
    private javax.swing.JButton RefreshButton;
    private javax.swing.JMenuItem SaveQmgrToCsvConverterMenuItem;
    private javax.swing.JButton SearchButton;
    private javax.swing.JTextField SearchTextField;
    private javax.swing.JToggleButton ShowSystemObjectToggleButton;
    private javax.swing.JToggleButton ShowTempObjectToggle;
    private javax.swing.ButtonGroup SkinsButtonGroup;
    private javax.swing.JRadioButtonMenuItem SmartSkinMenuItem;
    private javax.swing.JSplitPane SplitPane;
    private javax.swing.JMenuItem TestMenuItem;
    private javax.swing.JTree TreeView;
    private javax.swing.JPanel TreeViewPanel;
    private javax.swing.JLabel UpdateTimeStampLabel;
    private javax.swing.JTextField UserTextBox;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JMenu jMenu1;
    private javax.swing.JMenu jMenu2;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JToolBar.Separator jSeparator1;
    private javax.swing.JToolBar.Separator jSeparator2;
    // End of variables declaration//GEN-END:variables
}
