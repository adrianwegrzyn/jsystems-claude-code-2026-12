package pl.course.copilot.cases.persistence;

import tools.jackson.databind.JsonNode;

/** One stored chat message. */
public record ChatMessage(long id, long caseId, int seq, MessageRole role, MessageKind kind, String content,
		MessageStatus status, JsonNode toolCalls, Long firstTokenMs, String createdAt) {
}
