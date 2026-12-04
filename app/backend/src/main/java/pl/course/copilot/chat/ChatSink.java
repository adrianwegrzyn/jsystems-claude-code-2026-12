package pl.course.copilot.chat;

import pl.course.copilot.cases.persistence.MessageStatus;

/**
 * Where a chat reply goes (SSE in production). {@code tool} and {@code delta} return false when the client is gone: the
 * service then stops the model stream and saves the partial reply as stopped. {@code message} and {@code error} are
 * the last event of a reply.
 */
public interface ChatSink {

	boolean tool(String name, String label);

	boolean delta(String text);

	void message(long messageId, MessageStatus status);

	void error(String code, String messagePl);
}
