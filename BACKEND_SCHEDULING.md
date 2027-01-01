# Rebuilding unplayed round robin games

## Player withdrawal

The live Remove action now uses the same Fewer / Same / More dialog as Add.
It is disabled during playoffs, after completion, when no player is selected,
or when only two players remain. Either nonzero current score blocks a roster
change with a Close-only message before any length dialog appears.

`Schedule.withoutPlayer` creates a non-mutating preview: played games against
the departing player become discounted history, and their unplayed fixtures
disappear. Feasibility ignores discounted games; rebuilding preserves them in
their historical round, even when only discounted history remains in a trailing
round. They are played/locked, skipped by advancement, faded and struck through,
with no tooltip. They do not count in Games Each or Remaining Games. Previously
discounted games remain discounted through subsequent removals and additions.

Completed games store both scores. `TournamentStandings.calculate` rebuilds
statistics from counted preliminary results plus the baseline captured when the
tournament started. This retains statistics kept from earlier tournaments while
removing only the current tournament's discounted wins/appearances/rallies.
Calculation and regeneration occur before committing the removal, so Cancel
changes neither history, standings, roster, colours nor the current game.

The existing unstarted bracket/order is preserved when its advancing count
still fits the reduced roster. If fewer players remain than were configured to
advance, that count is reduced to the remaining roster size and the bracket is
rebuilt. Pending bracket edits remain pending.

Removal validation covers 9,459 regenerated schedules/standings at start, middle,
near completion, completion and round boundaries, repeated removals followed by
additions, retained historical stats, and history-only trailing rounds. Live
JavaFX tests also check Cancel, active-score blocking, bracket resizing, the
two-player cutoff, and actual faded strikethrough rendering without a tooltip.

`ScheduleFeasibility` is a read-only feasibility backend, independent of the UI
and of `ScheduleBuilder`'s game-ordering heuristics:

```java
// Include the newcomer in updatedPlayers before taking this snapshot.
var feasibility = new ScheduleFeasibility(updatedPlayers, schedule);
var options = feasibility.nearestOptions(currentGamesEach);
boolean possible = feasibility.isFeasible(candidateGamesEach);
```

The options contain only the nearest feasible positive lower value, the current
positive value if feasible, and the nearest feasible higher value. Missing values
use `OptionalInt.empty()`. No player stats, games, rounds, or bracket are changed.
Create a new snapshot after subsequent results or roster changes.

## Round semantics

Completed games keep their original preliminary round indices and player
identities. Unplayed games may be replaced. Playoff rounds are excluded, and
rebuilding is rejected after playoffs start. Duplicate played pairings within a
round, missing roster players, and duplicate roster identities are rejected.

For N updated players and G games each, divide G by N-1: the quotient gives full
rounds and the remainder gives the per-player target in one final partial round.
Every full round can be completed by adding its missing pairs. Played games
cannot be discarded by choosing a target with fewer rounds. Trailing rounds with
no completed games can disappear. Pairings may repeat across rounds, never
within a round.

This model permits reopening an earlier round to play its missing pairings after
a roster change. A later UI/schedule-rebuild integration must account for that;
this backend does not insert games or move the current-game cursor.

## Exact partial-round decision

For each player, subtract played appearances in that round from its target.
Negative requirements or invalid parity fail immediately. Remove all played
pairings, and exclude pairings involving players whose requirement is zero.

Reduce the remaining degree requirements (an f-factor problem) to perfect
matching: give every required appearance a slot node, and every available pair
two endpoint nodes joined to each other. Each endpoint also connects to every
slot of its own player. In a perfect matching, the two endpoints either match
each other (unused pair) or both match player slots (selected pair). Therefore
a perfect matching exists exactly when a round completion exists.

`PerfectMatching` uses iterative augmenting paths with Edmonds' blossom
contraction, rather than recursive scheduling search. Its matching phase is
O(V^3) in the expanded graph's vertices. This is an exact finite decision;
it does not attempt game ordering. The expanded graph uses O(N^2) vertices and
up to O(N^3) edges, so very large rosters still have a resource cost.

Option searches are bounded. Completing every round that contains played games
to a full round robin supplies a guaranteed feasible upper bound (or the next
full-round multiple if the current target is already higher). Only Java integer
range exhaustion can remove the higher option for a valid snapshot.

## Playoff order

`PlayoffBuilder` lists each playoff round in bracket order, from the top of its
column to the bottom. Once a round's players are known,
`Schedule.orderPlayoffRound` orders it with the round robin heuristic: fewest
games played, then longest rest, each summed over both players. Exact ties
follow the bracket. For the first playoff round, that is when the playoffs start,
since the seeds can still change before then. For later rounds, it is when the
previous round ends. One check comes first: a game with someone from the game
just played never opens the round when another can. Rest follows the order games
were really played in, since a reopened round is played later than its place in
the schedule.

