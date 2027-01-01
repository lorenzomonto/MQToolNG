/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package UI.Helpers;

import MQApi.PCF.PCFAgentPool;
import MQApi.Connection.SessionPasswords;
import MQApi.Connection.MQConnection;
import MQApi.Models.Query.ConnectionDetailModel;
import UI.Models.TreeNodeObject;
import com.ibm.mq.MQException;
import com.ibm.mq.MQQueueManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JTree;
import javax.swing.plaf.basic.BasicTreeUI;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.DefaultTreeSelectionModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

/**
 * The queue manager list: the row of all the queue managers, then a section of the connected ones and
 * one of the others, in alphabetical order. The root is hidden.
 *
 * @author jzhou
 */
public class TreeHelper {

    private static JTree treeBuff;
    // Every queue manager node, wherever it is shown (or hidden by the filter)
    private static final List<DefaultMutableTreeNode> queueManagerNodes = new ArrayList<>();
    private static DefaultMutableTreeNode homeNode;
    private static DefaultMutableTreeNode connectedSection;
    private static DefaultMutableTreeNode notConnectedSection;
    private static String filter = "";
    private static boolean arranging;
    private static DefaultMutableTreeNode hiddenSelection;
    // User objects of the open nodes, kept while the filter hides them
    private static final Set<Object> expanded = Collections.newSetFromMap(new IdentityHashMap<>());

