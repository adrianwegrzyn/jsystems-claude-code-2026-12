package pl.course.copilot.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;

/** Loader and pre-run validation (ADR-008 3.3). Inline synthetic YAML only, no model output. */
class EvalSetLoaderTest {

	private static final String LABELS = """
			photos:
			  a.png:
			    visibleUserDamage: "no"
			    signsOfUse: "none"
			    appearsComplete: "yes"
			  b.png:
			    visibleUserDamage: "yes"
			    signsOfUse: "clear"
			    appearsComplete: "unknown"
			""";

	private static String caseYaml(String id, String image, String decision, String nextStep, String gate,
			String labelSource, boolean assumesNoUserDamage) {
		return """
				- id: %s
				  title: "t %s"
				  businessDate: null
				  form:
				    type: RETURN
				    orderNumber: "1"
				    orderItemId: null
				    equipmentCategory: LAPTOP
				    modelName: "M"
				    purchaseDate: "2026-06-17"
				    reasonCategory: CHANGED_MIND
				    description: "synthetic"
				  image: %s
				  expected:
				    decision: %s
				    nextStep: %s
				    reasonPl: "x"
				  gate: %s
				  labelSource: %s
				  assumesNoUserDamage: %s
				""".formatted(id, id, image, decision, nextStep, gate, labelSource, assumesNoUserDamage);
	}

	private static Path images(Path dir, String... names) throws Exception {
		for (String n : names) {
			Files.writeString(dir.resolve(n), "x");
		}
		return dir;
	}

	@Test
	void parsesCasesAndLabels() throws Exception {
		EvalSet set = EvalSetLoader.parse(
				caseYaml("E01", "a.png", "REJECTED", "READY", "STANDARD", "POLICY", false)
						+ caseYaml("E02", "b.png", "ACCEPTED", "NEEDS_REVIEW", "HARD_RULE", "POLICY", false),
				LABELS);
		assertThat(set.cases()).hasSize(2);
		EvalCase first = set.cases().get(0);
		assertThat(first.id()).isEqualTo("E01");
		assertThat(first.businessDate()).isNull();
		assertThat(first.expectedDecision()).isEqualTo(Decision.REJECTED);
		assertThat(first.expectedNextStep()).isEqualTo(NextStep.READY);
		assertThat(first.gate()).isEqualTo(Gate.STANDARD);
		assertThat(first.form()).containsEntry("type", "RETURN").containsEntry("orderNumber", "1");
		assertThat(set.cases().get(1).expectedDecision()).isEqualTo(Decision.ACCEPTED);
		assertThat(set.labels().get("a.png").visibleUserDamage()).isEqualTo("no");
	}

	@Test
	void validSetPasses(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader
				.parse(caseYaml("E01", "a.png", "REJECTED", "READY", "STANDARD", "HUMAN_IMAGE", false), LABELS);
		EvalSetLoader.validate(set, images(dir, "a.png", "b.png"));
	}

	@Test
	void unlabelledHumanImageCaseFailsAndListsItsId(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader.parse(caseYaml("E01", "a.png", "REJECTED", "READY", "STANDARD", "HUMAN_IMAGE", false)
				+ caseYaml("E09", "a.png", "null", "null", "STANDARD", "HUMAN_IMAGE", false), LABELS);
		Path imgs = images(dir, "a.png", "b.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.hasMessageContaining("E09").hasMessageContaining("HUMAN_IMAGE").hasMessageNotContaining("E01");
	}

	@Test
	void assumesNoUserDamageWithPhotoLabelledYesFails(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader.parse(caseYaml("E13", "b.png", "ACCEPTED", "READY", "STANDARD", "POLICY", true)
				+ caseYaml("E14", "a.png", "ACCEPTED", "READY", "STANDARD", "POLICY", true), LABELS);
		Path imgs = images(dir, "a.png", "b.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.hasMessageContaining("E13").hasMessageContaining("visibleUserDamage").hasMessageNotContaining("E14");
	}

	@Test
	void missingImageFileFails(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader
				.parse(caseYaml("E01", "a.png", "REJECTED", "READY", "STANDARD", "POLICY", false), LABELS);
		Path imgs = images(dir, "b.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.hasMessageContaining("E01").hasMessageContaining("a.png");
	}

	@Test
	void unsetPhotoLabelFails(@TempDir Path dir) throws Exception {
		String labels = LABELS.replace("signsOfUse: \"clear\"", "signsOfUse: null");
		EvalSet set = EvalSetLoader
				.parse(caseYaml("E01", "a.png", "REJECTED", "READY", "STANDARD", "POLICY", false), labels);
		Path imgs = images(dir, "a.png", "b.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.hasMessageContaining("b.png").hasMessageContaining("signsOfUse");
	}

	@Test
	void caseWithoutLabelEntryForItsPhotoFails(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader
				.parse(caseYaml("E01", "c.png", "REJECTED", "READY", "STANDARD", "POLICY", false), LABELS);
		Path imgs = images(dir, "a.png", "b.png", "c.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.hasMessageContaining("E01").hasMessageContaining("c.png");
	}

	@Test
	void failuresAreCollectedTogether(@TempDir Path dir) throws Exception {
		EvalSet set = EvalSetLoader
				.parse(caseYaml("E01", "zzz.png", "null", "null", "STANDARD", "HUMAN_IMAGE", false), LABELS);
		Path imgs = images(dir, "a.png", "b.png");
		assertThatThrownBy(() -> EvalSetLoader.validate(set, imgs)).isInstanceOf(EvalSetException.class)
				.satisfies(e -> assertThat(((EvalSetException) e).problems()).hasSizeGreaterThanOrEqualTo(2));
	}
}
