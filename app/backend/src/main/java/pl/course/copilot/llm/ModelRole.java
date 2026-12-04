package pl.course.copilot.llm;

import pl.course.copilot.config.AppProperties;

/** Which configured model and reasoning effort a call uses (ADR-002 section 3.1). The chat role uses the agent model. */
public enum ModelRole {
	IMAGE, AGENT, CHAT, ANALYTICS;

	public String modelId(AppProperties props) {
		AppProperties.Models m = props.models();
		return switch (this) {
			case IMAGE -> m.image();
			case AGENT, CHAT -> m.agent();
			case ANALYTICS -> m.analytics();
		};
	}

	public String reasoningEffort(AppProperties props) {
		AppProperties.Models m = props.models();
		return switch (this) {
			case IMAGE -> m.imageReasoningEffort();
			case AGENT -> m.agentReasoningEffort();
			case CHAT -> m.chatReasoningEffort();
			case ANALYTICS -> m.analyticsReasoningEffort();
		};
	}
}
