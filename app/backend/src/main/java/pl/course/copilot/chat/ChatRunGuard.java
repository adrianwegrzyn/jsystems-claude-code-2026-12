package pl.course.copilot.chat;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/** One streaming reply per case at a time (ADR-001 section 5): an in-memory guard, released in a finally. */
@Component
public class ChatRunGuard {

	private final Set<Long> streaming = ConcurrentHashMap.newKeySet();

	/** @return true when the caller now owns the case; false when a reply is already streaming for it */
	public boolean tryAcquire(long caseId) {
		return streaming.add(caseId);
	}

	public void release(long caseId) {
		streaming.remove(caseId);
	}
}
