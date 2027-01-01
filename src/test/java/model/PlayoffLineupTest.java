package model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import javafx.scene.paint.Color;
import org.junit.Test;

/** Checks who is in the playoffs as players opt in and out and the number of spots changes. */
public class PlayoffLineupTest
{
    /** A lineup whose players are known by their place in the standings, from 1. */
    private static final class Draft
    {
        final List<Player> standings = new ArrayList<>();
        final PlayoffLineup lineup;

        Draft(int players, int spots, boolean thirdPlaceGame)
        {
            for(int i = 1; i <= players; i++) standings.add(new Player("Same name", Color.RED));
            lineup = new PlayoffLineup(standings, spots, thirdPlaceGame);
        }

        Draft in(int place) { lineup.optIn(standings.get(place - 1)); return this; }
        Draft out(int place) { lineup.optOut(standings.get(place - 1)); return this; }
        Draft spots(int spots) { lineup.setSpots(spots); return this; }
        boolean canOptOut(int place) { return lineup.canOptOut(standings.get(place - 1)); }
        boolean canOptIn(int place) { return lineup.canOptIn(standings.get(place - 1)); }

        /** The places in the standings of everyone with a game to play, in seed order. */
        List<Integer> playing()
        {
            return lineup.getSeeds().stream().filter(lineup::isPlaying).map(player -> standings.indexOf(player) + 1).toList();
        }

        void expect(int spots, Integer... playing)
        {
            assertEquals(Arrays.asList(playing), playing());
            assertEquals(spots, lineup.getSpots());
        }
    }

    @Test public void spotsFollowPlayersInAndOut()
    {
        Draft draft = new Draft(13, 8, false);
        draft.expect(8, 1, 2, 3, 4, 5, 6, 7, 8);
        draft.in(10).expect(9, 1, 2, 3, 4, 5, 6, 7, 8, 10);
        draft.out(5).expect(8, 1, 2, 3, 4, 6, 7, 8, 10);
        draft.in(5).expect(9, 1, 2, 3, 4, 5, 6, 7, 8, 10);
    }

    @Test public void onePlayerCanSitOutABracketForEveryone()
    {
        new Draft(13, 13, true).out(12).expect(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 13);
    }

    @Test public void newSpotsGoToWhoeverOptedOutLast()
    {
        Draft draft = new Draft(7, 5, false).out(2);
        draft.expect(4, 1, 3, 4, 5);
        draft.spots(5).expect(5, 1, 3, 4, 5, 6);
        draft.spots(6).expect(6, 1, 3, 4, 5, 6, 7);
        draft.spots(7).expect(7, 1, 2, 3, 4, 5, 6, 7);
    }

