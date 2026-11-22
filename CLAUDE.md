# CLAUDE.md

All agent instructions for this repository live in `AGENTS.md`, shared by every coding agent. Keep rules there, not here.

@AGENTS.md

## Claude Code specifics

- Project settings and the verification hook are in `.claude/settings.json`. The Stop hook runs `./gradlew spotlessApply test` whenever files under `weatherstation/` have uncommitted changes, and reports failures back before finishing.
- Procedures are available as skills: `/release` and `/firmware-change`.
