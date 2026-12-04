package pl.course.copilot.eval;

import java.util.List;
import java.util.Map;

/** The parsed evaluation set: cases plus the photo labels. */
public record EvalSet(List<EvalCase> cases, Map<String, PhotoLabel> labels) {
}
