package pl.course.copilot.cases.pipeline;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import pl.course.copilot.cases.persistence.CaseImageRepository;
import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.ChatMessageRepository;
import pl.course.copilot.cases.persistence.MessageKind;
import pl.course.copilot.cases.persistence.MessageRole;
import pl.course.copilot.cases.persistence.MessageStatus;
import pl.course.copilot.cases.persistence.NewChatMessage;
import pl.course.copilot.cases.persistence.StageOutput;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.cases.persistence.StageRunResult;
import pl.course.copilot.cases.validation.CaseSubmissionForm;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.decision.PrecedenceInput;
import pl.course.copilot.decision.ThresholdPolicy;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.agent.AgentCaseInput;
import pl.course.copilot.llm.agent.AgentResult;
import pl.course.copilot.llm.agent.DecisionAgent;
import pl.course.copilot.llm.guard.InjectionDetector;
import pl.course.copilot.llm.image.ImageAnalyzer;
import pl.course.copilot.llm.image.ImageResult;
import pl.course.copilot.llm.jev.HistoryCounts;
import pl.course.copilot.llm.jev.JevCaseSummary;
import pl.course.copilot.llm.jev.JevJudge;
import pl.course.copilot.llm.jev.JevResult;
import pl.course.copilot.rules.RuleEngine;
import pl.course.copilot.rules.RuleInput;
import pl.course.copilot.sampledata.HistoryEntry;
import pl.course.copilot.sampledata.OrderLookupResponse;
import pl.course.copilot.sampledata.OrderLookupService;
import pl.course.copilot.sampledata.OrderView;
import pl.course.copilot.sampledata.Product;
import pl.course.copilot.sampledata.SampleDataRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the stages IMAGE, RULES, JEV, AGENT of a case from a given stage (ADR-001 sections 3.3 and 3.4). Every stage
 * writes a stage run, saves its output before the next one starts and reports to the sink. It never throws for a
 * failed stage: the case is left {@code FAILED} (or {@code AWAITING_DECISION}) and the sink gets {@code done}.
 */
@Component
public class CasePipeline {

	private static final Logger log = LoggerFactory.getLogger(CasePipeline.class);

	private final CaseRepository cases;
	private final StageRunRepository stageRuns;
	private final ChatMessageRepository messages;
	private final CaseImageRepository images;
	private final SampleDataRepository sampleData;
	private final OrderLookupService orders;
	private final RuleEngine ruleEngine;
	private final ImageAnalyzer imageAnalyzer;
	private final JevJudge jevJudge;
	private final DecisionAgent agent;
	private final DecisionPrecedence precedence;
	private final InjectionDetector injectionDetector;
	private final JsonMapper mapper;

	public CasePipeline(CaseRepository cases, StageRunRepository stageRuns, ChatMessageRepository messages,
			CaseImageRepository images, SampleDataRepository sampleData, OrderLookupService orders,
			RuleEngine ruleEngine, ImageAnalyzer imageAnalyzer, JevJudge jevJudge, DecisionAgent agent,
			DecisionPrecedence precedence, InjectionDetector injectionDetector, JsonMapper mapper) {
		this.cases = cases;
		this.stageRuns = stageRuns;
		this.messages = messages;
		this.images = images;
		this.sampleData = sampleData;
		this.orders = orders;
		this.ruleEngine = ruleEngine;
		this.imageAnalyzer = imageAnalyzer;
		this.jevJudge = jevJudge;
		this.agent = agent;
		this.precedence = precedence;
		this.injectionDetector = injectionDetector;
		this.mapper = mapper;
	}

	/** What a stage hands back on success; its output is already saved. The metadata goes to the stage run. */
	private record Done<T>(T value, String model, Long latencyMs, Long inputTokens, Long outputTokens, Double cost,
			String raw) {
	}

	private interface Work<T> {
		Done<T> run() throws Exception;
	}

	private record Outcome<T>(T value, boolean failed) {
	}

