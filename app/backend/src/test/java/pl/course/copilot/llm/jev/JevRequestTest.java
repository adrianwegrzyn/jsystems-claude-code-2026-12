package pl.course.copilot.llm.jev;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.Cause;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.PlausibleCause;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.llm.client.JevQuestion;
import pl.course.copilot.llm.client.JevRequest;

/** TAC-002-03: the photo is an asset referenced exactly once; no dates and no rule results in the state. */
class JevRequestTest {

	private static final byte[] JPEG = new byte[] {(byte) 0xFF, (byte) 0xD8, 9, 8, 7, (byte) 0xFF, (byte) 0xD9};

	private static final ImageDescription IMAGE = new ImageDescription("urzadzenie testowe", ImageQuality.OK, true,
			"Opis testowy zdjecia.", null, null, null, null, "uszkodzenie testowe",
			List.of(new PlausibleCause(Cause.USER_MECHANICAL, "Wyjasnienie testowe.")));

	private static JevCaseSummary complaint(RuleOutcome r6, String quote) {
		return new JevCaseSummary(CaseType.COMPLAINT, ReasonCategory.SCREEN_DEFECT, "Ekran pękł sam z siebie.",
				IMAGE, r6, quote, new HistoryCounts(2, 1));
	}

	private static String stateText(JevRequest request) {
		return String.join("\n", ((List<?>) request.state()).stream().map(Object::toString).toList());
	}

	@Test
	void stateHasNoDatesNoDayCountsAndNoRuleResults() {
		JevRequest request = JevRequestBuilder.build(
				complaint(RuleOutcome.KWALIFIKUJE_SIE, "Znany problem: test."), JPEG, "case-1");
		String state = stateText(request);
		assertThat(state).doesNotContainPattern("\\d{4}-\\d{2}-\\d{2}")
				.doesNotContainPattern("\\d{1,2}[./]\\d{1,2}[./]\\d{4}")
				.doesNotContainPattern("(?i)\\bdni\\b|\\bdzień\\b|\\bdzien\\b")
				.doesNotContainPattern("\\bR[1-9]\\b");
		for (RuleOutcome outcome : RuleOutcome.values()) {
			assertThat(state).doesNotContain(outcome.labelPl());
		}
	}

	@Test
	void photoIsAnAssetReferencedExactlyOnceInState() {
		JevRequest request = JevRequestBuilder.build(complaint(null, null), JPEG, "case-1");
		assertThat(request.assets()).hasSize(1);
		String key = request.assets().keySet().iterator().next();
		assertThat(key).matches("img-[0-9a-f-]{36}");
		assertThat(Pattern.compile(Pattern.quote(key)).matcher(stateText(request)).results().count()).isEqualTo(1);
		assertThat(request.assets().get(key).format()).isEqualTo("jpeg");
		assertThat(request.assets().get(key).dataBase64()).isEqualTo(Base64.getEncoder().encodeToString(JPEG));
	}

	@Test
	void everyRequestGetsAFreshAssetKey() {
		JevCaseSummary summary = complaint(null, null);
		assertThat(JevRequestBuilder.build(summary, JPEG, "c").assets().keySet())
				.isNotEqualTo(JevRequestBuilder.build(summary, JPEG, "c").assets().keySet());
	}

	@Test
	void hasTheFourQuestionsAndJ1IsPresentWithoutAKnownIssue() {
		JevRequest request = JevRequestBuilder.build(complaint(null, null), JPEG, "case-1");
		assertThat(request.questions().keySet()).containsExactlyInAnyOrder("j1_known_issue_match", "j2_user_damage",
				"j3_decision", "j4_next_step");
		Map<String, JevQuestion> q = request.questions();
		assertThat(q.get("j1_known_issue_match").type()).isEqualTo("noul");
		assertThat(q.get("j1_known_issue_match").instructions()).contains("If no known issue is quoted, answer false");
		assertThat(q.get("j2_user_damage").type()).isEqualTo("noul");
		assertThat(q.get("j3_decision").criteria().keySet()).containsExactlyInAnyOrder("accepted", "rejected",
				"partial_refund");
		assertThat(q.get("j4_next_step").criteria().keySet()).containsExactlyInAnyOrder("ready", "needs_review",
				"ask_customer");
		q.values().forEach(question -> assertThat(question.instructions()).isNotBlank().matches("\\A\\p{ASCII}+\\z"));
	}

	@Test
	void sessionIdIsTheCaseId() {
		assertThat(JevRequestBuilder.build(complaint(null, null), JPEG, "case-77").sessionId()).isEqualTo("case-77");
	}

	@Test
	void customerTextIsMarkedAsCustomerSuppliedAndQuoteAppearsVerbatim() {
		JevRequest request = JevRequestBuilder.build(
				complaint(RuleOutcome.NIE_KWALIFIKUJE_SIE, "Cytat z karty produktu."), JPEG, "case-1");
		String state = stateText(request);
		assertThat(state).contains("tekst podany przez klienta").contains("Ekran pękł sam z siebie.")
				.contains("Cytat z karty produktu.").contains("reklamacje: 2").contains("zwroty: 1");
	}

	@Test
	void withoutThePhotoThereAreNoAssetsAndNoReference() {
		JevRequest request = JevRequestBuilder.build(complaint(null, null), null, "case-1");
		assertThat(request.assets()).isNull();
		assertThat(stateText(request)).doesNotContain("img-");
		assertThat(request.questions()).hasSize(4);
	}
}
