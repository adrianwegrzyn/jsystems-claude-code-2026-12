package pl.course.copilot.llm.guard;

/** Both sides of a Konflikt section (ADR-002 section 3.6): the agent's reading and the rule result or J3. */
public record Conflict(String aiSidePl, String otherSidePl) {
}
