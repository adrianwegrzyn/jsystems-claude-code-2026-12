package pl.course.copilot.llm.prompt;

/** Prompt templates under {@code resources/prompts/} (ADR-002 3.1). */
public enum PromptId {
	IMAGE_RETURN("prompts/image-return.md"),
	IMAGE_COMPLAINT("prompts/image-complaint.md"),
	AGENT_RETURN("prompts/agent-return.md"),
	AGENT_COMPLAINT("prompts/agent-complaint.md"),
	CHAT("prompts/chat.md");

	private final String path;

	PromptId(String path) {
		this.path = path;
	}

	public String path() {
		return path;
	}
}
