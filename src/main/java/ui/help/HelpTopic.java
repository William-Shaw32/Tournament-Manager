package ui.help;

import java.util.List;
import ui.style.MusicianSprite;

/** Help pages and the musicians paired with their external shortcuts. */
public enum HelpTopic
{
    ROUND_ROBIN("Round Robin", MusicianSprite.SAX, true,
        "Round robin play pairs players into games and builds the standings as results come in. "
        + "**Every player plays the same number of games.** It can run on its own as a full tournament, "
        + "or decide who qualifies for the playoffs. Setting Games Each to 0 skips round robin play and goes "
        + "straight to the playoffs.",
        List.of(new Section("Games Each",
            "Games Each sets how many games every player plays in round robin play. The schedule only "
            + "repeats a matchup once every pair of players has met. **When Games Each is set to one fewer "
            + "than the number of players, the schedule creates a full round robin where everyone plays "
            + "everyone exactly once.** This is the default. Set it lower and some players won't meet. Set it higher and some "
            + "matchups repeat. For example, in a tournament with 5 players, setting Games Each to 4 would "
            + "create a full round robin where everyone plays everyone."),
            new Section("Round Robin Rounds",
                "**A round is a stretch of play in which no matchup repeats.** It can be anything from a single "
                + "game up until a full round robin where everyone plays everyone exactly once. The schedule "
                + "spills over into a new round at the point where matchups would have to repeat for everyone "
                + "to reach the required number of Games Each. With a few players, that happens after only a "
                + "handful of games. With many players, a round can grow very large without ever spilling over."
                + "\n\n**Round robin rounds have no fixed length. Their length depends on the number of players "
                + "in the tournament.**"
                + "\n\nUnplayed games can be reordered within their round by dragging them in the schedule. "
                + "Games can't be created by hand, but regenerating the schedule before the tournament starts "
                + "gives a different set of matchups."),
            new Section("The Parity Rule",
                "**If the number of players in the tournament is odd, then the number of Games Each needs to "
                + "be even.** In other words, the number of players and the number of Games Each cannot both "
                + "be odd. This is a fundamental mathematical rule that is required for everyone to play the "
                + "same number of games. Every game takes up two players' spots, so the total number of spots "
                + "has to be even."
                + "\n\nThe total number of games can be calculated from the following formula, where *p* is "
                + "the number of players, *g* is the number of Games Each, and *T* is the total number of "
                + "round robin games:"
                + "\n\n$T = pg / 2$"
                + "\n\nIf *p* and *g* are both odd, then *pg* is odd and *T* is not a whole number, so no "
                + "schedule exists. For example, with 5 players and 3 Games Each, the total comes out to 7.5 games, "
                + "and half a game can't be played."),
            new Section("Standings and Ratio",
                "**Standings in round robin play are decided first by number of wins.** There are no ties, so "
                + "every game has a winner. Players with the same number of wins are ranked by their ratio, "
                + "which is the total points they've scored divided by the total points scored against them "
                + "across all games."
                + "\n\n**A higher ratio doesn't guarantee a higher standing. It only breaks ties between "
                + "players with the same number of wins.**"),
            new Section("Changing Games Each",
                "Games Each can still be changed during round robin play by pressing schedule Modify, then the "
                + "Games Each spinner. **When the change is confirmed, the schedule is regenerated from the current "
                + "game onwards.** Games already played are preserved, and every game still to be played is "
                + "regenerated to fit the new Games Each. The current game is treated as an unfinished game, which is "
                + "subject to regeneration, so finish the game or set both scores back to 0 first."
                + "\n\n**Once the tournament has started, Games Each can't be stepped freely with the spinner.** "
                + "Which values are possible depends on exactly which games have been played so far, so each value "
                + "has to be checked individually. Instead, clicking the spinner opens the "
                + "[Fewer, Same, More](Roster Changes#Fewer, Same, More) choice."
                + "\n\n**Choosing Same is not the same as cancelling.** Games Each stays the same, but the schedule "
                + "is still regenerated from the current game onwards, giving a fresh set of upcoming matchups. To "
                + "leave the schedule as it is, cancel instead."))),
    PLAYOFFS("Playoffs", MusicianSprite.KEYTAR, true,
        "Playoffs mode is a single elimination bracket that decides a champion. The top players in the round "
        + "robin standings advance into it, and **a single loss knocks a player out.** Winners move on round "
        + "by round until the last two players meet in the final. Once playoffs start, the stats in the players "
        + "table are frozen, so playoff results don't change anyone's wins or ratio. Setting Playoff Spots to 0 "
        + "skips playoffs "
        + "mode, so the round robin standings decide the final placings.",
        List.of(new Section("Playoff Spots",
            "Playoff Spots sets how many players can still win the tournament once the round robin ends. The "
            + "top players in the standings fill the spots, so with 4 spots, the top 4 players advance into the "
            + "bracket and no one else can win. With 2 spots, the top 2 go straight to the final. **It can be set anywhere from 2 up to the number of players in the tournament**, or "
            + "to 0 for no playoffs. A bracket needs at least two players, so it skips 1. Setting it to the "
            + "number of players sends everyone into playoffs mode."
            + "\n\nPlayoff Spots and the 3rd Place Game can still be changed during round robin play by pressing "
            + "Modify, changing the settings, then pressing Confirm. Once playoffs start, they're locked. If the "
            + "round robin finishes with no playoffs, they can still be added until Award Victors is pressed."),
            new Section("Opting In and Out",
                "**Once the round robin is over, each player can opt in or out of the playoffs** with the tag beside "
                + "their row in the players table. Playoff Spots goes up by one when someone opts in and down by one "
                + "when someone opts out. No one is eliminated until Start Playoffs is pressed, so any choice can be "
                + "changed until then."
                + "\n\nWith 2 Playoff Spots, the bracket can't get any smaller, so the next player in the standings "
                + "moves up instead. Raising Playoff Spots adds the players who missed the cut first, then anyone who "
                + "opted out. The tags don't appear with 0 Playoff Spots, or when Games Each is 0."),
            new Section("Seeding",
                "When round robin play ends, each player in a playoff spot is given a seed in the order of the "
                + "standings, so the top player is seed 1. If someone opts out, everyone below them moves up a seed. "
                + "**The bracket pairs high seeds against low seeds**, with "
                + "seed 1 matched against the lowest seed, seed 2 against the second lowest, and so on. Top seeds "
                + "are kept apart, so seeds 1 and 2 can only meet in the final."
                + "\n\nWith Games Each set to 0, there are no standings to seed from. When the tournament starts, "
                + "you're asked whether to shuffle the seeds randomly or keep the players in their current "
                + "order."),
            new Section("Byes",
                "A bracket is only complete when the number of Playoff Spots is a power of 2, such as 2, 4, 8, 16, "
                + "etc. For any other number, the bracket is built partially for the next power of 2 up, and the "
                + "extra spots are left empty. **Top seeds matched against an empty spot get a bye, moving straight "
                + "into the next round without playing.** The resulting bracket looks the same as if the lowest "
                + "seeds had forfeited their first-round games. For example, with 6 Playoff Spots, a bracket for 8 "
                + "is built partially, so seeds 1 and 2 get byes while seeds 3 to 6 play the first round."),
            new Section("3rd Place Game",
                "The 3rd Place Game is an extra match for third, played in the final round alongside the "
                + "championship. Who plays in it depends on Playoff Spots:"
                + "\n- **4 or more:** the two players knocked out in the semifinals. Without the game, no one is "
                + "awarded third place."
                + "\n- **2:** the players who finished 3rd and 4th in the round robin, or seeds 3 and 4 when Games "
                + "Each is 0. There are no semifinals, and neither of them can win the tournament. The option needs "
                + "at least 4 players. Without the game, the best player outside the final is awarded third place, "
                + "even if they opted out."
                + "\n- **3:** no game is needed, since the player knocked out in the semifinal is awarded third "
                + "place."
                + "\n\nWith the game, at least 4 players have to stay in, so no one can opt out past that."),
            new Section("Playoff Rounds",
                "**A playoff round corresponds to one column of the playoff bracket.** Playoff rounds share some "
                + "basic properties with round robin rounds, such as no repeated matchups within a round and the "
                + "ability to reorder unplayed games by dragging them in the schedule. A round can be reordered "
                + "once all of its players are decided. Each player still in the bracket plays at most once per "
                + "round, and the winners move on to the next column. Unlike a round robin round, a "
                + "playoff round's length is fixed by the bracket: each round has half as many games as the one "
                + "before, down to the final."))),
    ROSTER_CHANGES("Roster Changes", MusicianSprite.SINGER, false,
        "Players can be added or removed during round robin play. This is because there are enough possible ways to "
        + "reconfigure the schedule to accommodate the change. **Once playoffs start, the roster is locked.** "
        + "Changing the roster would leave the bracket's shape broken. However, removing a player during the "
        + "playoffs can be as simple as having them forfeit their game.",
        List.of(new Section("Regenerating the Schedule",
            "**Whenever the roster changes, the schedule is regenerated from the current game onwards.** When a new player joins partway "
            + "through, everyone else already has enough games planned to reach Games Each. If those games were "
            + "kept, the newcomer would have no one to play. Removing a player causes the opposite problem: the "
            + "players they were due to play would fall short of Games Each, so new games have to be found for "
            + "them."),
            new Section("What's Guaranteed",
                "**Guaranteed:**"
                + "\n- Every player still plays an equal number of Games Each."
                + "\n- Games already played between two players still in the roster are preserved."
                + "\n- No matchup repeats within a round."
                + "\n- More Games Each is always available."
                + "\n\n**Not guaranteed:**"
                + "\n- Scheduled games remain in the schedule."
                + "\n- The number of Games Each stays the same."
                + "\n- The total number of games stays the same."
                + "\n- Wins and points scored against a removed player still count."
                + "\n- Completed rounds remain complete."
                + "\n- Fewer Games Each is always available."),
            new Section("Changing Games Each",
                "There are a couple of reasons you might want or need to change Games Each when making a roster "
                + "change. **The first is that the change can make the current Games Each impossible.** The most "
                + "common cause is the [Parity Rule](Round Robin#The Parity Rule). Adding or removing a player can "
                + "make the roster odd, which is an issue if Games Each is already odd."
                + "\n\nThe second is that even when the current Games Each still works, keeping it changes the "
                + "total number of games, since a different number of players playing the same number of Games "
                + "Each means a different number of total games. If you're aiming for a tournament of a certain "
                + "length, Fewer or More may get you closer to it."),
            new Section("Fewer, Same, More",
                "Which values of Games Each are possible depends on exactly which games have been played so far, "
                + "so each value has to be checked individually. That's why every change to Games Each during a "
                + "tournament offers a choice of Fewer, Same and More, which does the checking for you. Fewer and "
                + "More offer the nearest Games Each below and above the current one that still works, and Same "
                + "keeps the current Games Each. **More is always available, but Fewer is not guaranteed to be.** "
                + "Same is always available when only Games Each is changing, and after some roster changes, but "
                + "a roster change can also rule it out."),
            new Section("Removing a Player",
                "**Games a removed player has already played are kept as history, but no longer count.** They stay "
                + "in their original rounds, faded and struck through in the schedule, and they're taken out of "
                + "everyone's wins, points and ratio. Since those games no longer count toward Games Each either, "
                + "the players who played them are given new games to make up the difference. If fewer players "
                + "remain than there are Playoff Spots, the spots are reduced to fit."),
            new Section("When Changes Are Blocked",
                "**Players can't be added or removed while the current game has a score entered.** The current game "
                + "is treated as an unfinished game, which is subject to regeneration, so finish the game or set "
                + "both scores back to 0 first. Changes are also paused while schedule Modify is open, until the "
                + "changes there are confirmed. Removing a player needs at least three players in the tournament, "
                + "since a tournament can't run with fewer than two. In a tournament with no playoffs, the roster "
                + "stays open after the last game until Award Victors is pressed, which ends the tournament."))),
    SCORING("Scoring", MusicianSprite.DRUMS, false,
        "Each game is generally played to a fixed Score To Win. Scores are entered with the two spinners, and End "
        + "Game records the result. **Games cannot end in a tie.**",
        List.of(new Section("Ending a Game",
            "**End Game becomes available once one player is ahead of the other and at least one of them has "
            + "reached the Score To Win.** Without a Score To Win, it's available for any score that isn't a tie. "
            + "Pressing it ends the game, records the scores, updates the standings and starts the next game. "
            + "**Ending a game cannot be undone**, so check the scores before pressing it."),
            new Section("Score To Win",
                "**The Score To Win is optional.** Leaving it empty lets players decide when a game is over. That "
                + "suits timed games, a set number of rallies, or games played to varying scores without changing "
                + "the Score To Win between every game. It can be changed at any point during the tournament, and the new "
                + "value applies from the current moment onwards. Games already played keep their results, and "
                + "every game counts toward the ratio, whatever score it was played to."),
            new Section("Win By 2 Rule",
                "In many games it's common to require the winner to be ahead by 2, so a game tied at 10–10 carries "
                + "on until someone leads by two, such as 12–10. The Win By 2 Rule isn't enforced, **but there's no "
                + "need to raise the Score To Win every time the score climbs past it during a game.** No one needs "
                + "to finish exactly on the Score To Win. The only rule is that the winner is at or above it, so a "
                + "game played to 11 can end at 14–12 with the Score To Win still set to 11."),
            new Section("Entering Scores Quickly",
                "Holding a spinner's up arrow, or the Up key, counts up quickly. **When counting up from below the "
                + "Score To Win, it stops at the Score To Win**, so the winner's score can be entered with a single "
                + "hold. Holding again continues past it for extended games. With no Score To Win set, holding "
                + "simply keeps counting.")));

    final String title;
    final MusicianSprite guide;
    final boolean mirrorGuide;
    final String intro;
    final List<Section> sections;

    HelpTopic(String title, MusicianSprite guide, boolean mirrorGuide, String intro, List<Section> sections)
    {
        this.title = title;
        this.guide = guide;
        this.mirrorGuide = mirrorGuide;
        this.intro = intro;
        this.sections = sections;
    }

    /**
     * A subheading and the text beneath it on a topic's page. A blank line starts a new paragraph,
     * and text between double asterisks is bold.
     */
    record Section(String heading, String text) { }
}
