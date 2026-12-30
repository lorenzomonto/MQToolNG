package MQApi.Utilities;

import MQApi.Connection.MQConnection;
import MQApi.Logs.LogWriter;
import MQApi.Models.MQMessageIdModel;
import MQApi.Models.RemovedMessages;
import com.ibm.mq.MQException;
import com.ibm.mq.MQGetMessageOptions;
import com.ibm.mq.MQMessage;
import com.ibm.mq.MQQueue;
import com.ibm.mq.MQQueueManager;
import com.ibm.mq.constants.CMQC;
import com.ibm.mq.constants.MQConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import javax.swing.JProgressBar;

/**
 * Removes many messages from a queue. Every get waits for the network, and a persistent message got outside
 * syncpoint also for the disk, so the messages are got without their data, in units of work, and by several
 * connections at the same time. When the whole queue is cleared, the messages that are not persistent are
 * also read ahead: they do not wait for the network at all.
 */
final class MessageRemover {
    /** Connections that remove messages at the same time, the one of the program included. */
    private static final int CONNECTIONS = 8;
    /** Another connection is opened for each group of this many messages. */
    private static final int MESSAGES_PER_CONNECTION = 20;
    private static final int BATCH = 200;

    private final MQQueueManager queueManager;
    private final String queueName;
    private final JProgressBar progressBar;
    private final int progressFrom;
    private final BooleanSupplier stopped;
    private final AtomicInteger removed = new AtomicInteger();
    private final AtomicInteger taken = new AtomicInteger();
    // The next message to remove: its index in ids, or how many were asked for when clearing the queue
    private final AtomicInteger next = new AtomicInteger();
    private List<MQMessageIdModel> ids;
    private int total = -1; // not known yet
    private volatile MQException failure;

    /**
     * The progress bar (may be null) goes from progressFrom to 100. Once stopped is true no other message is
     * taken: the ones already taken are removed, the others stay on the queue.
     */
    MessageRemover(MQQueueManager queueManager, String queueName, JProgressBar progressBar, int progressFrom, BooleanSupplier stopped) {
        this.queueManager = queueManager;
        this.queueName = queueName;
        this.progressBar = progressBar;
        this.progressFrom = progressFrom;
        this.stopped = stopped;
    }

    /** Messages removed for good, also after an error. */
    int Removed() {
        return removed.get();
    }

    /** Stopped only if something was left to do. */
    RemovedMessages Result() {
        return new RemovedMessages(removed.get(), Math.max(total, 0), stopped.getAsBoolean() && removed.get() < total || total < 0);
    }

    /**
     * Removes as many messages as there are on the queue now. Messages that arrive in the meantime stay on it,
     * except the few that were already read ahead.
     */
    void RemoveAll(int queueDepth) throws MQException {
        ids = null;
        total = queueDepth;
        run();
    }

    /** Removes these messages; the ones no longer on the queue are skipped. */
    void Remove(List<MQMessageIdModel> messages) throws MQException {
        ids = messages;
        total = messages.size();
        run();
    }

