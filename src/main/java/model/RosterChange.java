package model;

import java.util.List;

/**
 * A player joining or leaving partway through a round robin, before it is confirmed. It is only a preview:
 * the tournament stays as it was until {@link Tournament#apply} is given this change and a length.
 * @param kind Whether the player is joining or leaving
 * @param player The player joining or leaving
 * @param roster Everyone who would then be playing
 * @param schedule The schedule to rebuild from, with a departing player's games already discounted
 */
public record RosterChange(Kind kind, Player player, List<Player> roster, Schedule schedule)
{
    public enum Kind { ADDITION, REMOVAL }

    /** The lengths this roster could play while keeping every game that still counts. */
    public ScheduleFeasibility.Options lengthOptions(int gamesEach)
    {
        return new ScheduleFeasibility(roster, schedule).nearestOptions(gamesEach);
    }
}
