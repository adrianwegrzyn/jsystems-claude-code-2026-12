package pl.course.copilot.eval;

/** Cases in a group and how many of them disagree with the expected decision or next step. */
public record ErrorCounts(int total, int decisionErrors, int nextStepErrors) {
}
