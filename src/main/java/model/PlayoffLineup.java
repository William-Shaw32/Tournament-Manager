package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Who plays in the playoffs, chosen once the round robin is over. It starts as the top of the standings, and
 * then players can opt in or out while the number of playoff spots follows along.
 *
 * <p>The only thing remembered about a player who is out is whether they opted out, so that adding spots turns
 * to them last. That is forgotten as soon as they are back in, however they got there. A lineup is a draft:
 * nothing happens to the tournament until it is applied.
 */
public final class PlayoffLineup
{
    /** The fewest players who have to be playing when there is a third place game. */
    private static final int THIRD_PLACE_PLAYERS = 4;

    /** Everyone in the tournament, best first. */
    private final List<Player> standings;
    /** The players who can still win, each of whom has a playoff spot. */
    private final Set<Player> contenders = identitySet();
    private final Set<Player> optedOut = identitySet();
    private boolean thirdPlaceGame;

    /**
     * Fills the playoff spots from the top of the standings
     * @param standings Everyone in the tournament, best first
     * @param spots How many players can win, or 0 for no playoffs
     * @param thirdPlaceGame Whether there is a third place game
     */
    public PlayoffLineup(List<Player> standings, int spots, boolean thirdPlaceGame)
    {
        this.standings = List.copyOf(standings);
        setSpots(spots);
        setThirdPlaceGame(thirdPlaceGame);
    }

    /** A separate lineup with the same choices. */
    public PlayoffLineup copy()
    {
        PlayoffLineup copy = new PlayoffLineup(standings, 0, false);
        copy.contenders.addAll(contenders);
        copy.optedOut.addAll(optedOut);
        copy.thirdPlaceGame = thirdPlaceGame;
        return copy;
    }

    /** How many players can win, or 0 for no playoffs. */
    public int getSpots() { return contenders.size(); }

    /** Whether there is a third place game. */
    public boolean hasThirdPlaceGame() { return thirdPlaceGame; }

    /** Whether a player has a playoff game to play, including one for third place. */
    public boolean isPlaying(Player player)
    {
        return contenders.contains(player) || getThirdPlacePair().contains(player);
    }

    /**
     * Changes the number of playoff spots. New ones go to the best players who missed the cut, and then to the
     * best who opted out. Fewer leave out the lowest players who were in. A third place game is dropped if the
     * new number has no room for one.
     * @param spots How many players can win, or 0 for no playoffs
     */
    public void setSpots(int spots)
    {
        if(spots < 0 || spots == 1 || spots > standings.size())
            throw new IllegalArgumentException("The playoffs cannot have " + spots + " spots");
        while(contenders.size() < spots) addNext();
        while(contenders.size() > spots) contenders.remove(standings.reversed().stream()
            .filter(contenders::contains).findFirst().orElseThrow());
        setThirdPlaceGame(thirdPlaceGame);
    }

    /**
     * Chooses whether there is a third place game, if this number of spots has room for one. It brings back
     * players who opted out when there is no one else to play in it.
     */
    public void setThirdPlaceGame(boolean chosen)
    {
        thirdPlaceGame = chosen && Schedule.offersThirdPlaceGame(getSpots(), standings.size());
        if(!thirdPlaceGame || getSpots() != 2) return;
        while(standings.stream().filter(this::missedCut).count() < 2)
            optedOut.remove(standings.stream().filter(optedOut::contains).findFirst().orElseThrow());
    }

    /** Whether a player can opt in, which needs a bracket to join. */
    public boolean canOptIn(Player player)
    {
        return getSpots() > 0 && standings.contains(player) && !isPlaying(player);
    }

    /**
     * Gives a player a playoff spot of their own. When only four are playing for the top two places and third,
     * they all join the same bracket, since three spots have no third place game.
     */
    public void optIn(Player player)
    {
        if(!canOptIn(player)) throw new IllegalStateException("The player cannot opt in");
        contenders.addAll(getThirdPlacePair());
        contenders.add(player);
        optedOut.remove(player);
    }

    /** Whether a player can opt out, leaving enough players for the bracket and any third place game. */
    public boolean canOptOut(Player player)
    {
        if(!isPlaying(player)) return false;
        int needed = hasThirdPlaceGame() ? THIRD_PLACE_PLAYERS : 2;
        // The smallest bracket keeps its size, so someone else has to be free to move up.
        int available = getSpots() == 2 ? standings.size() - optedOut.size() : getSpots();
        return available > needed;
    }

    /**
     * Takes a player out of the playoffs, along with their spot. A bracket of two cannot get any smaller, so
     * there the best player who missed the cut moves up.
     */
    public void optOut(Player player)
    {
        if(!canOptOut(player)) throw new IllegalStateException("The player cannot opt out");
        boolean movesUp = getSpots() == 2 && contenders.contains(player);
        contenders.remove(player);
        optedOut.add(player);
        if(movesUp) addNext();
    }

    /**
     * Everyone in seed order: the players who can win, then any who play only for third place, and then the
     * rest. Each group is in standings order.
     */
    public List<Player> getSeeds()
    {
        List<Player> seeds = new ArrayList<>(standings.stream().filter(contenders::contains).toList());
        seeds.addAll(getThirdPlacePair());
        for(Player player : standings) if(!isPlaying(player)) seeds.add(player);
        return seeds;
    }

    /** The best two players outside the final, when they are the ones who play for third place. */
    private List<Player> getThirdPlacePair()
    {
        if(getSpots() != 2 || !thirdPlaceGame) return List.of();
        return standings.stream().filter(this::missedCut).limit(2).toList();
    }

    /** Gives a spot to the best player who missed the cut, or else to the best who opted out. */
    private void addNext()
    {
        Player next = standings.stream().filter(this::missedCut).findFirst()
            .or(() -> standings.stream().filter(optedOut::contains).findFirst()).orElseThrow();
        contenders.add(next);
        optedOut.remove(next);
    }

    /** Whether a player is without a spot, but not because they opted out. */
    private boolean missedCut(Player player) { return !contenders.contains(player) && !optedOut.contains(player); }

    /** Two players with the same name are still different players. */
    private static Set<Player> identitySet() { return Collections.newSetFromMap(new IdentityHashMap<>()); }
}
