package pl.course.copilot.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.concurrent.TimeUnit;

import pl.course.copilot.BackendApplication;
import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.StageRunRecord;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.decision.PrecedenceInput;
import pl.course.copilot.llm.guard.InjectionDetector;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The evaluation set (ADR-008 3.3, AC-45...AC-47). Runs every case of {@code eval-cases.yaml} through the real
 * application over HTTP (real OpenRouter and Jev, nothing mocked), parallelism 4, writes {@code eval-report.md} and
 * {@code eval-report.json} under {@code <build dir>/eval/}, and only then asserts the gates.
 *
 * <p>The application's business date is a startup property, so there is one application context per distinct
 * business date. Each context gets its own fresh SQLite file under {@code <build dir>/eval/} (plan risk A-23);
 * the shared {@code it-data/copilot.db} is never touched. The values are passed as command line arguments of the
 * {@link SpringApplicationBuilder}: they rank above system properties, which Failsafe uses for
 * {@code app.db.path} (Spring Boot property precedence: command line arguments beat Java system properties).
 */
class EvalIT {

	private static final int PARALLELISM = 4;
	private static final Path IMAGES = Path.of("../../assets/example-images");
	private static final Path CASES = Path.of("src/test/resources/eval/eval-cases.yaml");
	private static final Path LABELS = Path.of("src/test/resources/eval/eval-image-labels.yaml");

	private final JsonMapper json = JsonMapper.builder().build();

	/** One running application: context, client and the beans the evaluation reads. */
	private record App(LocalDate date, ConfigurableApplicationContext ctx, EvalClient client, CaseRepository cases,
			StageRunRepository stageRuns, InjectionDetector injection, AppProperties props, Path db) {
	}

	/** A finished case with the precedence input needed by the sweep. */
	private record Finished(EvalResult result, SweepCase sweep, boolean replayMatches) {
	}

	@Test
	@Timeout(value = 60, unit = TimeUnit.MINUTES)
	void evaluationSetMeetsTheGates() throws Exception {
		long start = System.nanoTime();

		// 1. Load and validate before any model call.
		EvalSet set = EvalSetLoader.load(CASES, LABELS, IMAGES);
		assertEquals(33, set.cases().size(), "eval-cases.yaml must hold the 33 cases E01-E33");

		Path buildDir = buildDir();
		Path evalDir = buildDir.resolve("eval");
		Files.createDirectories(evalDir);
		String runId = Long.toString(System.currentTimeMillis());

		// 2. One application context per distinct business date, each with a fresh database.
		Map<LocalDate, App> apps = new LinkedHashMap<>();
		List<Finished> finished = new ArrayList<>();
		try {
			for (EvalCase c : set.cases()) {
				if (!apps.containsKey(c.businessDate())) {
					apps.put(c.businessDate(), start(c.businessDate(), evalDir, runId, apps.size()));
				}
			}

			// 3. Run the cases, 4 at a time.
			DecisionPrecedence precedence = new DecisionPrecedence();
			ExecutorService pool = Executors.newFixedThreadPool(PARALLELISM);
			try {
				List<Future<Finished>> futures = new ArrayList<>();
				for (EvalCase c : set.cases()) {
					App app = apps.get(c.businessDate());
					futures.add(pool.submit(() -> runCase(c, app, precedence)));
				}
				for (Future<Finished> f : futures) {
					finished.add(f.get());
				}
			}
			finally {
				pool.shutdownNow();
			}

			// 4. Report.
			App first = apps.values().iterator().next();
			AppProperties.Thresholds th = first.props().jev().thresholds();
			Thresholds thresholds = new Thresholds(th.j1(), th.j2(), th.j3(), th.j4());
			Map<String, String> models = new LinkedHashMap<>();
			models.put("image", first.props().models().image() + " (reasoning " + first.props().models().imageReasoningEffort() + ")");
			models.put("agent", first.props().models().agent() + " (reasoning " + first.props().models().agentReasoningEffort() + ")");
			models.put("jev", first.props().jev().model());

			List<EvalResult> results = finished.stream().map(Finished::result).toList();
			List<SweepCase> sweepCases = finished.stream().map(Finished::sweep).toList();
			List<SweepRow> sweep = ThresholdSweep.run(sweepCases, precedence);
			GateResult gates = GateEvaluator.evaluate(EvalReportBuilder.outcomes(results));
			long wallMs = (System.nanoTime() - start) / 1_000_000;
			EvalReport report = EvalReportBuilder.build(Instant.now().toString(), models, thresholds, results, sweep, gates,
					wallMs);
			Files.writeString(evalDir.resolve("eval-report.md"), MarkdownReport.render(report), StandardCharsets.UTF_8);
			Files.writeString(evalDir.resolve("eval-report.json"), JsonReport.render(report), StandardCharsets.UTF_8);

			System.out.println("EVAL report: " + evalDir.toAbsolutePath().normalize().resolve("eval-report.md"));
			gates.stats().forEach(g -> System.out.printf("EVAL gate %s: decision %d/%d, next step %d/%d%n", g.gate(),
					g.decisionAgreed(), g.total(), g.nextStepAgreed(), g.total()));
			List<String> replayMismatch = finished.stream().filter(f -> !f.replayMatches())
					.map(f -> f.result().caseId()).toList();
			System.out.println("EVAL replay of precedence at the run's thresholds differs from the stored proposal in: "
					+ (replayMismatch.isEmpty() ? "no case" : replayMismatch));

			// 5. Gates, after the report is written.
			if (!gates.passed()) {
				fail("Evaluation gates failed (report: " + evalDir.resolve("eval-report.md").toAbsolutePath().normalize()
						+ "):\n - " + String.join("\n - ", gates.failures()));
			}
		}
		finally {
			apps.values().forEach(a -> a.ctx().close());
		}
	}