    @Test public void anOptOutIsForgottenOnceThePlayerIsBack()
    {
        Draft draft = new Draft(13, 13, false).out(5).spots(13).spots(12);
        draft.expect(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        draft.spots(4).spots(5).expect(5, 1, 2, 3, 4, 5);
    }

    @Test public void anOptInIsNotRemembered()
    {
        new Draft(13, 8, false).in(10).spots(8).spots(9).expect(9, 1, 2, 3, 4, 5, 6, 7, 8, 9);
    }

    @Test public void theSmallestBracketKeepsItsSize()
    {
        Draft draft = new Draft(5, 2, false).out(1);
        draft.expect(2, 2, 3);
        draft.in(1).expect(3, 1, 2, 3);
        draft.spots(2).expect(2, 1, 2);
        draft.out(2).out(1).out(4).expect(2, 3, 5);
        assertFalse("No one is left to move up", draft.canOptOut(3));
        assertThrows(IllegalStateException.class, () -> draft.out(3));
    }

    @Test public void aThirdPlaceGameKeepsFourPlayers()
    {
        Draft draft = new Draft(6, 5, true);
        draft.out(5).expect(4, 1, 2, 3, 4);
        for(int place = 1; place <= 4; place++) assertFalse(draft.canOptOut(place));
        draft.in(6).out(1).expect(4, 2, 3, 4, 6);
        draft.lineup.setThirdPlaceGame(false);
        draft.out(2).expect(3, 3, 4, 6);
        assertFalse("Three spots have no such game", draft.lineup.hasThirdPlaceGame());
    }

    @Test public void withTwoSpotsTheNextPlayersPlayForThird()
    {
        Draft draft = new Draft(5, 2, true);
        draft.expect(2, 1, 2, 3, 4);
        draft.out(3).expect(2, 1, 2, 4, 5);
        assertFalse("Only four are left", draft.canOptOut(1));
        draft.in(3).expect(5, 1, 2, 3, 4, 5);
        assertTrue(draft.lineup.hasThirdPlaceGame());
        draft.spots(2).expect(2, 1, 2, 3, 4);
        draft.out(1).expect(2, 2, 3, 4, 5);
        assertFalse(new Draft(4, 2, true).canOptOut(4));
    }

    @Test public void addingAThirdPlaceGameBringsPlayersBack()
    {
        Draft draft = new Draft(5, 2, false).out(1).in(4).out(4);
        draft.expect(2, 2, 3);
        draft.lineup.setThirdPlaceGame(true);
        draft.expect(2, 2, 3, 1, 5);
        assertTrue("They are no longer out", draft.canOptOut(1) == draft.canOptOut(5));
    }

    @Test public void joiningNeedsABracket()
    {
        Draft draft = new Draft(4, 0, true);
        draft.expect(0);
        assertFalse(draft.canOptIn(1));
        assertFalse(draft.canOptOut(1));
        draft.spots(2).expect(2, 1, 2);
        assertFalse(draft.canOptIn(1));
        for(int spots : new int[] {-1, 1, 5}) assertThrows(IllegalArgumentException.class, () -> draft.spots(spots));
    }

    @Test public void aCopyIsSeparate()
    {
        Draft draft = new Draft(6, 4, false).out(1);
        PlayoffLineup copy = draft.lineup.copy();
        assertEquals(draft.lineup.getSeeds(), copy.getSeeds());
        copy.optIn(draft.standings.getFirst());
        draft.expect(3, 2, 3, 4);
        // The copy made earlier also knew who had opted out.
        PlayoffLineup another = draft.lineup.copy();
        another.setSpots(5);
        assertFalse(another.isPlaying(draft.standings.getFirst()));
    }

    @Test public void anyMixOfChoicesLeavesAPlayableBracket()
    {
        Random random = new Random(1);
        for(int trial = 0; trial < 3000; trial++)
        {
            int size = 2 + random.nextInt(15);
            Draft draft = new Draft(size, 0, false);
            PlayoffLineup lineup = draft.lineup;
            for(int step = 0; step < 40; step++)
            {
                Player player = draft.standings.get(random.nextInt(size));
                int spotsBefore = lineup.getSpots();
                switch(random.nextInt(4))
                {
                    case 0 -> {
                        int spots = random.nextInt(size);
                        lineup.setSpots(spots == 0 ? 0 : spots + 1);
                    }
                    case 1 -> lineup.setThirdPlaceGame(random.nextBoolean());
                    case 2 -> {
                        if(!lineup.canOptIn(player)) break;
                        boolean grows = spotsBefore == 2 && lineup.hasThirdPlaceGame();
                        lineup.optIn(player);
                        assertTrue(lineup.isPlaying(player));
                        assertEquals(grows ? 5 : spotsBefore + 1, lineup.getSpots());
                    }
                    default -> {
                        if(!lineup.canOptOut(player)) break;
                        lineup.optOut(player);
                        assertFalse(lineup.isPlaying(player));
                        assertEquals(Math.max(2, spotsBefore - 1), lineup.getSpots());
                    }
                }
                check(draft);
            }
        }
    }

    /** Checks the lineup against the bracket it makes. */
    private static void check(Draft draft)
    {
        PlayoffLineup lineup = draft.lineup;
        int spots = lineup.getSpots();
        assertTrue(spots == 0 || (spots >= 2 && spots <= draft.standings.size()));
        List<Player> seeds = lineup.getSeeds();
        assertEquals("Everyone is seeded once", draft.standings.size(), seeds.stream().distinct().count());
        assertEquals(draft.standings.size(), seeds.size());
        if(lineup.hasThirdPlaceGame()) assertTrue(draft.playing().size() >= 4);
        assertEquals(draft.playing().subList(0, spots).stream().sorted().toList(), draft.playing().subList(0, spots));

        Schedule schedule = new Schedule();
        schedule.setPlayoffs(spots, lineup.hasThirdPlaceGame());
        assertEquals(spots, schedule.getPlayoffPlayerCount());
        assertEquals(lineup.hasThirdPlaceGame(), schedule.getThirdPlaceGame() != null);
        schedule.startPlayoffs(seeds);
        for(Player player : draft.standings)
            assertEquals(lineup.isPlaying(player), schedule.hasRemainingPlayoffGame(player));
        assertEquals(lineup.getSeeds(), Stream.concat(seeds.stream().filter(lineup::isPlaying),
            draft.standings.stream().filter(player -> !lineup.isPlaying(player))).toList());
    }
}
