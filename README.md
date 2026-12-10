# Tournament Manager

Tournament Manager is a JavaFX desktop app for running a table-tennis event from player registration through the final podium. An organizer can build a round-robin schedule, record results as games finish, follow the standings and advance qualifiers into playoffs.

![Tournament Manager shows Maya, Daniel, Sofia, Liam, Nina and Owen on the roster beside nine generated round-robin pairings.](docs/images/tournament-schedule.png)

## Running an event

- Set up the roster and generate a schedule under player and match-count constraints.
- Drag games into a different order. Preview roster changes and rebuild the remaining schedule while keeping completed results.
- Review game history and standings, then use the playoff bracket to follow the elimination rounds.

The scheduling code is independent of JavaFX. The [scheduling guide](BACKEND_SCHEDULING.md) describes the constraints and how the implementation checks them.

## Run and test

Install JDK 25 or later. The Maven wrapper resolves Maven and JavaFX on the first run. From the repository root on Windows:

```powershell
.\mvnw.cmd javafx:run
.\mvnw.cmd test
```

The VS Code build task (Ctrl+Shift+B) also launches the app. To include live JavaFX tests on a desktop, run `.\mvnw.cmd "-Dtournament.uiTests=true" test`.
