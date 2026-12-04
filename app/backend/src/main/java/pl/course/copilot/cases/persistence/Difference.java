package pl.course.copilot.cases.persistence;

/** A form value that differs from the order (AC-06). */
public record Difference(String field, String formValue, String orderValue) {
}
