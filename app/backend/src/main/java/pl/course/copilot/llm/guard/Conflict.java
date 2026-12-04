package pl.course.copilot.llm.guard;

/** Both sides of a Konflikt section (ADR-002 section 3.6): the AI side (agent reading and/or J3) and the rule-based proposal. */
public record Conflict(String aiSidePl, String otherSidePl) {
}
