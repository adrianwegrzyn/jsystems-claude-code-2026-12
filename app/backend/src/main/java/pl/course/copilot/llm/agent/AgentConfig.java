package pl.course.copilot.llm.agent;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.llm.guard.InjectionDetector;
import pl.course.copilot.llm.guard.MessageAssembler;
import pl.course.copilot.llm.guard.NumberGuard;

/** The pure, stateless collaborators of the AGENT stage (and of the pipeline) as singletons. */
@Configuration(proxyBeanMethods = false)
public class AgentConfig {

	@Bean
	NumberGuard numberGuard() {
		return new NumberGuard();
	}

	@Bean
	InjectionDetector injectionDetector() {
		return new InjectionDetector();
	}

	@Bean
	MessageAssembler messageAssembler() {
		return new MessageAssembler();
	}

	@Bean
	DecisionPrecedence decisionPrecedence() {
		return new DecisionPrecedence();
	}
}