    private void run() throws MQException {
        List<Thread> helpers = new ArrayList<>();
        int connections = Math.min(CONNECTIONS, (total + MESSAGES_PER_CONNECTION - 1) / MESSAGES_PER_CONNECTION);
        for (int i = 1; i < connections; i++) {
            Thread helper = new Thread(this::help, "Remove messages " + i);
            helper.setDaemon(true);
            helper.start();
            helpers.add(helper);
        }
        try {
            // The connection of the program is shared: one unit of work at a time
            synchronized (UnitOfWork.Lock(queueManager)) {
                MQQueue queue = open(queueManager);
                try {
                    removeWith(queueManager, queue);
                } finally {
                    close(queue);
                }
            }
        } catch (MQException ex) {
            failure = ex;
        }
        for (Thread helper : helpers) {
            boolean interrupted = false;
            while (helper.isAlive()) {
                try {
                    helper.join();
                } catch (InterruptedException ex) {
                    interrupted = true;
                }
            }
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    // Removes messages with a connection of its own. Without it (channel limits, queue not shareable) the others go on
    private void help() {
        MQQueueManager connection = null;
        MQQueue queue = null;
        try {
            connection = MQConnection.OpenAnother(queueManager);
            if (connection == null || finished()) {
                return;
            }
            queue = open(connection);
        } catch (MQException ex) {
            LogWriter.WriteToLog("MessageRemover", "help (going on with fewer connections)", ex);
            return;
        } finally {
            if (queue == null) {
                MQConnection.DisconnectMQQueueManager(connection);
            }
        }
        try {
            removeWith(connection, queue);
        } catch (MQException ex) {
            failure = ex;
        } finally {
            close(queue);
            MQConnection.DisconnectMQQueueManager(connection);
        }
    }

    private boolean finished() {
        return failure != null || stopped.getAsBoolean() || next.get() >= total;
    }

    private MQQueue open(MQQueueManager connection) throws MQException {
        int options = CMQC.MQOO_INPUT_SHARED | CMQC.MQOO_FAIL_IF_QUIESCING;
        if (ids != null) {
            return connection.accessQueue(queueName, options);
        }
        try {
            return connection.accessQueue(queueName, options | CMQC.MQOO_READ_AHEAD);
        } catch (MQException ex) {
            if (ex.getReason() != MQConstants.MQRC_OPTIONS_ERROR && ex.getReason() != MQConstants.MQRC_OPTION_NOT_VALID_FOR_TYPE) {
                throw ex;
            }
            return connection.accessQueue(queueName, options); // older than MQ 7
        }
    }

    private void removeWith(MQQueueManager connection, MQQueue queue) throws MQException {
        int pending = 0; // got under syncpoint, not committed yet
        int batch = BATCH;
        try {
            MQMessage message = new MQMessage();
            MQGetMessageOptions options = new MQGetMessageOptions();
            while (failure == null && !stopped.getAsBoolean()) {
                int index = next.getAndIncrement();
                if (index >= total) {
                    break;
                }
                boolean found;
                try {
                    found = get(queue, message, options, index);
                } catch (MQException ex) {
                    if (ex.getReason() != MQConstants.MQRC_SYNCPOINT_LIMIT_REACHED || pending == 0) {
                        throw ex;
                    }
                    // MAXUMSGS of the queue manager is lower than BATCH: units of work of this size
                    connection.commit();
                    removed.addAndGet(pending);
                    batch = pending;
                    pending = 0;
                    found = get(queue, message, options, index);
                }
                if (!found) {
                    if (ids == null) {
                        break; // the queue is empty
                    }
                    continue;
                }
                showProgress();
                if (ids == null && message.persistence != MQConstants.MQPER_PERSISTENT) {
                    removed.incrementAndGet();
                } else if (++pending == batch) {
                    connection.commit();
                    removed.addAndGet(pending);
                    pending = 0;
                }
            }
            if (ids == null) {
                pending += takeReadAhead(queue, message, options);
            }
            if (pending > 0) {
                connection.commit();
                removed.addAndGet(pending);
            }
        } catch (MQException ex) {
            LogWriter.WriteToLog("MessageRemover", "removeWith", ex);
            UnitOfWork.Backout(connection);
            throw ex;
        }
    }

    // Gets a message without reading its data; false when it (or any message) is not on the queue
    private boolean get(MQQueue queue, MQMessage message, MQGetMessageOptions options, int index) throws MQException {
        int common = CMQC.MQGMO_ACCEPT_TRUNCATED_MSG | CMQC.MQGMO_FAIL_IF_QUIESCING;
        try {
            if (ids != null) {
                options.options = common | CMQC.MQGMO_SYNCPOINT;
                MQUtility.getSelectedMessage(queue, message, options, ids.get(index), 0);
            } else {
                // Read ahead needs the same options for every get
                options.options = common | CMQC.MQGMO_SYNCPOINT_IF_PERSISTENT;
                options.matchOptions = CMQC.MQMO_NONE;
                queue.get(message, options, 0);
            }
        } catch (MQException ex) {
            if (ex.getReason() == MQConstants.MQRC_TRUNCATED_MSG_ACCEPTED) {
                return true;
            }
            if (ex.getReason() == MQConstants.MQRC_NO_MSG_AVAILABLE || ex.getReason() == MQConstants.MQRC_HOBJ_QUIESCED_NO_MSGS) {
                return false;
            }
            throw ex;
        }
        return true;
    }

    // The messages already read ahead are no longer on the queue: stops reading and counts them.
    // Returns how many of them are under syncpoint
    private int takeReadAhead(MQQueue queue, MQMessage message, MQGetMessageOptions options) throws MQException {
        int pending = 0;
        queue.closeOptions = CMQC.MQCO_QUIESCE;
        try {
            queue.close();
        } catch (MQException ex) {
            if (ex.getReason() != MQConstants.MQRC_READ_AHEAD_MSGS) {
                throw ex;
            }
            while (get(queue, message, options, 0)) {
                if (message.persistence == MQConstants.MQPER_PERSISTENT) {
                    pending++;
                } else {
                    removed.incrementAndGet();
                }
            }
        } finally {
            queue.closeOptions = CMQC.MQCO_NONE;
        }
        return pending;
    }

    // Shown also before the commit, or the bar would move only once per unit of work
    private void showProgress() {
        int done = taken.incrementAndGet();
        if (progressBar != null && total > 0) {
            progressBar.setValue(progressFrom + (int) ((100L - progressFrom) * Math.min(done, total) / total));
        }
    }

    private static void close(MQQueue queue) {
        try {
            if (queue.isOpen()) {
                queue.close();
            }
        } catch (MQException ex) {
            LogWriter.WriteToLog("MessageRemover", "close", ex);
        }
    }
}
