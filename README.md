# Tournament Manager

Tournament Manager is a tool for organizing table tennis tournaments, originally developed as a recreational project. It handles scheduling, scores, standings and playoffs, and has become a favourite part of table tennis tournaments at home with family and friends.

![Tournament Manager showing the list of players and the schedule.](docs/images/tournament-schedule.png)

![Eight players in the quarterfinals, with semifinal, final and third-place opponents still to be determined.](docs/images/playoff-bracket.png)

## Running a tournament

The organizer enters the players and chooses how many games each person will play. The tool generates a round-robin schedule, keeps track of results as games are played and updates the standings. Players who qualify advance to the playoffs.

Players can also join or leave during a tournament. The schedule can be rebuilt around the games that have already been played, without having to start the tournament over.

The interface includes animations, sound effects and a podium ceremony at the end of the tournament. Part of the purpose of the project is to make the tournament itself more fun.

## How scheduling works

The scheduling algorithm aims to give each player the same number of games while spacing them as evenly as possible, so that no one spends too long waiting or plays too many games close together.

If players join or leave during a tournament, the program determines which schedule lengths are still possible and rebuilds the remaining games while preserving the history of games already played.

## Interface design

A large part of the development of Tournament Manager was spent on the user interface. One of the design principles throughout the project was that every interaction should be accompanied by some form of animation or visual feedback, from pressing a button to updating the standings.

The intention was to make the software feel responsive and enjoyable to use, rather than simply serve as a means of keeping track of a tournament.

## How the tool is built

The tool is written in Java using JavaFX. The scheduling logic is kept separate from the interface so it can be tested independently.

The repository includes JUnit tests covering things like schedule generation, changes to the list of players and the preservation of results. For smaller tournaments, the tests compare the scheduling algorithm against an exhaustive search of possible outcomes.

## Running the tool

Requires JDK 25 or later. From the repository root on Windows:

```powershell
.\mvnw.cmd javafx:run
```

Run `.\mvnw.cmd test` to run the tests.