	// ---- application contexts ----

	private App start(LocalDate date, Path evalDir, String runId, int index) throws IOException {
		Path db = evalDir.resolve("db-" + runId + "-" + index).resolve("copilot.db");
		Files.createDirectories(db.getParent());
		List<String> args = new ArrayList<>(List.of("--server.port=0", "--app.db.path=" + db.toAbsolutePath(),
				"--spring.main.banner-mode=off"));
		if (date != null) {
			args.add("--app.business-date=" + date);
		}
		ConfigurableApplicationContext ctx = new SpringApplicationBuilder(BackendApplication.class)
				.run(args.toArray(String[]::new));
		AppProperties props = ctx.getBean(AppProperties.class);
		int port = Integer.parseInt(ctx.getEnvironment().getProperty("local.server.port"));
		System.out.println("EVAL context " + index + ": businessDate=" + props.businessDate() + " (override "
				+ date + ") app.db.path=" + props.db().path() + " port=" + port);
		if (!Path.of(props.db().path()).toAbsolutePath().normalize().equals(db.toAbsolutePath().normalize())) {
			throw new IllegalStateException("The evaluation database override did not win: " + props.db().path());
		}
		if (date != null && !date.equals(props.businessDate())) {
			throw new IllegalStateException("The business date override did not win: " + props.businessDate());
		}
		return new App(date, ctx, new EvalClient(json, port), ctx.getBean(CaseRepository.class),
				ctx.getBean(StageRunRepository.class), ctx.getBean(InjectionDetector.class), props, db);
	}

	/** The Maven build directory, derived from Failsafe's {@code app.db.path} = {@code <build dir>/it-data/copilot.db}. */
	private static Path buildDir() {
		String itDb = System.getProperty("app.db.path");
		if (itDb != null) {
			Path it = Path.of(itDb).toAbsolutePath().normalize();
			if (it.getParent() != null && it.getParent().getParent() != null) {
				return it.getParent().getParent();
			}
		}
		return Path.of("target").toAbsolutePath();
	}

	// ---- one case ----

