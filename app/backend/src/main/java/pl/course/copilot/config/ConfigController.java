package pl.course.copilot.config;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.ImageFormat;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.Stage;

/** Serves {@code GET /api/config}, ADR-001 section 5. */
@RestController
public class ConfigController {

	private final AppProperties props;

	public ConfigController(AppProperties props) {
		this.props = props;
	}

	@GetMapping("/api/config")
	public ConfigResponse config() {
		AppProperties.Limits l = props.limits();
		Map<String, List<ConfigResponse.CodeLabel>> reasons = new LinkedHashMap<>();
		for (CaseType type : CaseType.values()) {
			reasons.put(type.code(), ReasonCategory.forType(type).stream()
					.map(c -> new ConfigResponse.CodeLabel(c.code(), c.labelPl())).toList());
		}
		return new ConfigResponse(
				props.businessDate(),
				new ConfigResponse.Features(props.features().phase2(), props.features().phase3()),
				new ConfigResponse.Limits(l.descriptionMinComplaint(), l.descriptionMax(), l.chatMessageMax(),
						l.imageMaxBytes(), Arrays.stream(ImageFormat.values()).map(ImageFormat::code).toList()),
				Arrays.stream(EquipmentCategory.values())
						.map(c -> new ConfigResponse.CodeLabel(c.code(), c.labelPl())).toList(),
				reasons,
				labels(Stage.values(), Stage::code, Stage::labelPl),
				labels(Decision.values(), Decision::code, Decision::labelPl),
				labels(NextStep.values(), NextStep::code, NextStep::labelPl));
	}

	private static <E> Map<String, String> labels(E[] values, Function<E, String> code, Function<E, String> label) {
		Map<String, String> m = new LinkedHashMap<>();
		for (E e : values) {
			m.put(code.apply(e), label.apply(e));
		}
		return m;
	}
}
