package pl.course.copilot.cases.validation;

/**
 * Result of the order lookup for the submitted order number. The controller passes {@code null} when no order
 * number was given or the lookup was skipped.
 *
 * @param found     whether the order exists
 * @param itemCount number of items of the order; only meaningful when {@code found}
 */
public record OrderContext(boolean found, int itemCount) {
}