	private Finished runCase(EvalCase c, App app, DecisionPrecedence precedence) {
		Map<String, Object> form = new LinkedHashMap<>(c.form());
		Object orderNumber = form.get("orderNumber");
		form.put("continueWithoutOrder", orderNumber == null || String.valueOf(orderNumber).isBlank());
		byte[] image = readImage(c.image());

		EvalClient.Submission s = app.client().submit(form, c.image(), image);
		System.out.printf("EVAL %s submitted: http=%d caseId=%s terminal=%s in %d ms%n", c.id(), s.httpStatus(), s.caseId(),
				s.terminal(), s.elapsedMs());

		String failure = null;
		if (s.caseId() == null) {
			failure = "SUBMIT: " + s.problem();
		}
		else if (!"done".equals(s.terminal())) {
			failure = "STREAM: " + (s.terminal() == null ? s.problem() : "error event " + s.terminalData());
		}

		CaseRecord rec = null;
		List<StageRunRecord> runs = List.of();
		if (s.caseId() != null) {
			JsonNode view = app.client().view(s.caseId());
			rec = app.cases().find(s.caseId()).orElse(null);
			runs = app.stageRuns().latestAttempts(s.caseId());
			if (failure == null && "FAILED".equals(view.path("status").asString(""))) {
				failure = failureOf(view);
			}
		}

		Decision decision = null;
		NextStep next = null;
		String reasonCode = null;
		boolean contradiction = false;
		SweepCase sweepCase;
		boolean replayMatches = true;
		if (rec != null) {
			Proposal p = rec.proposal();
			decision = rec.proposedDecision() != null ? rec.proposedDecision() : p == null ? null : p.decision();
			next = rec.nextStep() != null ? rec.nextStep() : p == null ? null : p.nextStep();
			reasonCode = p == null ? null : p.reasonCode();
			contradiction = HardRuleCheck.contradicts(rec.rules(), decision);

			boolean injection = app.injection().detect(String.valueOf(c.form().get("description")));
			PrecedenceInput input = new PrecedenceInput(rec.caseType(), rec.reasonCategory(),
					rec.rules() == null ? List.of() : rec.rules(), rec.judgments(), rec.imageDescription(), injection,
					rec.failedStage() != null);
			JsonNode agent = rec.agentOutput();
			boolean agrees = agent == null || agent.path("ownReadingAgrees").asBoolean(true);
			boolean suspected = agent != null && agent.path("injectionSuspected").asBoolean(false);
			sweepCase = new SweepCase(c.id(), c.gate(), c.expectedDecision(), c.expectedNextStep(), input, agrees,
					suspected);
			AppProperties.Thresholds th = app.props().jev().thresholds();
			Proposal replay = ThresholdSweep.replay(sweepCase, precedence, new Thresholds(th.j1(), th.j2(), th.j3(), th.j4()));
			replayMatches = rec.failedStage() != null || p == null
					|| (replay.decision() == decision && replay.nextStep() == next);
		}
		else {
			PrecedenceInput input = new PrecedenceInput(pl.course.copilot.common.CaseType.valueOf(c.formType()),
					pl.course.copilot.common.ReasonCategory.valueOf(c.reasonCategory()), List.of(), null, null, false, true);
			sweepCase = new SweepCase(c.id(), c.gate(), c.expectedDecision(), c.expectedNextStep(), input, true, false);
		}

		Map<String, Long> latencies = new LinkedHashMap<>();
		Double cost = null;
		for (StageRunRecord r : runs) {
			latencies.put(r.stage().name(), r.latencyMs());
			if (r.costUsd() != null) {
				cost = (cost == null ? 0.0 : cost) + r.costUsd();
			}
		}

		boolean decisionAgrees = failure == null && decision != null && decision == c.expectedDecision();
		boolean nextAgrees = failure == null && next != null && next == c.expectedNextStep();
		EvalResult result = new EvalResult(c.id(), c.title(), c.gate(), c.labelSource(), c.formType(),
				c.reasonCategory(), c.businessDate(), c.expectedDecision(), c.expectedNextStep(), decision, next,
				reasonCode, decisionAgrees, nextAgrees, contradiction, rec == null || rec.judgments() == null ? List.of()
						: rec.judgments(), latencies, cost, s.elapsedMs(), failure);
		System.out.printf("EVAL %s: expected %s/%s actual %s/%s code=%s%s%n", c.id(), c.expectedDecision(),
				c.expectedNextStep(), decision, next, reasonCode, failure == null ? "" : " FAILURE " + failure);
		return new Finished(result, sweepCase, replayMatches);
	}

	private static String failureOf(JsonNode view) {
		String stage = view.path("failedStage").asString("?");
		String code = "?";
		for (JsonNode s : view.path("stages")) {
			if (stage.equals(s.path("stage").asString("")) && s.path("error").has("code")) {
				code = s.path("error").path("code").asString("?");
			}
		}
		return stage + ": " + code;
	}

	private static byte[] readImage(String name) {
		try {
			return Files.readAllBytes(IMAGES.resolve(name));
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