	/** Reruns {@code from} and every later stage, reusing the stored outputs of the earlier ones. */
	public void run(long caseId, Stage from, StageEventSink sink) {
		CaseRecord c = cases.find(caseId).orElseThrow(() -> new IllegalArgumentException("No case " + caseId));
		CaseSubmissionForm form = mapper.treeToValue(c.form(), CaseSubmissionForm.class);
		String id = String.valueOf(caseId);
		boolean injection = injectionDetector.detect(form.description());
		List<HistoryEntry> history = history(c);

		ImageDescription image = from == Stage.IMAGE ? null : c.imageDescription();
		List<RuleResult> rules = from.ordinal() > Stage.RULES.ordinal() ? c.rules() : null;
		List<Judgment> judgments = null;
		Stage failed = null;

		if (from == Stage.IMAGE) {
			Outcome<ImageDescription> out = stage(caseId, Stage.IMAGE, sink, () -> {
				byte[] jpeg = images.find(caseId).orElseThrow(() -> new IllegalStateException("No stored image")).jpeg();
				ImageResult r = imageAnalyzer.analyze(c.caseType(), jpeg, id);
				cases.saveStageOutput(caseId, Stage.IMAGE, new StageOutput.ImageOutput(r.description()));
				return new Done<>(r.description(), r.model(), r.latencyMs(), r.promptTokens(), r.completionTokens(),
						r.cost(), null);
			});
			if (out.failed()) {
				failed = Stage.IMAGE;
			}
			else {
				image = out.value();
			}
		}

		if (from.ordinal() <= Stage.RULES.ordinal()) {
			final ImageDescription imageForRules = image;
			final boolean modelFailed = failed != null;
			Outcome<List<RuleResult>> out = stage(caseId, Stage.RULES, sink, () -> {
				long t0 = System.nanoTime();
				List<RuleResult> evaluated = ruleEngine.evaluate(ruleInput(c));
				Proposal proposal = precedence.decide(new PrecedenceInput(c.caseType(), c.reasonCategory(), evaluated,
						null, imageForRules, injection, modelFailed));
				cases.saveStageOutput(caseId, Stage.RULES, new StageOutput.RulesOutput(evaluated, proposal));
				return new Done<>(evaluated, null, (System.nanoTime() - t0) / 1_000_000, null, null, null, null);
			});
			if (out.failed()) {
				failed = Stage.RULES;
			}
			else {
				rules = out.value();
			}
		}

		if (failed == null && from.ordinal() <= Stage.JEV.ordinal()) {
			final List<RuleResult> r = rules;
			final ImageDescription img = image;
			Outcome<List<Judgment>> out = stage(caseId, Stage.JEV, sink, () -> {
				JevResult jev = jevJudge.judge(summary(c, form, r, img, history),
						images.find(caseId).map(CaseImageRepository.CaseImage::jpeg).orElse(null), id);
				ThresholdPolicy policy = ThresholdPolicy.from(jev.thresholds());
				List<Judgment> filled = jev.judgments().stream()
						.map(j -> policy.judgment(j.id(), j.value(), j.probability(), j.applicable())).toList();
				Proposal proposal = precedence.decide(new PrecedenceInput(c.caseType(), c.reasonCategory(), r, filled,
						img, injection, false));
				cases.saveStageOutput(caseId, Stage.JEV, new StageOutput.JevOutput(filled, jev.thresholds(), proposal));
				var usage = jev.usage();
				return new Done<>(filled, jev.model(), jev.latencyMs(), usage == null ? null : usage.inputTokens(),
						usage == null ? null : usage.outputTokens(), usage == null ? null : usage.cost(),
						jev.rawAnswersJson());
			});
			if (out.failed()) {
				failed = Stage.JEV;
				saveFailedProposal(caseId, c, rules, null, image, injection);
			}
			else {
				judgments = out.value();
			}
		}
		else if (failed == null) {
			judgments = c.judgments();
		}

		if (failed == null) {
			final List<RuleResult> r = rules;
			final List<Judgment> j = judgments;
			final ImageDescription img = image;
			// recomputed from the stored inputs: a retry must not start from a failure-flavoured proposal
			final Proposal codeProposal = precedence.decide(new PrecedenceInput(c.caseType(), c.reasonCategory(), r, j,
					img, injection, false));
			Outcome<AgentResult> out = stage(caseId, Stage.AGENT, sink, () -> {
				OrderLookupResponse.OrderSummary order = c.orderId() == null ? null
						: orders.summary(c.orderId()).orElse(null);
				AgentResult result = agent.run(new AgentCaseInput(id, c.caseType(), c.reasonCategory(),
						form.orderNumber(), form.modelName(), form.description(), c.orderVerification(), order, img, r,
						j == null ? List.of() : j, codeProposal, history, LocalDate.parse(c.businessDate())));
				messages.append(caseId, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.FIRST,
						result.messageMarkdown(), MessageStatus.COMPLETE, null, null));
				cases.saveStageOutput(caseId, Stage.AGENT,
						new StageOutput.AgentOutput(result.output(), result.finalProposal()));
				return new Done<>(result, result.model(), result.latencyMs(), result.promptTokens(),
						result.completionTokens(), result.cost(), null);
			});
			if (out.failed()) {
				failed = Stage.AGENT;
				saveFailedProposal(caseId, c, rules, judgments, image, injection);
			}
		}

