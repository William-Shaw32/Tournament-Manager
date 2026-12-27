package model;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Everyone's placement and elimination at one moment, to find whose standing changed after it. */
public final class StandingsSnapshot
{
    private record Standing(int placement, boolean eliminated) {}

    private final Map<Player, Standing> standings = new IdentityHashMap<>();

    public StandingsSnapshot(List<Player> players)
    {
        for(Player player : players)
            standings.put(player, new Standing(player.getPlacement(), player.isEliminated()));
    }

    /**
     * Finds who has since been placed or eliminated
     * @param players The roster in standings order
     * @return The changed players from the bottom of the standings to the top
     */
    public List<Player> changedSince(List<Player> players)
    {
        List<Player> changed = new ArrayList<>();
        for(Player player : players.reversed())
        {
            Standing before = standings.getOrDefault(player, new Standing(0, false));
            boolean placed = player.getPlacement() > 0 && player.getPlacement() != before.placement();
            boolean eliminated = player.getPlacement() == 0 && player.isEliminated() && !before.eliminated();
            if(placed || eliminated) changed.add(player);
        }
        return changed;
    }
}
