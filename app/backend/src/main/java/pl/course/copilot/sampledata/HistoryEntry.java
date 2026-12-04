package pl.course.copilot.sampledata;

/** One history line; {@code source} is {@code HISTORICAL} or {@code APP_CASE}. {@code decision} may be null. */
public record HistoryEntry(String date, String productName, String type, String decision, String source) {
}
