package MQApi.Models;

/**
 * Result of a removal of messages: how many were removed for good, how many were to be removed,
 * and whether it was stopped before the end.
 */
public record RemovedMessages(int Count, int Total, boolean Stopped) {
}
