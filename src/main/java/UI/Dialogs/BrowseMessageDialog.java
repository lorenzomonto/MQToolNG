/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package UI.Dialogs;

import MQApi.Enums.QueueType;
import MQApi.Models.MQMessageIdModel;
import MQApi.Overview.MQFormat;
import MQApi.QueryModel.MQMessageListResult;
import MQApi.Utilities.MQUtility;
import UI.Helpers.DateTimeHelper;
import UI.Helpers.IconManager;
import UI.Helpers.SwingThread;
import UI.Helpers.TableHelper;
import UI.Misc.MessagePreviewPanel;
import UI.Models.TableListObject;
import UI.Overview.Widgets;
import com.formdev.flatlaf.FlatClientProperties;
import com.ibm.mq.MQException;
import com.ibm.mq.MQQueueManager;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.ComponentOrientation;
import java.awt.Graphics;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayer;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSplitPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.LayerUI;

/**
 *
 * @author jzhou
 */
public class BrowseMessageDialog extends DialogBase {
    
    private int maxMessagePerPage = 1000;
    boolean isAlias;
    private MQMessageIdModel next = null;
    private MQMessageIdModel prev = null;
    private int fromPosition = 1;
    private int totalPage;
    private int currentPage = 1;
    private HashMap<Integer, MQMessageIdModel> pageInfoMap = new HashMap<Integer, MQMessageIdModel>();
    private final javax.swing.JTextField pageField = new javax.swing.JTextField(4);
    private final javax.swing.JButton firstButton = new javax.swing.JButton();
    private final javax.swing.JButton lastButton = new javax.swing.JButton();
    private final JLabel messageCountLabel = Widgets.Muted("");
    private final JLabel rangeLabel = Widgets.Muted("");
    private final JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, true);
    private final MessagePreviewPanel preview = new MessagePreviewPanel(new PreviewActions());
    // The message shown in the preview, null when it is closed
    private MQMessageIdModel openedId;
    private volatile int depth;

    public BrowseMessageDialog(java.awt.Frame parent, boolean modal, MQQueueManager queueManager, TableListObject selectedObject) {
        super(parent, modal,  queueManager,selectedObject );
        this.isAlias = ((QueueType)selectedObject.Type) == QueueType.Alias;
        initComponents();
        initCustomProperties();
        updateTable();
    }

    private void initCustomProperties(){
        // Room for the message columns and the preview (the generated layout packs the dialog small)
        this.setSize(Math.max(getWidth(), 1200), Math.max(getHeight(), 740));
        this.setIconImage(iconManager.BrowseMessageIcon().getImage());   
        String queueManagerName = "";
        try {
            queueManagerName = MQApi.Connection.MQConnection.QueueManagerName(queueManager);
        } catch (MQException ex) {
            Logger.getLogger(this.getClass().getName()).log(Level.SEVERE, null, ex);
        }
        this.setTitle("Message browser");
        this.QueueManagerNameLabel.setText(queueManagerName + " / ");
        this.QueueNameLabel.setText(selectedObject.ObjectName);
        this.Refreshbutton.setEnabled(false);
        MessageListTable.setAutoCreateRowSorter(true);
        TableHelper.ToggleContentTable(MessageListTable, true);
        initPaging();
        initLayout();
        initTableKeys();
    }

    // Header with the queue and its actions, messages with the paging below, preview of the opened message on the right
    private void initLayout(){
        QueueManagerNameLabel.setPreferredSize(null);
        QueueNameLabel.setPreferredSize(null);
        UpdateTimeLabel.setPreferredSize(null);
        QueueManagerNameLabel.putClientProperty(FlatClientProperties.STYLE, "font: +5; foreground: $Label.disabledForeground");
        QueueNameLabel.putClientProperty(FlatClientProperties.STYLE, "font: bold +5");
        QueueNameLabel.setMinimumSize(new java.awt.Dimension(1, 1));
        JPanel titles = new JPanel();
        titles.setLayout(new BoxLayout(titles, BoxLayout.X_AXIS));
        titles.setOpaque(false);
        titles.add(QueueManagerNameLabel);
        titles.add(QueueNameLabel);
        titles.add(Box.createHorizontalStrut(10));
        titles.add(messageCountLabel);
        for(JButton button : new JButton[]{Refreshbutton, Closebutton}){
            button.setPreferredSize(null);
            button.putClientProperty(FlatClientProperties.STYLE, Widgets.BUTTON_STYLE);
        }
        JPanel header = new JPanel(new BorderLayout(10, 0));
        header.putClientProperty(FlatClientProperties.STYLE, "background: $Tree.background");
        header.setBorder(new EdgeLine(false, 14, 16));
        header.add(titles, BorderLayout.CENTER);
        header.add(Widgets.ButtonRow(Widgets.Button("Put message", this::putMessage), Widgets.Button("Backup…", this::backupQueue),
                Refreshbutton, Closebutton), BorderLayout.EAST);

        JPanel paging = new JPanel();
        paging.setLayout(new BoxLayout(paging, BoxLayout.X_AXIS));
        paging.putClientProperty(FlatClientProperties.STYLE, "background: $Table.background");
        paging.setBorder(new EdgeLine(true, 8, 16));
        rangeLabel.setMinimumSize(new java.awt.Dimension(1, 1));
        paging.add(rangeLabel);
        paging.add(Box.createHorizontalGlue());
        for(JButton button : new JButton[]{firstButton, PreviousButton, NextButton, lastButton}){
            button.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_TOOLBAR_BUTTON);
        }
        paging.add(firstButton);
        paging.add(PreviousButton);
        paging.add(Box.createHorizontalStrut(6));
        paging.add(Widgets.Muted("Page"));
        paging.add(Box.createHorizontalStrut(6));
        paging.add(pageField);
        paging.add(Box.createHorizontalStrut(6));
        PageInfoLabel.putClientProperty(FlatClientProperties.STYLE, "foreground: $Label.disabledForeground");
        paging.add(PageInfoLabel);
        paging.add(Box.createHorizontalStrut(6));
        paging.add(NextButton);
        paging.add(lastButton);

        TablePannel.setBorder(BorderFactory.createEmptyBorder());
        TablePannel.getViewport().putClientProperty(FlatClientProperties.STYLE, "background: $Table.background");
        ProgressBarPanel.putClientProperty(FlatClientProperties.STYLE, "background: $Table.background");
        JPanel messages = new JPanel(new BorderLayout());
        messages.add(jPanel1, BorderLayout.CENTER);
        messages.add(paging, BorderLayout.SOUTH);
        messages.setMinimumSize(new java.awt.Dimension(320, 100));

        splitPane.setBorder(BorderFactory.createEmptyBorder());
        splitPane.setResizeWeight(0.5);
        splitPane.setLeftComponent(messages);
        splitPane.setRightComponent(null);
        splitPane.setDividerSize(0);
        getContentPane().removeAll();
        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(header, BorderLayout.NORTH);
        getContentPane().add(splitPane, BorderLayout.CENTER);
        // The row of the opened message has a bar in the accent color at its left
        MessageListTable.setFillsViewportHeight(true);
        jPanel1.remove(TablePannel);
        TablePannel.setVisible(true); // the card layout hides what is removed from it
        jPanel1.add(new JLayer<JComponent>(TablePannel, new OpenedRowMark()), "card2", 0);
    }

    // Enter opens the selected message; Esc closes the preview first, then the window
    private void initTableKeys(){
        MessageListTable.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "openMessage");
        MessageListTable.getActionMap().put("openMessage", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openMessage();
            }
        });
        KeyStroke escape = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
        splitPane.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(escape, "closeMessage");
        splitPane.getActionMap().put("closeMessage", new AbstractAction() {
            @Override
            public boolean isEnabled() {
                return openedId != null;
            }

            @Override
            public void actionPerformed(ActionEvent e) {
                closePreview();
            }
        });
        // The table would take the key to cancel an edit, although its cells are not editable
        MessageListTable.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(escape, "none");
    }

    /** Opens the selected message in the preview: only then its data is read. */
    private void openMessage(){
        TableListObject row = MessageListTable.getSelectedRow() < 0 ? null : TableHelper.GetCurrentTableSelectRowObject(MessageListTable);
        if(row == null){
            return;
        }
        openedId = row.MessageIdInfo;
        if(splitPane.getRightComponent() == null){
            splitPane.setRightComponent(preview);
            splitPane.setDividerSize(UIManager.getInt("SplitPane.dividerSize"));
            splitPane.setDividerLocation(splitPane.getWidth() / 2);
        }
        preview.Open(queueManager, selectedObject.ObjectName, openedId, "Message " + row.ObjectName);
        jPanel1.repaint();
    }

    private void closePreview(){
        openedId = null;
        splitPane.setRightComponent(null);
        splitPane.setDividerSize(0);
        preview.Clear();
        MessageListTable.requestFocusInWindow();
        jPanel1.repaint();
    }

    private static boolean sameMessage(MQMessageIdModel one, MQMessageIdModel other){
        if(one == null || other == null){
            return false;
        }
        return one.MessageToken != null && other.MessageToken != null ? Arrays.equals(one.MessageToken, other.MessageToken)
                : Arrays.equals(one.MessageId, other.MessageId) && Arrays.equals(one.CorrelationdId, other.CorrelationdId);
    }

    private void messagesChanged(){
        updateTable();
        FireActionEvent();
    }

    private void putMessage(){
        MessageEditDialog dialog = DialogFactory.CreateMessageNewDialog(ParentJFrame, true, queueManager, selectedObject.ObjectName);
        dialog.AddDialogActionListener(e -> messagesChanged());
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    // The whole queue; the messages selected in the list are backed up from its menu
    private void backupQueue(){
        BackupRestoreMessageDialog dialog = DialogFactory.CreateBackupRestoreMessageDialog(ParentJFrame, true, queueManager, selectedObject, null);
        dialog.SetUsage(BackupRestoreMessageDialog.Usage_Backup);
        dialog.AddDialogActionListener(e -> messagesChanged());
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }

    private void copyToQueue(MQMessageIdModel id, boolean hasDeadLetterHeader){
        String[] target = new String[1];
        SelectObjectDialog dialog = DialogFactory.CreateSelectObjectDialog(ParentJFrame, true, queueManager,
                new QueueType[]{QueueType.Local, QueueType.Alias, QueueType.Remote});
        dialog.setTitle("Copy the message to a queue");
        dialog.AddDialogActionListener(e -> target[0] = e.getActionCommand());
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        if(target[0] == null){
            return;
        }
        boolean withoutHeader = false;
        if(hasDeadLetterHeader){
            String[] options = {"Remove it", "Keep it", "Cancel"};
            int answer = JOptionPane.showOptionDialog(this, "This message has a dead letter header, which applications usually do not expect.\nRemove it from the copy put on "
                    + target[0] + "?", "Copy message", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
            if(answer != 0 && answer != 1){
                return;
            }
            withoutHeader = answer == 0;
        }
        boolean remove = withoutHeader;
        Thread thread = new Thread(() -> {
            String error = null;
            try {
                MQUtility.CopyMessage(queueManager, selectedObject.ObjectName, id, target[0], remove);
            } catch (MQException ex) {
                error = MQUtility.getMQReturnMessage(ex.getCompCode(), ex.getReason());
            }
            String problem = error;
            SwingThread.RunOnEdt(() -> {
                if(problem != null){
                    JOptionPane.showMessageDialog(this, problem, "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                JOptionPane.showMessageDialog(this, "The message has been copied to " + target[0], "Success", JOptionPane.INFORMATION_MESSAGE);
                messagesChanged();
            });
        });
        thread.start();
    }

    private class PreviewActions implements MessagePreviewPanel.Actions {
        @Override
        public void Edit() {
            showMessageEditDialog(openedId);
        }

        @Override
        public void CopyToQueue(boolean hasDeadLetterHeader) {
            copyToQueue(openedId, hasDeadLetterHeader);
        }

        @Override
        public void Delete() {
            deleteMessages(new ArrayList<>(Arrays.asList(openedId)));
        }

        @Override
        public void ClosePreview() {
            closePreview();
        }
    }

    /** Paints the mark of the opened message over the table, which scrolls sideways under it. */
    private class OpenedRowMark extends LayerUI<JComponent> {
        @Override
        public void paint(Graphics g, JComponent layer) {
            super.paint(g, layer);
            if(openedId == null){
                return;
            }
            Component view = TablePannel.getViewport();
            Point origin = SwingUtilities.convertPoint(view, 0, 0, layer);
            Graphics clipped = g.create(origin.x, origin.y, view.getWidth(), view.getHeight());
            clipped.setColor(UIManager.getColor("Component.accentColor"));
            for(int row = 0; row < MessageListTable.getRowCount(); row++){
                TableListObject object = TableHelper.GetTableSelectRowObject(MessageListTable, row);
                if(object != null && sameMessage(object.MessageIdInfo, openedId)){
                    Rectangle cell = MessageListTable.getCellRect(row, 0, true);
                    clipped.fillRect(0, cell.y - TablePannel.getViewport().getViewPosition().y, 3, cell.height);
                }
            }
            clipped.dispose();
        }
    }

    /** Line at the top or at the bottom of a bar, with space inside. */
    private static class EdgeLine extends EmptyBorder {
        private final boolean top;

        EdgeLine(boolean top, int vertical, int horizontal) {
            super(vertical, horizontal, vertical, horizontal);
            this.top = top;
        }

        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int width, int height) {
            g.setColor(UIManager.getColor("App.line"));
            g.fillRect(x, top ? y : y + height - 1, width, 1);
        }
    }

    // First and last page buttons, and the page number that can be typed (Enter goes to it)
    private void initPaging(){
        firstButton.setIcon(iconManager.FirstIcon());
        firstButton.setToolTipText("First page");
        firstButton.setFocusable(false);
        firstButton.addActionListener(e -> goToPage(1));
        lastButton.setIcon(iconManager.LastIcon());
        lastButton.setToolTipText("Last page");
        lastButton.setFocusable(false);
        lastButton.addActionListener(e -> goToPage(totalPage));
        PreviousButton.setToolTipText("Previous page");
        NextButton.setToolTipText("Next page");
        pageField.setComponentOrientation(ComponentOrientation.LEFT_TO_RIGHT);
        pageField.setHorizontalAlignment(javax.swing.JTextField.CENTER);
        pageField.setToolTipText("Type a page number and press Enter to go to it");
        pageField.putClientProperty(FlatClientProperties.STYLE, "margin: 0,4,0,4");
        pageField.setMaximumSize(new java.awt.Dimension(56, 28));
        pageField.setPreferredSize(new java.awt.Dimension(56, 28));
        pageField.addActionListener(e -> {
            try{
                int page = Integer.parseInt(pageField.getText().trim());
                if(page >= 1 && page <= totalPage){
                    goToPage(page);
                    return;
                }
            }
            catch(NumberFormatException ex){
                // Not a number: the current page is shown again
            }
            java.awt.Toolkit.getDefaultToolkit().beep();
            pageField.setText(Integer.toString(currentPage));
            pageField.selectAll();
        });
    }

    private void goToPage(int page){
        if(page == currentPage){
            pageField.setText(Integer.toString(currentPage));
            return;
        }
        currentPage = page;
        fromPosition = (currentPage - 1) * maxMessagePerPage + 1;
        updateTable();
    }

    private JPopupMenu getMessagelListTablePopupMenu(){
        JPopupMenu popup = new JPopupMenu();
        JMenuItem backupMenuItem = new JMenuItem("Backup messages to file",iconManager.BackupMessageIcon());
        JMenuItem saveContentMenuItem = new JMenuItem("Save message content to file",iconManager.SaveContentIcon());
        JMenuItem deleteMenuItem = new JMenuItem("Delete messages",iconManager.Delete());
        deleteMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                deleteMessages();
            }
        });
        backupMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                backupMessages(false);
            }
        });
        saveContentMenuItem.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                backupMessages(true);
            }
        });
        JMenuItem openMenuItem = new JMenuItem("Open in new window", IconManager.InTextColor("external-link"));
        openMenuItem.addActionListener(e -> showMessageEditDialog(TableHelper.GetCurrentTableSelectRowObject(MessageListTable).MessageIdInfo));
        Widgets.SetInk(deleteMenuItem, Widgets.RED);
        popup.add(openMenuItem);
        popup.addSeparator();
        popup.add(saveContentMenuItem);
        popup.add(backupMenuItem);
        popup.add(deleteMenuItem);
        
        return popup;       
    }
    
    private void deleteMessages(){
         ArrayList<TableListObject> selectedObjects = TableHelper.GetCurrentTableSelectRowObjects(MessageListTable);
         if(selectedObjects != null && selectedObjects.size() > 0){
            deleteMessages(turnToMessageIdModel(selectedObjects));
         }
    }

    private void deleteMessages(ArrayList<MQMessageIdModel> idModels){
        DestoryMessagesDialog dialog = new DestoryMessagesDialog(ParentJFrame, true ,queueManager, selectedObject, idModels,false);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                messagesChanged();
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);  
    }
    
    private void backupMessages(boolean isSaveMessageContent){
        ArrayList<TableListObject> selectedObjects = TableHelper.GetCurrentTableSelectRowObjects(MessageListTable);
        if(selectedObjects != null && selectedObjects.size() > 0){
            ArrayList<MQMessageIdModel> idModels = turnToMessageIdModel(selectedObjects);
            BackupRestoreMessageDialog dialog = DialogFactory.CreateBackupRestoreMessageDialog(ParentJFrame, true,queueManager, selectedObject, idModels);
            dialog.SetUsage(isSaveMessageContent ? BackupRestoreMessageDialog.Usage_SaveMsgContent : BackupRestoreMessageDialog.Usage_Backup);
            dialog.AddDialogActionListener(new ActionListener() {

                @Override
                public void actionPerformed(ActionEvent e) {
                    updateTable();
                    FireActionEvent();
                }
            });
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true); 
        }
    }
    
    private ArrayList<MQMessageIdModel> turnToMessageIdModel(ArrayList<TableListObject> selectedObjects){
        ArrayList<MQMessageIdModel> models = new ArrayList<MQMessageIdModel>();
        for(TableListObject object : selectedObjects){
            MQMessageIdModel idModel = object.MessageIdInfo;
            models.add(idModel);
        }
        return models;
    }
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jLabel1 = new javax.swing.JLabel();
        jLabel2 = new javax.swing.JLabel();
        QueueManagerNameLabel = new javax.swing.JLabel();
        QueueNameLabel = new javax.swing.JLabel();
        Refreshbutton = new javax.swing.JButton();
        Closebutton = new javax.swing.JButton();
        UpdateTimeLabel = new javax.swing.JLabel();
        PagingToolBar = new javax.swing.JToolBar();
        NextButton = new javax.swing.JButton();
        PageInfoLabel = new javax.swing.JLabel();
        PreviousButton = new javax.swing.JButton();
        jPanel1 = new javax.swing.JPanel();
        TablePannel = new javax.swing.JScrollPane();
        MessageListTable = new javax.swing.JTable(){
            public Class getColumnClass(int column)
            {
                if(getValueAt(0, column) != null)
                return getValueAt(0, column).getClass();
                else
                return Object.class;
            }
        };
        ProgressBarPanel = new javax.swing.JPanel();
        ProgressBar = new javax.swing.JProgressBar();

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new java.awt.Dimension(700, 500));
        setModal(true);

        jLabel1.setText("Queue manager name:");
        jLabel1.setPreferredSize(new java.awt.Dimension(150, 25));

        jLabel2.setText("Queue name:");
        jLabel2.setPreferredSize(new java.awt.Dimension(150, 25));

        QueueManagerNameLabel.setPreferredSize(new java.awt.Dimension(400, 25));

        QueueNameLabel.setPreferredSize(new java.awt.Dimension(400, 25));

        Refreshbutton.setText("Refresh");
        Refreshbutton.setPreferredSize(new java.awt.Dimension(100, 25));
        Refreshbutton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                RefreshbuttonActionPerformed(evt);
            }
        });

        Closebutton.setText("Close");
        Closebutton.setPreferredSize(new java.awt.Dimension(100, 25));
        Closebutton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                ClosebuttonActionPerformed(evt);
            }
        });

        UpdateTimeLabel.setPreferredSize(new java.awt.Dimension(250, 25));

        PagingToolBar.setFloatable(false);
        PagingToolBar.setRollover(true);
        PagingToolBar.setComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);

        NextButton.setIcon(iconManager.RightIcon());
        NextButton.setFocusable(false);
        NextButton.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        NextButton.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
        NextButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                NextButtonActionPerformed(evt);
            }
        });
        PagingToolBar.add(NextButton);
        PagingToolBar.add(PageInfoLabel);

        PreviousButton.setIcon(iconManager.LeftIcon());
        PreviousButton.setFocusable(false);
        PreviousButton.setHorizontalTextPosition(javax.swing.SwingConstants.CENTER);
        PreviousButton.setVerticalTextPosition(javax.swing.SwingConstants.BOTTOM);
        PreviousButton.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                PreviousButtonActionPerformed(evt);
            }
        });
        PagingToolBar.add(PreviousButton);

        jPanel1.setLayout(new java.awt.CardLayout());

        MessageListTable.setModel(new javax.swing.table.DefaultTableModel(

        ));
        MessageListTable.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                MessageListTableMouseClicked(evt);
            }
        });
        TablePannel.setViewportView(MessageListTable);

        jPanel1.add(TablePannel, "card2");

        ProgressBar.setIndeterminate(true);
        ProgressBar.setPreferredSize(new java.awt.Dimension(150, 25));

        javax.swing.GroupLayout ProgressBarPanelLayout = new javax.swing.GroupLayout(ProgressBarPanel);
        ProgressBarPanel.setLayout(ProgressBarPanelLayout);
        ProgressBarPanelLayout.setHorizontalGroup(
            ProgressBarPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(ProgressBarPanelLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(ProgressBar, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        ProgressBarPanelLayout.setVerticalGroup(
            ProgressBarPanelLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(ProgressBarPanelLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(ProgressBar, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        jPanel1.add(ProgressBarPanel, "card3");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(PagingToolBar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(UpdateTimeLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(Refreshbutton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(18, 18, 18)
                        .addComponent(Closebutton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, layout.createSequentialGroup()
                        .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addGroup(layout.createSequentialGroup()
                                .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(QueueManagerNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                            .addGroup(layout.createSequentialGroup()
                                .addComponent(jLabel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                                .addComponent(QueueNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)))
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(QueueManagerNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(QueueNameLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(PagingToolBar, javax.swing.GroupLayout.PREFERRED_SIZE, 25, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, 336, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(Refreshbutton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(Closebutton, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(UpdateTimeLabel, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addContainerGap())
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void ClosebuttonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_ClosebuttonActionPerformed
        Close();
    }//GEN-LAST:event_ClosebuttonActionPerformed

    private void RefreshbuttonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_RefreshbuttonActionPerformed
         updateTable();
    }//GEN-LAST:event_RefreshbuttonActionPerformed

    private void PreviousButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_PreviousButtonActionPerformed
        pageInfoMap.remove(currentPage);
        this.currentPage -=1;
        fromPosition = (this.currentPage - 1) * maxMessagePerPage + 1;
        updateTable();  
    }//GEN-LAST:event_PreviousButtonActionPerformed

    private void NextButtonActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_NextButtonActionPerformed
        this.currentPage +=1;
        fromPosition = (this.currentPage - 1) * maxMessagePerPage  + 1;
        updateTable();                
    }//GEN-LAST:event_NextButtonActionPerformed

    private void MessageListTableMouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_MessageListTableMouseClicked
        if(evt.getButton() == MouseEvent.BUTTON1 && evt.getClickCount() == 2){
            openMessage();
        }
        else if(evt.getButton() == MouseEvent.BUTTON3){
            TableHelper.SetSelectedRow(MessageListTable, evt.getPoint());
            ArrayList<TableListObject> selectedObjects = TableHelper.GetCurrentTableSelectRowObjects(MessageListTable);
            if(selectedObjects != null && selectedObjects.size() > 0){
                JPopupMenu popup = getMessagelListTablePopupMenu();
                popup.show(evt.getComponent(), evt.getPoint().x, evt.getPoint().y);
            }
        }
    }//GEN-LAST:event_MessageListTableMouseClicked
    
    private void updateTable(){
        tableLoadStart();      
        Thread thread = new Thread(new Runnable() {

            @Override
            public void run() {
                int queueDepth = MQUtility.GetQueueDepth(queueManager, selectedObject.ObjectName);
                depth = queueDepth;
                totalPage = getTotalPage(queueDepth, maxMessagePerPage);
                if(currentPage > totalPage){
                    currentPage = totalPage;
                    fromPosition = (currentPage - 1) * maxMessagePerPage  + 1;
                }
                MQMessageIdModel from = pageInfoMap.get(currentPage);
                MQMessageListResult result = MQUtility.GetMessageList(queueManager, selectedObject.ObjectName, maxMessagePerPage, isAlias, from,fromPosition);
                if(result.QuerySuccess){
                    TableHelper.UpdateContentTable(MessageListTable, result.DataModels);                       
                }
                // Swing components are updated on the event thread
                SwingThread.RunOnEdt(() -> {
                    if(!result.QuerySuccess){
                        JOptionPane.showMessageDialog(ParentJFrame, result.ErrorMessage, "Error", JOptionPane.ERROR_MESSAGE);
                    }
                    tableLoadFinish();
                    showRange(result.QuerySuccess ? result.DataModels.size() : 0);
                    keepPreview();
                    if(openedId == null){
                        MessageListTable.requestFocusInWindow();
                    }
                });
            }
        });
        thread.start();       
    }
    
    private void showRange(int rows){
        messageCountLabel.setText(MQFormat.Number(depth) + (depth == 1 ? " message" : " messages"));
        int first = (Math.max(currentPage, 1) - 1) * maxMessagePerPage + 1;
        rangeLabel.setText(rows == 0 ? "No messages"
                : MQFormat.Number(first) + "–" + MQFormat.Number(first + rows - 1) + " of " + MQFormat.Number(Math.max(depth, first + rows - 1))
                        + " · Double-click a message to open it");
        rangeLabel.setToolTipText(UpdateTimeLabel.getText());
        Refreshbutton.setToolTipText(UpdateTimeLabel.getText());
    }

    // The opened message stays open after a refresh, unless it is no longer in the list (deleted, or replaced by an edit)
    private void keepPreview(){
        if(openedId == null){
            return;
        }
        for(int row = 0; row < MessageListTable.getRowCount(); row++){
            TableListObject object = TableHelper.GetTableSelectRowObject(MessageListTable, row);
            if(object != null && sameMessage(object.MessageIdInfo, openedId)){
                return;
            }
        }
        closePreview();
    }

    private int getTotalPage(int queueDepth, int maxMessagePerPage){
        int result = queueDepth % maxMessagePerPage > 0 ? 1 : 0;
        result += queueDepth / maxMessagePerPage;
        return result;
    }
    
    private void tableLoadStart(){
        this.PagingToolBar.setEnabled(false);
        this.NextButton.setEnabled(false);
        this.PreviousButton.setEnabled(false);
        this.firstButton.setEnabled(false);
        this.lastButton.setEnabled(false);
        this.pageField.setEnabled(false);
        this.Refreshbutton.setEnabled(false);
        ((java.awt.CardLayout) this.jPanel1.getLayout()).show(jPanel1, "card3");
        this.MessageListTable.setEnabled(false);
        ProgressBar.setIndeterminate(true);
    }
    
    private void tableLoadFinish(){
        String timeStamp = DateTimeHelper.GetCurrentTimeStamp();
        ((java.awt.CardLayout) this.jPanel1.getLayout()).show(jPanel1, "card2");
        this.MessageListTable.setEnabled(true);
        this.UpdateTimeLabel.setText("Last updated: " + timeStamp + "");
        this.Refreshbutton.setEnabled(true);     
        this.PageInfoLabel.setText("of " + Math.max(this.totalPage, 1));
        this.pageField.setText(Integer.toString(Math.max(this.currentPage, 1)));
        ProgressBar.setIndeterminate(false);
        if(totalPage > 1){
            this.PreviousButton.setEnabled(currentPage > 1);
            this.firstButton.setEnabled(currentPage > 1);
            this.NextButton.setEnabled(currentPage < totalPage);
            this.lastButton.setEnabled(currentPage < totalPage);
            this.pageField.setEnabled(true);
            this.PagingToolBar.setEnabled(true);
            TableListObject obj  = TableHelper.GetLastTableRowObject(MessageListTable);
            next = obj.MessageIdInfo;
            pageInfoMap.put(currentPage + 1, next);
        }
        else{
            this.NextButton.setEnabled(false);
            this.PreviousButton.setEnabled(false);
            this.PagingToolBar.setEnabled(false);
        }
        
    }
    
    private void showMessageEditDialog(MQMessageIdModel messageId){
        MessageEditDialog dialog = DialogFactory.CreateMessageEditDialog(ParentJFrame, true, queueManager, selectedObject.ObjectName,messageId);
        dialog.AddDialogActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                updateTable();
                FireActionEvent();
            }
        });
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }



    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton Closebutton;
    private javax.swing.JTable MessageListTable;
    private javax.swing.JButton NextButton;
    private javax.swing.JLabel PageInfoLabel;
    private javax.swing.JToolBar PagingToolBar;
    private javax.swing.JButton PreviousButton;
    private javax.swing.JProgressBar ProgressBar;
    private javax.swing.JPanel ProgressBarPanel;
    private javax.swing.JLabel QueueManagerNameLabel;
    private javax.swing.JLabel QueueNameLabel;
    private javax.swing.JButton Refreshbutton;
    private javax.swing.JScrollPane TablePannel;
    private javax.swing.JLabel UpdateTimeLabel;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JPanel jPanel1;
    // End of variables declaration//GEN-END:variables
}
