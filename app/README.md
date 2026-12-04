# App — Hardware Service Decision Copilot

The application lives in this folder: a Spring Boot backend (`backend/`), an Angular frontend (`frontend/`) and a Playwright end-to-end suite (`e2e/`), built by one Maven aggregator.

- Requirements: [`../docs/PRD.md`](../docs/PRD.md)
- Architecture and stack: [`../docs/ADR/000-main-architecture.md`](../docs/ADR/000-main-architecture.md)
- Commands, verification and agent rules: [`AGENTS.md`](AGENTS.md)

The only verification command is `.\mvnw verify` in this folder. It calls the real LLM and Jev endpoints; see [`AGENTS.md`](AGENTS.md) before running it.