		finish(caseId, failed, sink);
	}

	private void finish(long caseId, Stage failed, StageEventSink sink) {
		CaseStatus status;
		if (failed == null) {
			status = CaseStatus.AWAITING_DECISION;
			cases.setStatus(caseId, status, null);
		}
		else {
			status = CaseStatus.FAILED;
			cases.setNextStep(caseId, NextStep.NEEDS_REVIEW);
			cases.setStatus(caseId, status, failed);
		}
		NextStep next = cases.find(caseId).map(CaseRecord::nextStep).orElse(null);
		sink.done(caseId, status, next);
	}

	private void saveFailedProposal(long caseId, CaseRecord c, List<RuleResult> rules, List<Judgment> judgments,
			ImageDescription image, boolean injection) {
		if (rules == null) {
			return;
		}
		try {
			Proposal p = precedence.decide(new PrecedenceInput(c.caseType(), c.reasonCategory(), rules, judgments,
					image, injection, true));
			cases.saveProposal(caseId, p);
		}
		catch (RuntimeException e) {
			log.warn("Case {}: the failure proposal could not be saved", caseId, e);
		}
	}

	private <T> Outcome<T> stage(long caseId, Stage stage, StageEventSink sink, Work<T> work) {
		int attempt = stageRuns.start(caseId, stage);
		sink.stage(stage, StageStatus.STARTED, null);
		long t0 = System.nanoTime();
		try {
			Done<T> d = work.run();
			stageRuns.finish(caseId, stage, attempt, new StageRunResult(StageStatus.COMPLETED, d.model(),
					d.latencyMs(), d.model() == null ? null : 200, null, null, d.inputTokens(), d.outputTokens(),
					d.cost(), d.raw()));
			sink.stage(stage, StageStatus.COMPLETED, null);
			return new Outcome<>(d.value(), false);
		}
		catch (Exception e) {
			StageRunResult failure = failure(e, (System.nanoTime() - t0) / 1_000_000);
			log.warn("Case {} stage {} attempt {} failed: {} {}", caseId, stage, attempt, failure.errorCode(),
					failure.errorMessage());
			stageRuns.finish(caseId, stage, attempt, failure);
			sink.stage(stage, StageStatus.FAILED, "Etap " + stage.labelPl() + " nie powiódł się");
			return new Outcome<>(null, true);
		}
	}

	private static StageRunResult failure(Exception e, long latency) {
		if (e instanceof StageFailure f) {
			return new StageRunResult(StageStatus.FAILED, null, latency, f.httpStatus(), f.code().code(),
					f.getMessage(), null, null, null, f.rawResponse());
		}
		return new StageRunResult(StageStatus.FAILED, null, latency, null, ErrorCode.INTERNAL.code(),
				e.getClass().getSimpleName() + ": " + e.getMessage(), null, null, null, null);
	}

	// ---- inputs rebuilt from the stored case ----

	private RuleInput ruleInput(CaseRecord c) {
		boolean verified = c.orderVerification() == OrderVerification.VERIFIED;
		String orderStatus = null;
		if (verified && c.orderId() != null) {
			orderStatus = sampleData.findOrder(c.orderId()).map(OrderView::status).orElse(null);
		}
		return new RuleInput(c.caseType(), c.reasonCategory(), c.orderVerification(), orderStatus,
				LocalDate.parse(c.purchaseDateEffective()), verified ? "ORDER" : "FORM", c.productId(),
				productName(c), c.orderNumberEntered(), LocalDate.parse(c.businessDate()));
	}

	private String productName(CaseRecord c) {
		if (c.productId() == null) {
			return null;
		}
		return sampleData.listProducts().stream().filter(p -> p.id() == c.productId()).map(Product::name).findFirst()
				.orElse(null);
	}

	/** The customer's history without the case itself, which is already stored as an application case. */
	private List<HistoryEntry> history(CaseRecord c) {
		if (c.customerId() == null) {
			return List.of();
		}
		return sampleData.findCustomerHistory(c.customerId(), c.id());
	}

	private static JevCaseSummary summary(CaseRecord c, CaseSubmissionForm form, List<RuleResult> rules,
			ImageDescription image, List<HistoryEntry> history) {
		RuleResult r6 = rules.stream().filter(r -> r.id() == RuleId.R6).findFirst().orElse(null);
		boolean classified = r6 != null
				&& (r6.result() == RuleOutcome.KWALIFIKUJE_SIE || r6.result() == RuleOutcome.NIE_KWALIFIKUJE_SIE);
		return new JevCaseSummary(c.caseType(), c.reasonCategory(), form.description(), image,
				classified ? r6.result() : null, classified ? r6.inputs().get("treść wpisu") : null,
				HistoryCounts.from(history, LocalDate.parse(c.businessDate())));
	}
}
