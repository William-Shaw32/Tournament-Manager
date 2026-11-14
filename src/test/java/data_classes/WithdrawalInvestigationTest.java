package data_classes;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Constructive investigation only: does not implement a withdrawal UI or mutate production state. */
public class WithdrawalInvestigationTest
{
    @Test public void backToBackRemovalCanRequireTwoForfeitsEvenBeforeRoundTwo()
    {
        // Original roster A,B,C,D; only A-C and A-D have been played.
        // Both belong to round one and can precede the other four pairings.
        int[] totals = {2, 0, 1, 1};
        boolean[][] firstRound = new boolean[4][4];
        firstRound[0][2] = firstRound[2][0] = true;
        firstRound[0][3] = firstRound[3][0] = true;

        // D leaves. There IS a valid regenerated schedule for A,B,C at T=3:
        // A-B and B-C in round one, then B-C in a fresh round.
        int[] witness = totals.clone();
        boolean[][] witnessRound = new boolean[4][4];
        for(int i = 0; i < 4; i++) witnessRound[i] = firstRound[i].clone();
        add(witnessRound, witness, 0, 1);
        add(witnessRound, witness, 1, 2);
        add(new boolean[4][4], witness, 1, 2);
        assertEquals(3, witness[0]);
        assertEquals(3, witness[1]);
        assertEquals(3, witness[2]);

        // C immediately leaves BEFORE any regenerated games are played.
        // A and B still have 2 and 0. Every future A-B game preserves that gap.
        assertEquals(2, totals[0] - totals[1]);
        // Either possible single C forfeit fails to equalize the survivors.
        assertNotEquals(totals[0] + 1, totals[1]);
        assertNotEquals(totals[0], totals[1] + 1);
        // Two C-B forfeits, in separate rounds, would suffice for equal totals.
        // This is a possible policy, not something implemented or recommended here.
        add(firstRound, totals, 1, 2);
        add(new boolean[4][4], totals, 1, 2);
        assertEquals(totals[0], totals[1]);
    }

    @Test public void earlierDeparturesChangeParityRuleForNextRemoval()
    {
        // Only A-D was played; D has left. C now leaves without having played.
        // The next departing player's own count is even (zero), yet A and B
        // have odd combined appearances. One C-B forfeit is necessary.
        int[] totals = {1, 0, 0};
        assertEquals(0, totals[2] % 2);
        assertEquals(1, (totals[0] + totals[1]) % 2);
        add(new boolean[3][3], totals, 1, 2);
        assertEquals(totals[0], totals[1]);
    }

    @Test public void exhaustiveTwoRemovalHistoriesCheckSingleForfeitClaim()
    {
        int verified = 0, failures = 0;
        // Enumerate all first-round histories for A,B,C,D, first remove D,
        // then immediately remove C. Restrict to histories where the first
        // removal has an explicit valid three-player completion witness.
        for(int mask = 0; mask < 64; mask++)
        {
            int[] counts = new int[4];
            boolean[][] played = new boolean[4][4];
            int bit = 0;
            for(int a = 0; a < 4; a++)
                for(int b = a + 1; b < 4; b++, bit++)
                    if((mask & (1 << bit)) != 0)
                    {
                        played[a][b] = played[b][a] = true;
                        counts[a]++;
                        counts[b]++;
                    }
            // Exact three-player completion equations, checked against unused
            // first-round pairs and one fresh round. T=3 gives two rounds.
            boolean firstRemovalWorks = false;
            int target = 3;
            int[] remaining = {target - counts[0], target - counts[1], target - counts[2]};
            for(int ab = 0; ab <= 2; ab++)
                for(int ac = 0; ac <= 2; ac++)
                    for(int bc = 0; bc <= 2; bc++)
                        if(ab + ac == remaining[0] && ab + bc == remaining[1]
                            && ac + bc == remaining[2]
                            && ab <= (played[0][1] ? 1 : 2)
                            && ac <= (played[0][2] ? 1 : 2)
                            && bc <= (played[1][2] ? 1 : 2))
                            firstRemovalWorks = true;
            if(!firstRemovalWorks) continue;
            verified++;
            int difference = Math.abs(counts[0] - counts[1]);
            boolean oneForfeitEnough = difference <= 1;
            // Independent direct check: no forfeit, a forfeit to A, or to B.
            boolean direct = counts[0] == counts[1]
                || counts[0] + 1 == counts[1] || counts[0] == counts[1] + 1;
            assertEquals(direct, oneForfeitEnough);
            if(!oneForfeitEnough) failures++;
        }
        assertTrue(verified > 0);
        assertTrue("The universal one-forfeit claim must be rejected", failures > 0);
        System.out.println("Repeated withdrawals: " + verified + " histories with a valid first removal; "
            + failures + " cannot reach equal final two-player totals with at most one new forfeit.");
    }

