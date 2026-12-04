package pl.course.copilot.eval;

/** The team's label of one example photo (read only by the evaluation, never sent to a model). */
public record PhotoLabel(String visibleUserDamage, String signsOfUse, String appearsComplete) {
}
