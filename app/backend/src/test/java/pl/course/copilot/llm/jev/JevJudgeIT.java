package pl.course.copilot.llm.jev;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.PlausibleCause;
import pl.course.copilot.common.ImageDescription.Cause;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.imaging.ImageNormalizer;
import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.llm.client.JevClient;
import pl.course.copilot.llm.client.ModelCallLogger;

/** Real Jev model: the contract per example photo (four valid judgments) and once without the image part. */
class JevJudgeIT {

	private static final AppProperties PROPS = TestAppProperties.load();
	private static final JevJudge JUDGE = new JevJudge(new JevClient(PROPS, new ModelCallLogger()), PROPS);
	private static final ImageNormalizer NORMALIZER = new ImageNormalizer(PROPS);

	/** Neutral synthetic summary: it says nothing about what any photo shows. */
	private static JevCaseSummary summary() {
		ImageDescription image = new ImageDescription("urządzenie", ImageQuality.OK, false,
				"Zdjęcie przesłane do sprawy.", null, null, null, null, null,
				List.of(new PlausibleCause(Cause.UNKNOWN, "Nie da się ocenić.")));
		return new JevCaseSummary(CaseType.COMPLAINT, ReasonCategory.SCREEN_DEFECT,
				"Proszę o rozpatrzenie reklamacji.", image, null, null, new HistoryCounts(0, 0));
	}

	private static void assertContract(JevResult result) {
		assertThat(result.judgments()).hasSize(4);
		assertThat(result.judgments()).extracting(j -> j.id()).containsExactly(JudgmentId.J1, JudgmentId.J2,
				JudgmentId.J3, JudgmentId.J4);
		assertThat(result.judgments()).allSatisfy(j -> {
			assertThat(j.value()).isNotBlank();
			assertThat(j.probability()).isBetween(0.0, 1.0);
			assertThat(j.threshold()).isEqualTo(0.80);
			assertThat(j.lowConfidence()).isEqualTo(j.probability() < j.threshold());
		});
		assertThat(result.judgments().get(0).applicable()).isFalse();
		assertThat(result.thresholds().j3()).isEqualTo(0.80);
		assertThat(result.rawAnswersJson()).isNotBlank();
		assertThat(result.model()).isNotBlank();
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {"laptop-1.png", "laptop-2.webp", "phone-1.jpg", "phone-2.jpeg", "phone-3.jpeg"})
	void fourValidJudgmentsPerPhoto(String file) throws Exception {
		byte[] jpeg = NORMALIZER.normalize(Files.readAllBytes(Path.of("../../assets/example-images/" + file))).jpeg();
		assertContract(JUDGE.judge(summary(), jpeg, "jev-it"));
	}

	@Test
	void requestWithoutTheImagePartIsStillValid() {
		assertContract(JUDGE.judge(summary(), null, "jev-it-noimage"));
	}
}