    public static void InitTreeView(JTree TreeView){
        TreeView.setSelectionModel(new SectionSkippingSelectionModel(TreeView));
        TreeView.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        TreeView.setRootVisible(false);
        TreeView.setShowsRootHandles(false);
        hideTreeHandles(TreeView);
        TreeView.addPropertyChangeListener("UI", e -> hideTreeHandles(TreeView));
        TreeView.setToggleClickCount(0); // only the arrow opens and closes a row
        DefaultTreeModel model = (DefaultTreeModel)TreeView.getModel();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode)model.getRoot();
        root.removeAllChildren();
        root.setUserObject(new TreeNodeObject(UI.AppInfo.NAME, TreeNodeObject.TreeNodeObjectType.Root));
        homeNode = new DefaultMutableTreeNode(new TreeNodeObject("All queue managers", TreeNodeObject.TreeNodeObjectType.Home));
        connectedSection = new DefaultMutableTreeNode(new TreeNodeObject("Connected", TreeNodeObject.TreeNodeObjectType.QueueManagerFolder));
        notConnectedSection = new DefaultMutableTreeNode(new TreeNodeObject("Not connected", TreeNodeObject.TreeNodeObjectType.QueueManagerFolder));
        queueManagerNodes.clear();
        expanded.clear();
        root.add(homeNode);
        model.reload(root);
        treeBuff = TreeView;
    }

    // The rows paint their own arrow; the one of the theme would show at the edge of the tree
    private static void hideTreeHandles(JTree TreeView){
        if(TreeView.getUI() instanceof BasicTreeUI){
            ((BasicTreeUI)TreeView.getUI()).setExpandedIcon(null);
            ((BasicTreeUI)TreeView.getUI()).setCollapsedIcon(null);
        }
    }

    public static void AddQueueManagerNodeToTreeView(JTree TreeView, ConnectionDetailModel connectionDetail){
        TreeNodeObject nodeObject = new TreeNodeObject(connectionDetail.QueueManager, TreeNodeObject.TreeNodeObjectType.QueueManager);
        nodeObject.ConnectionDetail = connectionDetail;
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(nodeObject);
        queueManagerNodes.add(node);
        Arrange(TreeView, null);
        if(node.getRoot() == TreeView.getModel().getRoot()){
            TreeView.setSelectionPath(new TreePath(node.getPath()));
        }
    }

    /** Opens the page of all the queue managers. */
    public static void SelectHome(JTree TreeView){
        hiddenSelection = null;
        TreeView.setSelectionPath(new TreePath(homeNode.getPath()));
    }

    public static ConnectionDetailModel DeleteQueueManagerNodeFromTreeView(JTree TreeView){
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();

        if(nodeObject.IsConnected()){
            try {
                PCFAgentPool.ReleaseAll(nodeObject.QueueManager);
                nodeObject.QueueManager.disconnect();
                SessionPasswords.Forget(nodeObject.ConnectionDetail);
            } catch (MQException ex) {
                Logger.getLogger(TreeHelper.class.getName()).log(Level.SEVERE, null, ex);
            }
        }
        queueManagerNodes.remove(node);
        node.removeFromParent();
        Arrange(TreeView, null);
        SelectHome(TreeView);
        return nodeObject.ConnectionDetail;
    }

    public static void AddConnectedQueueManagerNode(JTree TreeView) throws MQException{
        DefaultMutableTreeNode selectedNode = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        TreeNodeObject nodeObject = (TreeNodeObject) selectedNode.getUserObject();
        ConnectionDetailModel connectionDetail = nodeObject.ConnectionDetail;
        MQQueueManager queueManager = MQConnection.GetMQQueueManager(connectionDetail);
        AddConnectedQueueManagerNode(TreeView, selectedNode, queueManager);
    }

    /**
     * Builds the child nodes of a queue manager node once its connection is open (must run on the EDT).
     * Its page opens, unless it was connected from the page of all the queue managers.
     */
    public static void AddConnectedQueueManagerNode(JTree TreeView, DefaultMutableTreeNode selectedNode, MQQueueManager queueManager){
        TreeNodeObject nodeObject = (TreeNodeObject) selectedNode.getUserObject();
        if(queueManager != null){
            nodeObject.QueueManager = queueManager;
            nodeObject.LastError = null;
            TreeNodeObject queuesObject = new TreeNodeObject("Queues",TreeNodeObject.TreeNodeObjectType.Queues);
            TreeNodeObject channelObject = new TreeNodeObject("Channels",TreeNodeObject.TreeNodeObjectType.Channel);
            TreeNodeObject pubObject = new TreeNodeObject("Topics",TreeNodeObject.TreeNodeObjectType.Pub);
            TreeNodeObject subObject = new TreeNodeObject("Subscriptions",TreeNodeObject.TreeNodeObjectType.Sub);
            TreeNodeObject channelAuthObject = new TreeNodeObject("Channel auths",TreeNodeObject.TreeNodeObjectType.ChannelAuth);
            DefaultMutableTreeNode queueNodes = new DefaultMutableTreeNode(queuesObject);
            DefaultMutableTreeNode channelNodes = new DefaultMutableTreeNode(channelObject);
            DefaultMutableTreeNode pubNodes = new DefaultMutableTreeNode(pubObject);
            DefaultMutableTreeNode subNodes = new DefaultMutableTreeNode(subObject);
            DefaultMutableTreeNode channelAuthNodes = new DefaultMutableTreeNode(channelAuthObject);
            channelNodes.add(channelAuthNodes);
            selectedNode.add(queueNodes);
            selectedNode.add(channelNodes);
            selectedNode.add(pubNodes);
            selectedNode.add(subNodes);
            Arrange(TreeView, selectedNode);
            if(!IsHomeSelected(TreeView) && selectedNode.getRoot() == TreeView.getModel().getRoot()){
                TreeView.setSelectionPath(new TreePath(selectedNode.getPath()));
            }
        }
    }

    public static void DisconnectQueueManager(JTree TreeView) throws MQException{
        DisconnectQueueManager(TreeView, (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent());
    }

    /** Its page opens, unless it was disconnected from the page of all the queue managers. */
    public static void DisconnectQueueManager(JTree TreeView, DefaultMutableTreeNode selectedNode) throws MQException{
        TreeNodeObject nodeObject = (TreeNodeObject) selectedNode.getUserObject();
        selectedNode.removeAllChildren();
        try {
            if(nodeObject.IsConnected()){
                PCFAgentPool.ReleaseAll(nodeObject.QueueManager);
                nodeObject.QueueManager.disconnect();
                SessionPasswords.Forget(nodeObject.ConnectionDetail);
            }
        } finally {
            nodeObject.Summary = null;
            Arrange(TreeView, null);
            if(!IsHomeSelected(TreeView) && selectedNode.getRoot() == TreeView.getModel().getRoot()){
                TreeView.setSelectionPath(new TreePath(selectedNode.getPath()));
            }
        }
    }

    public static ConnectionDetailModel GetCurrentSelectedConnectionDetail(JTree TreeView){
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        if(node != null){
            TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
            return nodeObject.ConnectionDetail;
        }
        return null;
    }

    public static TreeNodeObject GetCurrentSelectedTreeNoteObject(JTree TreeView){
        DefaultMutableTreeNode selectedNode = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        if(selectedNode != null){
            TreeNodeObject nodeObject = (TreeNodeObject) selectedNode.getUserObject();
            return nodeObject;
        }
        return null;
    }

    public static MQQueueManager GetCurrentSelectedQueueManager(JTree TreeView){
        if(TreeView.getLastSelectedPathComponent() != null){
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
            DefaultMutableTreeNode queueManagerNode = getQueueManagerNode(node);
            if(queueManagerNode != null){
                TreeNodeObject nodeObject = (TreeNodeObject) queueManagerNode.getUserObject();
                return nodeObject.QueueManager;
            }
        }
        return null;
    }

    public static ConnectionDetailModel GetCurrentConnectionDetail(JTree TreeView){
        if(TreeView == null){
            TreeView = treeBuff;
        }
        if(TreeView != null && TreeView.getLastSelectedPathComponent() != null){
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
            DefaultMutableTreeNode queueManagerNode = getQueueManagerNode(node);
            if(queueManagerNode != null){
                TreeNodeObject nodeObject = (TreeNodeObject) queueManagerNode.getUserObject();
                return nodeObject.ConnectionDetail;
            }
        }
        return null;
    }

    public static boolean ShowSearchBarForCurrentNote(JTree TreeView){
        TreeNodeObject nodeObject = GetCurrentSelectedTreeNoteObject(TreeView);

        return nodeObject != null && nodeObject.Type != TreeNodeObject.TreeNodeObjectType.QueueManager && GetCurrentSelectedQueueManager(TreeView) != null;
    }

    /** Shows the new settings of a queue manager. */
    public static void RefreshTreeView(JTree TreeView, DefaultMutableTreeNode node, ConnectionDetailModel connectionDetail){
        TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
        nodeObject.Name = connectionDetail.QueueManager;
        nodeObject.ConnectionDetail = connectionDetail;
        nodeObject.LastError = null;
        // The name may have changed: the list puts it back in its alphabetical place
        Arrange(TreeView, null);
    }

    /** Shows only the queue managers whose name or address contains the text (ignoring case). */
    public static void SetFilter(JTree TreeView, String text){
        String value = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if(!value.equals(filter)){
            filter = value;
            Arrange(TreeView, null);
        }
    }

    /** True while the list is rebuilt: the selection events it causes are not user choices. */
    public static boolean IsArranging(){
        return arranging;
    }

    public static boolean IsSection(Object node){
        return node instanceof DefaultMutableTreeNode
                && ((DefaultMutableTreeNode) node).getUserObject() instanceof TreeNodeObject
                && ((TreeNodeObject) ((DefaultMutableTreeNode) node).getUserObject()).Type == TreeNodeObject.TreeNodeObjectType.QueueManagerFolder;
    }

    public static boolean IsHomeSelected(JTree TreeView){
        return TreeView.getLastSelectedPathComponent() == homeNode;
    }

    /** True when the filter hides every queue manager. */
    public static boolean IsNothingFound(){
        return !filter.isEmpty() && connectedSection.getChildCount() == 0 && notConnectedSection.getChildCount() == 0;
    }

    /** Every queue manager node in alphabetical order, the hidden ones included. */
    public static List<DefaultMutableTreeNode> QueueManagerNodes(){
        List<DefaultMutableTreeNode> nodes = new ArrayList<>(queueManagerNodes);
        sortByName(nodes);
        return nodes;
    }

    private static void sortByName(List<DefaultMutableTreeNode> nodes){
        nodes.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(
                String.valueOf(((TreeNodeObject) a.getUserObject()).Name), String.valueOf(((TreeNodeObject) b.getUserObject()).Name)));
    }

    /** Opens the page of a queue manager, or of one of its object folders; also when the filter of the list hides it. */
    public static void Select(JTree TreeView, DefaultMutableTreeNode queueManagerNode, TreeNodeObject.TreeNodeObjectType type){
        DefaultMutableTreeNode target = queueManagerNode;
        for(int i = 0; i < queueManagerNode.getChildCount(); i++){
            DefaultMutableTreeNode child = (DefaultMutableTreeNode) queueManagerNode.getChildAt(i);
            if(((TreeNodeObject) child.getUserObject()).Type == type){
                target = child;
            }
        }
        if(target.getRoot() == TreeView.getModel().getRoot()){
            TreePath path = new TreePath(target.getPath());
            TreeView.setSelectionPath(path);
            TreeView.scrollPathToVisible(path);
        }
    }

    /** The connected queue manager nodes, the hidden ones included. */
    public static List<DefaultMutableTreeNode> ConnectedQueueManagerNodes(){
        List<DefaultMutableTreeNode> connected = new ArrayList<>();
        for(DefaultMutableTreeNode node : queueManagerNodes){
            if(((TreeNodeObject) node.getUserObject()).IsConnected()){
                connected.add(node);
            }
        }
        return connected;
    }

    /** True while a queue manager connection is opening. */
    public static boolean AnyConnecting(){
        for(DefaultMutableTreeNode node : queueManagerNodes){
            if(((TreeNodeObject) node.getUserObject()).Connecting){
                return true;
            }
        }
        return false;
    }

    /** The queue manager node of a node (itself, or the one its folder belongs to). */
    public static DefaultMutableTreeNode QueueManagerNodeOf(DefaultMutableTreeNode node){
        return node == null ? null : getQueueManagerNode(node);
    }

    /** Repaints the rows of a node and of its folders, after their state changed. */
    public static void RepaintNode(JTree TreeView, DefaultMutableTreeNode node){
        DefaultTreeModel model = (DefaultTreeModel) TreeView.getModel();
        if(node.getRoot() != model.getRoot()){
            return;
        }
        model.nodeChanged(node);
        for(int i = 0; i < node.getChildCount(); i++){
            model.nodeChanged(node.getChildAt(i));
        }
    }

    /**
     * Puts every queue manager in its section, keeping the selection and the expanded nodes.
     */
    public static void Arrange(JTree TreeView){
        Arrange(TreeView, null);
    }

    private static void Arrange(JTree TreeView, DefaultMutableTreeNode expand){
        DefaultTreeModel model = (DefaultTreeModel) TreeView.getModel();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) model.getRoot();
        // Open nodes: as shown now, and as they were for the nodes the filter hides
        Enumeration<TreeNode> shownNodes = root.depthFirstEnumeration();
        while(shownNodes.hasMoreElements()){
            expanded.remove(((DefaultMutableTreeNode) shownNodes.nextElement()).getUserObject());
        }
        Enumeration<TreePath> expandedPaths = TreeView.getExpandedDescendants(new TreePath(root));
        while(expandedPaths != null && expandedPaths.hasMoreElements()){
            expanded.add(((DefaultMutableTreeNode) expandedPaths.nextElement().getLastPathComponent()).getUserObject());
        }
        if(expand != null){
            expanded.add(expand.getUserObject());
        }
        // Forget the nodes deleted or rebuilt since
        Set<Object> existing = Collections.newSetFromMap(new IdentityHashMap<>());
        for(DefaultMutableTreeNode node : queueManagerNodes){
            Enumeration<TreeNode> subtree = node.depthFirstEnumeration();
            while(subtree.hasMoreElements()){
                existing.add(((DefaultMutableTreeNode) subtree.nextElement()).getUserObject());
            }
        }
        expanded.retainAll(existing);
        DefaultMutableTreeNode selected = (DefaultMutableTreeNode) TreeView.getLastSelectedPathComponent();
        if(selected == null){
            selected = hiddenSelection;
        }

        arranging = true;
        try {
            for(DefaultMutableTreeNode node : queueManagerNodes){
                node.removeFromParent();
            }
            connectedSection.removeAllChildren();
            notConnectedSection.removeAllChildren();
            root.removeAllChildren();

            List<DefaultMutableTreeNode> shown = new ArrayList<>();
            for(DefaultMutableTreeNode node : queueManagerNodes){
                if(matchesFilter((TreeNodeObject) node.getUserObject())){
                    shown.add(node);
                }
            }
            sortByName(shown);
            for(DefaultMutableTreeNode node : shown){
                TreeNodeObject nodeObject = (TreeNodeObject) node.getUserObject();
                (nodeObject.IsConnected() ? connectedSection : notConnectedSection).add(node);
            }
            root.add(homeNode);
            if(connectedSection.getChildCount() > 0){
                root.add(connectedSection);
            }
            if(notConnectedSection.getChildCount() > 0){
                root.add(notConnectedSection);
            }
            model.reload(root);

            // Sections are always open; other nodes as they were (a node opens only if its parent is open)
            List<DefaultMutableTreeNode> pending = new ArrayList<>();
            for(int i = 0; i < root.getChildCount(); i++){
                DefaultMutableTreeNode section = (DefaultMutableTreeNode) root.getChildAt(i);
                TreeView.expandPath(new TreePath(section.getPath()));
                for(int j = 0; j < section.getChildCount(); j++){
                    pending.add((DefaultMutableTreeNode) section.getChildAt(j));
                }
            }
            while(!pending.isEmpty()){
                DefaultMutableTreeNode node = pending.remove(0);
                if(node.getChildCount() > 0 && expanded.contains(node.getUserObject())){
                    TreeView.expandPath(new TreePath(node.getPath()));
                    for(int j = 0; j < node.getChildCount(); j++){
                        pending.add((DefaultMutableTreeNode) node.getChildAt(j));
                    }
                }
            }
            if(selected != null && selected.getRoot() == root){
                TreeView.setSelectionPath(new TreePath(selected.getPath()));
                hiddenSelection = null;
            }
            else{
                hiddenSelection = selected; // selected again when the filter shows it
            }
        } finally {
            arranging = false;
        }
    }

    private static boolean matchesFilter(TreeNodeObject nodeObject){
        if(filter.isEmpty()){
            return true;
        }
        String name = String.valueOf(nodeObject.Name).toLowerCase(Locale.ROOT);
        String address = nodeObject.ConnectionDetail == null ? "" : nodeObject.ConnectionDetail.Address().toLowerCase(Locale.ROOT);
        return name.contains(filter) || address.contains(filter);
    }

    private static DefaultMutableTreeNode getQueueManagerNode(DefaultMutableTreeNode node){
        if(((TreeNodeObject)node.getUserObject()).Type == TreeNodeObject.TreeNodeObjectType.QueueManager){
            return node;
        }
        else if((DefaultMutableTreeNode) node.getParent() == null){
            return null;
        }
        else{
            return getQueueManagerNode((DefaultMutableTreeNode) node.getParent());
        }
    }

    /**
     * Section rows cannot be selected: moving onto one with the keyboard goes on to the next row in
     * the same direction (clicks on them are ignored by the list).
     */
    private static class SectionSkippingSelectionModel extends DefaultTreeSelectionModel {
        private final JTree tree;

        SectionSkippingSelectionModel(JTree tree){
            this.tree = tree;
        }

        @Override
        public void setSelectionPaths(TreePath[] paths){
            if(paths != null && paths.length == 1 && paths[0] != null && IsSection(paths[0].getLastPathComponent())){
                int target = tree.getRowForPath(paths[0]);
                int step = target < getLeadSelectionRow() ? -1 : 1;
                int row = target + step;
                if(target < 0 || row < 0 || row >= tree.getRowCount()){
                    return;
                }
                paths = new TreePath[]{tree.getPathForRow(row)};
            }
            super.setSelectionPaths(paths);
        }

        @Override
        public void addSelectionPaths(TreePath[] paths){
            if(paths != null && paths.length == 1 && paths[0] != null && IsSection(paths[0].getLastPathComponent())){
                setSelectionPaths(paths);
                return;
            }
            super.addSelectionPaths(paths);
        }
    }
}
