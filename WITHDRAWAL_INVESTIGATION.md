# Withdrawal: at most one forfeit

> **Historical note:** This investigation predates live player removal. The app
> now supports withdrawal using a different policy: played games against the
> departing player are discounted, with no forfeits. See
> `BACKEND_SCHEDULING.md` for current behaviour. Statements below that withdrawal
> is unimplemented, and the test counts, describe the time of this investigation.

**Repeated-withdrawal finding:** The at-most-one-forfeit guarantee below does
not extend to consecutive withdrawals. A valid first-round counterexample and
exhaustive small-history checks are documented at the end. It must not be used
as a general removal policy.

## Result and scope

For a tournament with an unchanged original roster up to this withdrawal,
sequential rounds, at least two survivors, and at most one occurrence of each
pair per round, at most one forfeit suffices to make equal final survivor totals
possible. Games against the departing player still count. This is an existence
result, not a guarantee of a short extension or of any particular requested target.

The proof below allows unequal individual game counts within a round while
requiring equal totals across the tournament. Existing completed rounds remain
historical rounds; they are not resized to the smaller roster. This differs from
`ScheduleFeasibility`, which assumes equal individual counts in every full and
partial round for the updated roster. The existing production backend therefore
does NOT yet implement withdrawal, and this result does not establish feasibility
under that stronger per-round model. Prior roster changes also require separate
analysis; their completed-round counts need not have the common baseline used
here.

## Necessity of the forfeit

Let m be the number of survivors, D the departing player's completed appearances,
and S the sum of survivor appearances. Each survivor-survivor game contributes
two to S; each departing-player game contributes one. Thus S has the parity of D.
Every new survivor-survivor match adds two to S. Equal final totals T therefore
require m*T-D to be even. If m is even and D is odd, no T can work.

One additional departing-player forfeit changes D and S by one, removing that
obstruction. An unused scheduled departing-player game exists in this case:
with m+1 odd original players, each valid original per-player target is even.
The departing player has an odd completed count, so has not finished their games.
Each prior full round contributed m (even), so the current-round count is odd
and cannot have exhausted its even round target.

## Constructive sufficiency

All survivors have the same baseline B from completed full rounds. In the current
round, let c_i be 1 if survivor i has played the departing player (including a
necessary forfeit), and 0 otherwise. Let k be the number with c_i=1.

Complete every missing survivor-survivor pairing in the current round. No pair
is repeated. Survivor i now has B+(m-1)+c_i appearances: two groups differing
by exactly one, regardless of the previous order of matches.

If m-k is even, pair off the c_i=0 group in a fresh round. Everyone then has B+m
games. If that group is empty, no correction is needed.

Otherwise m is odd and k is even (the forbidden even-m/odd-k case was repaired
by the forfeit). In a fresh round form a cycle through all survivors, putting
the c_i=1 players first in consecutive pairs. Remove each edge joining one such
pair. Those players receive one game each; everyone else receives two. There
are no repeated pairs, and everyone finishes with B+m+1 games. This case has
m>=3, so a simple cycle exists.

Additional complete survivor round robins increase everyone's total equally,
giving arbitrarily high feasible targets under these rules. Two survivors are
covered by the first construction; fewer than two cannot continue a tournament.

## Verification

`WithdrawalInvestigationTest` enumerates every possible played subset of a
current round with 3 through 6 original players, with 0 through 3 preceding full
rounds: 135,456 histories. Each is a valid chronological prefix of an ordering
of that round. It constructs the extension, verifies equal final survivor totals,
and checks every added pairing for repetition within its round. Exactly 2,064
histories require the parity-correcting forfeit. All pass.

The full Maven suite passes 899 tests. This investigation adds tests and notes
only; it does not add production withdrawal support or change scheduling policy.

## Repeated withdrawals: counterexample

Begin with A,B,C,D, with a full round scheduled. Play A-C and A-D first; no
second-round games or out-of-order round progression are involved.

1. D leaves. The remaining counts are A=2, B=0, C=1. Regenerating to target 3
   is possible: add A-B and B-C in round one, then B-C in round two. This is a
   completion witness, not games that have already been played.
2. Before any regenerated game is played, C also leaves. A=2 and B=0 remain.
3. Every future A-B game increases both counts equally, so the difference stays
   two. Zero or one C forfeits cannot remove it. Two forfeits to B could, but
   they would need separate rounds to avoid repeating C-B within a round.

The failed guarantee is not just a matter of looking at the next departing
player's count. After earlier withdrawals, parity must be calculated from the
sum S of the *survivors'* historical appearances: m*T-S must be even. Games
between two departed players no longer contribute to S. For example, if only
A-D was played and D leaves, subsequently removing C (zero games played) leaves
A=1,B=0, requiring a correction despite C's even count.

With exactly two survivors, their appearance difference is invariant under all
new survivor-survivor games. At most one new departing-player forfeit can adjust
that difference by at most one. This supplies a definitive impossibility test,
independent of round ordering or the chosen target.

Three additional regression tests check this counterexample, the changed parity
condition, and all 64 first-round histories on four original players with D then
C removed immediately. Of those, 32 have an explicitly verified first-removal
completion to target 3 within two rounds; 4 cannot accommodate the next removal
with zero or one additional forfeit. The complete suite now passes 902 tests.
No production code or withdrawal policy was changed.
