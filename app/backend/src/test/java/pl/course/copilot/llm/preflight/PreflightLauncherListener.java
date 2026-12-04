package pl.course.copilot.llm.preflight;

import org.junit.platform.launcher.LauncherSession;
import org.junit.platform.launcher.LauncherSessionListener;

import pl.course.copilot.llm.TestAppProperties;

/**
 * ADR-008 section 3.2: runs the preflight once before any test of the Failsafe run. An exception here fails the run.
 */
public class PreflightLauncherListener implements LauncherSessionListener {

	@Override
	public void launcherSessionOpened(LauncherSession session) {
		if (!"true".equals(System.getProperty("app.preflight.enabled"))) {
			return;
		}
		new PreflightCheck(TestAppProperties.load()).run(true);
	}
}
