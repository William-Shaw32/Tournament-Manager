# Tournament Manager

Tournament Manager is a tool for organizing table tennis tournaments, originally developed as a recreational project. It handles scheduling, scores, standings and playoffs, and has become a favourite part of table tennis tournaments at home with family and friends.

![Tournament Manager showing the list of players and the schedule.](docs/images/tournament-schedule.png)

## Running a tournament

The organizer enters the players and chooses how many games each person will play. The tool generates a round-robin schedule, keeps track of results as games are played and updates the standings. Players who qualify advance to the playoffs.

Players can also join or leave during a tournament. The schedule can be rebuilt around the games that have already been played, without having to start the tournament over.

The interface includes animations, sound effects and a podium ceremony at the end of the tournament. Part of the purpose of the project is to make the tournament itself more fun.

## Interface design

A large part of the development of Tournament Manager was spent on the user interface. One of the design principles throughout the project was that every interaction should be accompanied by some form of animation or visual feedback, from pressing a button to updating the standings.

The intention was to make the software feel responsive and enjoyable to use, rather than simply serve as a means of keeping track of a tournament.

## How scheduling works

One of the main challenges is deciding who plays whom and in what order. Each player needs to play the same number of games, with no repeated pairings within a round. The scheduling algorithm also tries to spread out each player's games so that they spend less time waiting and do not have to play too many games in succession.

The problem becomes more complicated when someone joins or leaves after the tournament has started. Some games have already been played, which limits the ways the remaining schedule can be arranged.

The program uses a graph matching algorithm (Edmonds' blossom algorithm) to determine whether a schedule can be completed under these constraints. It then uses the result to rebuild the remaining schedule. Results from completed games are retained, although games involving a player who withdraws no longer count towards the standings.

The [scheduling documentation](BACKEND_SCHEDULING.md) explains how this works in more detail.

## How the tool is built

The tool is written in Java using JavaFX. The scheduling logic is kept separate from the interface so it can be tested independently.

The repository includes JUnit tests covering schedule generation, changes to the list of players and the preservation of results. For smaller tournaments, the tests compare the scheduling algorithm against an exhaustive search of possible outcomes.

## Running the tool

Requires JDK 25 or later. From the repository root on Windows:

```powershell
.\mvnw.cmd javafx:run
```

Run `.\mvnw.cmd test` to run the tests.
