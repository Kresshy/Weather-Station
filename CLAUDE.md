# CLAUDE.md

All agent instructions for this repository live in `AGENTS.md`, shared by every coding agent. Keep rules there, not here.

@AGENTS.md

## Claude Code specifics

- Project settings and the verification hook are in `.claude/settings.json`. The Stop hook runs `./scripts/verify.sh --firmware` when files under `arduino/` have uncommitted changes and `./gradlew spotlessApply test` when files under `weatherstation/` have uncommitted changes, reporting failures back before finishing.
- Procedures are available as skills: `/release`, `/firmware-change`, `/airfield-ui`, and `/protocol-change`. Keep `.claude/skills/` in sync with `.agents/skills/` when editing a skill.
