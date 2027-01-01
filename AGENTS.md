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
.\mvnw.cmd "-Dtournament.uiTests=true" "-Dtournament.testForks=4" test # The same, in four processes at once
powershell -ExecutionPolicy Bypass -File packaging\build-installer.ps1 # Build the Windows installer (needs Inno Setup 6)
```

## Layout

- `src/main/java/model`: UI-free tournament logic. `Tournament` holds the players, schedule, current
  game, and stage, and is the only way the UI changes them. The rest covers scheduling, feasibility,
  rebuilding, playoffs, and standings.
- `src/main/java/update`: finds, downloads, and checks new versions of the app, with no JavaFX. Only an
  installed copy looks for them.
  Failed checks are retried. Each step goes in `%LOCALAPPDATA%\Tournament Master 2\updates.log`, which is the first
  place to look when someone is not offered an update. Never put players or tournaments in it.
- `src/main/java/ui`: everything on screen, one package per part of the app.
  - `main`: connects the screen. `TournamentFlow` moves between games, playoffs, final, and podium,
    `RosterEditor` changes players, `ScheduleEditor` changes the schedule, `LineupEditor` opts players in and
    out of the playoffs, and `TournamentScreen` holds
    the updates that involve several panels. `UpdateFlow` offers a new version of the app between
    tournaments. `MainController` only puts these together.
  - `standings`, `scoreboard`, `schedule`: the three panels, each with its own FXML and controller.
  - `bracket`, `gamelog`, `help`, `cutscene`, `dialog`: the other windows.
  - `update`: the button that offers a new version and fills as it downloads.
  - `motion`, `style`, `sound`, `input`: animations, looks, sounds, and controls shared by the rest.
- `src/main/resources`: FXML, CSS, images, and audio. `css/main-view.css` imports one file per area from
  `css/main`. Image paths in those are relative to `main-view.css`, not to the imported file.
- `packaging`: the Windows installer. `build-installer.ps1` bundles the app with Java and runs `installer.iss`,
  leaving the result in `target/installer/<version>`. A release on GitHub is tagged `v<version>` and carries both
  files from there: the installer, and the `update.properties` that tells installed copies about it.
- `.github/workflows/release.yml`: has GitHub test, build, and publish a version when its tag is pushed. Running it by
  hand from the Actions page is a practice build that publishes nothing.
- `src/test/java`: JUnit 4 tests. Scheduling tests are extensive. Live UI tests are in `ui/main`, one class
  per feature, sharing `MainScreenTest`.
- `BACKEND_SCHEDULING.md`: scheduling rules and their verification.
- `WITHDRAWAL_INVESTIGATION.md`: a mathematical investigation, not current policy.

## Working rules

- Keep tournament rules in `model`, with no JavaFX dependency beyond a player's `Color`.
- Previews of roster or length changes must not mutate state until confirmed.
  Cancel must leave the tournament unchanged.
- Completed games keep their results and original rounds. Discounted games stay
  as history and do not count toward standings or games each.
- Give a new behaviour to the panel or class it belongs to, or a new focused class. Keep `MainController`
  to wiring.
- Match the existing style: Allman braces, Javadoc on classes and methods, and
  Canadian spelling such as `colour` in names and comments.
- Run `.\mvnw.cmd test` after logic changes. Run the UI tests after changes to
  flows they cover. Say plainly when a visual change has not been seen running.
- The version is written only in `pom.xml`, as `revision`. The app reads it through `AppVersion`.
- To try an update without publishing, serve those files the way GitHub lays them out on `127.0.0.1`, and start
  the installed app with `JAVA_TOOL_OPTIONS=-Dtournament.updateSite=http://127.0.0.1:<port>/releases`.
- Never change the file names, tag format, or `releases` address, since copies already installed rely on them.
- Never change `AppId` in `installer.iss`. Windows uses it to recognize an installed copy when updating.
- Package and folder names must match exactly, including case.
- Maven builds to `target/maven`. VS Code's Java tooling owns `target/classes`, so keep them separate.

## Sharing work between agents

- The user alternates between Codex and Claude Code as usage runs out. Only one
  agent should work in this checkout at a time.
- Before starting, check `git status`, `git diff`, and recent commits. Uncommitted
  changes may be the other agent's unfinished work, so never discard them.
- Commit or push only when the user asks. Pushing a `v` tag releases that version to everyone, so never push one
  unless the user asks for a release.
- Commit messages are a short, plain description of the user-visible change.
