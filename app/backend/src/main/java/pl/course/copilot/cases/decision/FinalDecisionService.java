package pl.course.copilot.cases.decision;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.view.CaseView;
import pl.course.copilot.cases.view.CaseViewAssembler;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.NextStep;

/** Final decision rules, ADR-001 sections 3.3 and 5. Validation (400) comes before state checks (409). */
@Service
public class FinalDecisionService {

	static final int JUSTIFICATION_MAX = 2000;

	private final CaseRepository cases;
	private final CaseViewAssembler assembler;

	public FinalDecisionService(CaseRepository cases, CaseViewAssembler assembler) {
		this.cases = cases;
		this.assembler = assembler;
	}

	public CaseView decide(long caseId, DecisionRequest request) {
		CaseRecord c = cases.find(caseId).orElseThrow(
				() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Nie znaleziono sprawy"));
		if (request == null || request.action() == null) {
			throw bad("Wybierz sposób zapisu decyzji");
		}
		if (request.action() == DecisionRequest.Action.MANUAL) {
			validateManual(request);
		}
		if (c.status() == CaseStatus.CLOSED) {
			throw conflict("Decyzja została już zapisana");
		}
		if (c.status() == CaseStatus.PROCESSING) {
			throw conflict("Sprawa jest w trakcie przetwarzania");
		}

		Decision decision;
		DecisionSource source;
		String justification;
		Boolean differs;
		if (request.action() == DecisionRequest.Action.CONFIRM) {
			if (c.status() != CaseStatus.AWAITING_DECISION || c.nextStep() != NextStep.READY
					|| c.proposedDecision() == null) {
				throw conflict("Zatwierdzenie jest możliwe tylko dla gotowej propozycji");
			}
			decision = c.proposedDecision();
			source = DecisionSource.AI;
			justification = request.justification() == null || request.justification().isBlank() ? null
					: request.justification().trim();
			differs = false;
		} else {
			decision = request.decision();
			source = DecisionSource.HUMAN;
			justification = request.justification().trim();
			differs = c.proposedDecision() == null ? null : decision != c.proposedDecision();
		}
		cases.saveFinalDecision(caseId, decision, source, justification, differs);
		return assembler.assemble(caseId).orElseThrow();
	}

	private static void validateManual(DecisionRequest r) {
		if (r.justification() == null || r.justification().isBlank()) {
			throw bad("Podaj uzasadnienie decyzji");
		}
		if (r.decision() == null) {
			throw bad("Wybierz decyzję");
		}
		if (r.justification().trim().length() > JUSTIFICATION_MAX) {
			throw bad("Uzasadnienie może mieć maksymalnie 2000 znaków");
		}
	}

	private static ApiException bad(String text) {
		return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, text);
	}

	private static ApiException conflict(String text) {
		return new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, text);
	}
}
