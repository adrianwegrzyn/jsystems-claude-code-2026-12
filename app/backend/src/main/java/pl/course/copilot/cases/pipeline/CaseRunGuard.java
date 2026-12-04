package pl.course.copilot.cases.pipeline;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** One pipeline per case at a time (ADR-001 section 3.4): an in-memory guard next to the status check. */
@Component
public class CaseRunGuard {

	private final Set<Long> running = ConcurrentHashMap.newKeySet();

	/** @return true when the caller now owns the case; false when a pipeline already runs for it */
	public boolean tryAcquire(long caseId) {
		return running.add(caseId);
	}

	public void release(long caseId) {
		running.remove(caseId);
	}

	public boolean isRunning(long caseId) {
		return running.contains(caseId);
	}
}
