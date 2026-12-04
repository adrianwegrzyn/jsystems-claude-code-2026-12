package pl.course.copilot.analytics.guard;

/** Outcome of {@link SelectGuard#check(String)}: accepted, or rejected with a Polish reason. */
public record GuardResult(boolean accepted, String reason) {

	private static final GuardResult ACCEPTED = new GuardResult(true, null);

	public static GuardResult accept() {
		return ACCEPTED;
	}

	public static GuardResult reject(String reason) {
		return new GuardResult(false, reason);
	}
}
