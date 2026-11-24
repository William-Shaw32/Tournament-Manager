# Tournament Master

JavaFX desktop app for running tournaments, originally ping pong for friends and
family. It covers player setup, round robin scheduling, playoffs, and a final
podium. This file is the shared guide for Codex and Claude Code. Keep it
tool-neutral, and put project guidance here rather than in `CLAUDE.md`.

## Commands

Requires JDK 25 or newer. Maven and JavaFX come through the wrapper.

```powershell
.\mvnw.cmd javafx:run                       # Run the app
.\mvnw.cmd test                             # Run tests, skipping live UI tests
.\mvnw.cmd "-Dtournament.uiTests=true" test # Include live JavaFX tests (needs a desktop)
```

## Layout

- `src/main/java/data_classes`: UI-free tournament logic, including scheduling,
  feasibility, rebuilding, playoffs, and standings.
- `src/main/java/controllers`: FXML controllers, cutscenes, and animations.
  `MainController` coordinates most of the UI.
- `src/main/java/utilities`: dialogs, colouring, drag and drop, sounds, trophies,
  and helpers for `MainController`.
- `src/main/resources`: FXML, CSS, images, and audio.
- `src/test/java`: JUnit 4 tests. Scheduling tests are extensive.
- `BACKEND_SCHEDULING.md`: scheduling rules and their verification.
- `WITHDRAWAL_INVESTIGATION.md`: a mathematical investigation, not current policy.

## Working rules

- Keep tournament rules in `data_classes`, with no JavaFX dependency.
- Previews of roster or length changes must not mutate state until confirmed.
  Cancel must leave the tournament unchanged.
- Completed games keep their results and original rounds. Discounted games stay
  as history and do not count toward standings or games each.
- Prefer adding focused classes over growing `MainController`.
- Match the existing style: Allman braces, Javadoc on classes and methods, and
  Canadian spelling such as `colour` in names and comments.
- Run `.\mvnw.cmd test` after logic changes. Run the UI tests after changes to
  flows they cover. Say plainly when a visual change has not been seen running.
- Package and folder names must match exactly, including case.
- Maven builds to `target/maven`. VS Code's Java tooling owns `target/classes`, so keep them separate.

## Sharing work between agents

- The user alternates between Codex and Claude Code as usage runs out. Only one
  agent should work in this checkout at a time.
- Before starting, check `git status`, `git diff`, and recent commits. Uncommitted
  changes may be the other agent's unfinished work, so never discard them.
- Commit or push only when the user asks.
- Commit messages are a short, plain description of the user-visible change.