A playoff round cannot be reordered by hand until every game in it has its
players. With no round robin, that is when the tournament starts and the seeds
are set. Any order set afterwards is kept. The bracket never changes. The final
round is not reordered, so third place stays before the final by default. The
first round of a tournament with no round robin has no history to use and stays
in bracket order.

## Opting in and out

Once every round robin game is played, and until the playoffs start, players can
opt in or out. `PlayoffLineup` holds who is in, and `Tournament.previewLineup`
gives a copy to change and apply with `applyEdit`. It is not offered when there
is no round robin.

- Seeds go to whoever is in, in standings order. Nobody is eliminated, and no
  statistics change, until the playoffs start.
- Opting in adds a spot and opting out takes one away. With 2 spots, the best
  player who missed the cut moves up instead, since a bracket cannot be smaller.
- Raising the spots adds the best player who missed the cut, then the best who
  opted out. Lowering them drops the lowest player who is in, who has then only
  missed the cut.
- The only thing remembered is that a player who is out opted out. It is
  forgotten as soon as they are back in, whether by choice or by the spots.
- A third place game needs 4 players, so nobody can opt out below that. With 2
  spots it is played by the best two outside the final who have not opted out.
  Anyone else opting in then joins all four in a bracket of 5, as 3 spots cannot
  have the game.
- If the round robin reopens, or a player is added or removed, the choices are
  forgotten and the spots are filled from the top of the standings again.

## Third place

Playoff spots count the players who can still win the tournament.
`Schedule.offersThirdPlaceGame` decides when a third place game can be chosen:

- With 4 or more spots, the semifinal losers play it.
- With 2 spots, third and fourth in the round robin standings play it, with no
  semifinals. This needs at least 4 players. With no round robin, seeds 3 and 4
  play it. Without the game, the best player outside the final takes third place
  when the playoffs start, even if they opted out, and with no round robin nobody
  does.
- With 3 spots there is no game, since the semifinal loser is already third.

`Schedule.fitPlayoffsTo` drops the game if removing players leaves nobody to
play it.

## Verification

Run `.\mvnw.cmd test`. Tests compare partial-round decisions against independent
enumeration of every final simple graph for all histories on two through six
players. The blossom matcher is separately compared with exhaustive matching on
every six-vertex graph and seeded larger graphs. Integration cases cover parity,
feasibility gaps, newcomers across multiple rounds, nearest options, snapshot
immutability, playoffs, invalid history, and integer bounds.

The expanded progress suite reports 898 JUnit cases, including 885 parameterized
small-tournament scenarios. Each scenario checks both prefix play order and
scattered completed games against an exhaustive regular-graph oracle, yielding
1,770 snapshots. It covers every completed-game count, zero to two newcomers,
and tournaments spanning up to four rounds.

Larger-roster stress adds 2,946 snapshots (up to 26 players after newcomers),
including start, quarter, middle, final two games, final game, completion, and
either side of round boundaries. It checks full-round completion certificates,
the existing schedule as a witness for unchanged rosters, and nearest-option
selection. A further 1,806 snapshots use actual `ScheduleBuilder` output, checking
every progress point and every candidate through a guaranteed full-round bound.
The latter also verifies that fixing another played game cannot create a
previously impossible completion. These larger tests are property/integration
checks; exhaustive independent feasibility verification is limited to six players.

Explicit regression cases cover an eight-player tournament at 30, 31, and 32
completed games, where adding a ninth player requires completing a full round
plus a partial round (10 games each). Another case checks the last-match tipping
point: at two games each, replacing one unplayed match with two newcomer matches
works, but after that original match is played, the same target is impossible.

## Live add-player integration

`ScheduleRebuilder.rebuild(updatedPlayers, schedule, gamesEach)` now recovers
pairings from the exact matching result, constructs the new rounds, and orders
new matches using appearance/rest priorities. Completed `Game` objects, results,
and their round indices are retained. Unplayed preliminary games are replaced;
the unstarted playoff configuration is carried forward. Existing played games
retain their relative order within each round, preceding its newly ordered games.
The original schedule and player statistics are not mutated by rebuilding.

During a live preliminary stage, Add opens a three-choice dialog: nearest lower,
current, nearest higher. Unavailable choices remain visible and faded. Totals
include the confirmed playoff games, if any. Cancel leaves the entire tournament
unchanged, including entered current-game scores and the colour cache. Confirm
adds exactly one player and resumes at the first unplayed game; entered current
scores are reset as explained by the dialog. Add is disabled after playoffs start.
Pending bracket edits remain pending through this workflow.

`ScheduleRebuilderTest` validates 1,505 complete regenerated schedules, including
round uniqueness, exact per-player targets, preserved completed objects, and
playoff settings. Other cases cover repeated additions and skipping completed
games during advancement.

Live JavaFX integration checks are opt-in because they require a graphical
desktop: `.\mvnw.cmd "-Dtournament.uiTests=true" test`. They cover disabled options,
totals, Cancel, confirming additions, result preservation, pending bracket edits,
and the playoff cutoff. The normal `.\mvnw.cmd test` run skips the live UI class.