    @Test public void atMostOneForfeitConstructsEqualTotalsWithoutRepeatingWithinRounds()
    {
        long histories = 0;
        long forfeits = 0;
        // m survivors, plus departing player at index m. Every subset of a current
        // full round is a valid prefix of some ordering of that round.
        for(int m = 2; m <= 5; m++)
        {
            int edges = m * (m + 1) / 2;
            for(int history = 0; history < (1 << edges); history++)
                for(int pastRounds = 0; pastRounds <= 3; pastRounds++)
                {
                    boolean[][] current = new boolean[m + 1][m + 1];
                    int bit = 0, departedGames = pastRounds * m;
                    for(int a = 0; a <= m; a++)
                        for(int b = a + 1; b <= m; b++, bit++)
                            if((history & (1 << bit)) != 0)
                            {
                                current[a][b] = current[b][a] = true;
                                if(b == m) departedGames++;
                            }
                    boolean needsForfeit = m % 2 == 0 && departedGames % 2 == 1;
                    if(needsForfeit)
                    {
                        // A legal unused departing pairing in this round always exists:
                        // m is even, but the number already used here is odd.
                        int opponent = 0;
                        while(opponent < m && current[opponent][m]) opponent++;
                        assertTrue(opponent < m);
                        current[opponent][m] = current[m][opponent] = true;
                        departedGames++;
                        forfeits++;
                    }
                    int[] totals = new int[m];
                    int k = 0;
                    List<Integer> metDeparting = new ArrayList<>();
                    List<Integer> notMetDeparting = new ArrayList<>();
                    // Complete all missing survivor pairings in the current round.
                    for(int a = 0; a < m; a++)
                    {
                        totals[a] = pastRounds * m;
                        for(int b = 0; b <= m; b++) if(current[a][b]) totals[a]++;
                        if(current[a][m]) { metDeparting.add(a); k++; }
                        else notMetDeparting.add(a);
                    }
                    for(int a = 0; a < m; a++)
                        for(int b = a + 1; b < m; b++)
                            if(!current[a][b])
                            {
                                current[a][b] = current[b][a] = true;
                                totals[a]++;
                                totals[b]++;
                            }
                    boolean[][] next = new boolean[m][m];
                    if(notMetDeparting.size() % 2 == 0)
                    {
                        // The low group needs one extra appearance each.
                        for(int i = 0; i < notMetDeparting.size(); i += 2)
                            add(next, totals, notMetDeparting.get(i), notMetDeparting.get(i + 1));
                    }
                    else
                    {
                        // m is odd and k is even. A cycle gives everyone two;
                        // removing paired edges among the high group leaves them one.
                        assertEquals(1, m % 2);
                        assertEquals(0, k % 2);
                        List<Integer> order = new ArrayList<>(metDeparting);
                        order.addAll(notMetDeparting);
                        for(int i = 0; i < m; i++)
                        {
                            if(i < k && i % 2 == 0) continue;
                            add(next, totals, order.get(i), order.get((i + 1) % m));
                        }
                    }
                    for(int total : totals) assertEquals(totals[0], total);
                    assertEquals(0, ((long)m * totals[0] - departedGames) % 2);
                    histories++;
                }
        }
        System.out.println("Withdrawal construction: " + histories + " valid histories; "
            + forfeits + " required exactly one forfeit; all reached equal survivor totals.");
    }

    private static void add(boolean[][] round, int[] totals, int a, int b)
    {
        assertNotEquals(a, b);
        assertFalse("No repeated pairings in a round", round[a][b]);
        round[a][b] = round[b][a] = true;
        totals[a]++;
        totals[b]++;
    }
}
