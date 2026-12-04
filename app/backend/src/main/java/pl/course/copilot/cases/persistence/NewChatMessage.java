package pl.course.copilot.cases.persistence;

/** A message to append; {@code toolCalls} is any JSON-serialisable document or null. */
public record NewChatMessage(MessageRole role, MessageKind kind, String content, MessageStatus status,
		Object toolCalls, Long firstTokenMs) {
}
