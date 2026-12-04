package pl.course.copilot.cases.view;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import pl.course.copilot.cases.persistence.CaseImageRepository;
import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.ChatMessageRepository;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.sampledata.OrderLookupResponse;
import pl.course.copilot.sampledata.OrderLookupService;

/** Builds the {@link CaseView} from the case row, stage runs, messages, image and order. */
@Component
public class CaseViewAssembler {

	private final CaseRepository cases;
	private final StageRunRepository stageRuns;
	private final ChatMessageRepository messages;
	private final CaseImageRepository images;
	private final OrderLookupService orders;

	public CaseViewAssembler(CaseRepository cases, StageRunRepository stageRuns, ChatMessageRepository messages,
			CaseImageRepository images, OrderLookupService orders) {
		this.cases = cases;
		this.stageRuns = stageRuns;
		this.messages = messages;
		this.images = images;
		this.orders = orders;
	}

	public Optional<CaseView> assemble(long caseId) {
		return cases.find(caseId).map(this::assemble);
	}

	private CaseView assemble(CaseRecord c) {
		OrderLookupResponse.OrderSummary order = c.orderId() == null ? null : orders.summary(c.orderId()).orElse(null);
		CaseView.FinalDecisionView fd = c.finalDecision() == null ? null
				: new CaseView.FinalDecisionView(c.finalDecision().decision(), c.finalDecision().source(),
						c.finalDecision().justification(), c.finalDecision().differsFromProposal(),
						c.finalDecision().decidedAt());
		return new CaseView(c.id(), c.status(), c.caseType(), c.reasonCategory(), c.form(), c.orderVerification(),
				order, c.differences(), image(c.imageDescription()),
				images.exists(c.id()) ? "/api/cases/" + c.id() + "/image" : null, c.rules(), c.judgments(),
				c.appliedThresholds(), proposal(c),
				stageRuns.latestAttempts(c.id()).stream().map(r -> new CaseView.StageView(r.stage(), r.status(),
						r.attempt(), r.errorCode() == null && r.status() != pl.course.copilot.common.StageStatus.FAILED ? null
								: new CaseView.StageError(r.errorCode(), r.httpStatus()))).toList(),
				c.failedStage(),
				messages.list(c.id()).stream().map(m -> new CaseView.MessageView(m.id(), m.role(), m.kind(),
						m.content(), m.status(), m.createdAt())).toList(),
				fd, c.createdAt(), c.updatedAt());
	}

	private static CaseView.ImageView image(ImageDescription d) {
		if (d == null) {
			return null;
		}
		return new CaseView.ImageView(d.descriptionPl(), d.signsOfUse(), d.resellableAsNew(), d.damageType(),
				d.plausibleCauses());
	}

	/** The next step column wins over the stored proposal, because a failed stage forces it. */
	private static CaseView.ProposalView proposal(CaseRecord c) {
		Proposal p = c.proposal();
		if (p == null && c.nextStep() == null) {
			return null;
		}
		if (p == null) {
			return new CaseView.ProposalView(c.proposedDecision(), c.nextStep(), null, false,
					new CaseView.Conflict(false, null, null), c.injectionDetected());
		}
		boolean conflict = p.j3Conflict() || p.agentConflict();
		String aiSide = conflict ? Optional.ofNullable(c.judgments()).orElse(List.of()).stream()
				.filter(j -> j.id() == JudgmentId.J3).map(Judgment::value).findFirst().orElse(null) : null;
		return new CaseView.ProposalView(p.decision(), c.nextStep() != null ? c.nextStep() : p.nextStep(),
				p.reasonLinePl(), p.decidedByHardRule(),
				new CaseView.Conflict(conflict, aiSide, conflict ? p.reasonLinePl() : null),
				c.injectionDetected());
	}
}
