# Dubai Metro: Red Line Driver

A 3D train-driving game in pure Java (Swing + Java2D, **no external libraries**).
Drive a 5-car Dubai Metro train along the Red Line on Sheikh Zayed Road, from
Max to Mall of the Emirates. You stop on the marker, keep to the timetable and
give passengers a smooth ride.

Mini project for **CS F213 Object Oriented Programming**, BITS Pilani, Dubai Campus
(2nd year, 1st semester, 2026–27).

Repository: https://github.com/yellamsettysushanth/DubaiMetro-RedLineDriver

Project report: [docs/Project_Report.pdf](docs/Project_Report.pdf)

| Team member | Student ID |
|---|---|
| Sushanth Yellamsetty | 2025A7PS0223U |
| Kenil Pareshbhai Dobariya | 2025A7PS0222U |

![Driver cab at night](screenshots/04_cab_night.png)

## Run

Needs Java 17 or newer.

```
java -jar DubaiMetro.jar
```

On a Mac you can also double-click `DubaiMetro.jar`.

Run the automated checks (physics, doors, signals, ATP, and an autopilot run of the whole line):

```
java -cp DubaiMetro.jar metro.test.SimSelfTest
```

Rebuild from source: `./build.sh` (macOS/Linux) or `build.bat` (Windows); this makes `DubaiMetro-from-source.jar`.

## How to play

1. **Menu:** choose the start and end station, time of day (Day / Sunset / Night),
   difficulty (Trainee / Driver / Expert) and whether you start on foot.
2. **On foot:** walk along the platform (W A S D, Shift to jog, drag or arrow keys
   to look) to the cab door at the front of the train and press **E**. Press **Enter** to skip.
3. **Boarding:** when the passengers have boarded, press **D** to close the doors.
   Wait for the starting signal to turn green.
4. **Drive:** use the power/brake handle. Keep under the speed limit: ATP sounds
   an alarm at +3 km/h and applies the emergency brake at +7 km/h.
5. **Stop:** brake early. Ease off in the last few metres and stop with the
   front of the train on the yellow STOP board. Then press **D** to open the doors.
6. At the last station you get a report card with a grade (S, A, B, C or D).
   Your best scores are saved.

| Key | Action |
|---|---|
| W / Up | Handle toward power (P1-P4); hold to repeat |
| S / Down | Handle toward brake (B1-B7, then EB) |
| N | Neutral (coast) |
| Space | Emergency brake |
| D | Doors open / close |
| R | Reverser (only at a standstill), to back up after an overrun |
| B | Horn |
| 1-6 (or C) | Camera: 1 Cab, 2 Chase, 3 Side, 4 Front, 5 Drone, 6 Trackside (C = next) |
| Mouse drag, Q / E, Left / Right | Turn the view (look around in the cab, orbit around the train) |
| Mouse drag, Z / X | Tilt the view down / up |
| Mouse wheel, + / - | Zoom in / out |
| 0 | Reset the camera angle |
| M | Line map |
| H | Help |
| G / V | Graphics quality / sound on-off |
| Esc / P | Pause menu (resume, restart, end run, main menu) |
| F3 | Show the frame rate |

**Scoring per station** (maximum 300):
- **Stop accuracy:** 100 points within 0.5 m of the marker.
- **Punctuality:** 100 points from 25 s early to 10 s late.
- **Ride comfort:** 100 points, reduced by harsh handle changes, emergency braking and harsh stops.

Penalties are then subtracted:

| Penalty | Points |
|---|---|
| Overspeed | -10 |
| ATP emergency brake | -50 |
| Passing a red signal | -150 |
| Closing the doors on passengers | -40 |
| Reversing | -30 |
| Skipping a station | -100 |

## Project structure

`src/` holds all 82 source files of the final game, including the renderer upgrade (`RasterTriangle`,
`Surface`, `SunShadow`, `CameraMotion`, `PassengerModel`). `verification/` has the saved test outputs.

```
src/metro/
  Main.java              entry point
  math/                  Vec3, MathUtil
  sim/                   the game rules: no graphics code, fully testable
    Route, RouteFactory, TrackGeometry, Station, SpeedZone
    Vehicle (abstract) -> Train (player), ServiceTrain (computer-driven, other track)
    MasterController, Doors, Atp, Timetable, PassengerPlan
    DriveSession         runs one journey and applies all the rules
    ScoreCard, StopRecord, Penalty, Grade, HighScores (file storage)
    TrainOperator (interface) -> AutoPilot
    SimListener (interface), Phase, Difficulty, TimeOfDay
  render/                software 3D renderer with a per-pixel depth buffer
    Camera, Poly, MeshBuilder, Renderer3D (clip, light, glass reflections, fog, multi-core bands),
    RasterTriangle (depth-buffered triangle fill), Surface (procedural textures),
    SunShadow (sun shadow height map), FrameTarget (pixels, depth, bloom), SkyRenderer, Palette
  world/                 the 3D city
    WorldObject (abstract) -> StaticMesh -> Building (abstract)
      -> GlassTower, PodiumTower, CrownTower, SteppedTower, RoundTower, ResidentialBlock,
         ChamferTower, TwistedTower (+ Rooftop details)
      -> BurjKhalifa, EmiratesTowers, TradeCentreTower, SkiMall (landmarks)
    World (viaduct, stations, road, city), TrainModel, PassengerModel, Traffic, SceneState
  app/                   window, game loop and screens
    GameApp, Screen (interface) -> MenuScreen, DriveScreen, ResultScreen
    CameraRig (6 views, adjustable angle/zoom), CameraMotion (smooth view changes), Walker, Input, Settings
  ui/                    Hud, CabDashboard (driver's desk: speed screen, stop screen, master lever,
                         door/horn/emergency buttons), LineMap, Toasts, Theme
  audio/                 SoundEngine (synthesised sound, implements SimListener)
  test/                  SimSelfTest, RenderPreview, RenderBench
```

Other folders:

```
assets/      skyline.png (distant skyline panorama, packed into the jar)
tests/       UiSmokeTest, CameraShots (headless UI tests, see "Tests" below)
tools/       prepare_skyline.py (one-off script that made assets/skyline.png from our photo)
docs/        project report + diagrams (architecture, workflow, class diagram; .dot sources + .png)
screenshots/ screenshots used in the report
```

## Diagrams

| Architecture | Station-stop workflow |
|---|---|
| ![Architecture](docs/diagrams/architecture.png) | ![Workflow](docs/diagrams/workflow.png) |

![Class diagram](docs/diagrams/classes.png)

Regenerate them with Graphviz: `dot -Tpng docs/diagrams/classes.dot -o docs/diagrams/classes.png`.

## Tests

```
# rules and physics (no window needed)
java -cp DubaiMetro.jar metro.test.SimSelfTest

# UI smoke test: plays a whole run through the real screens
javac -cp DubaiMetro.jar -d /tmp/t tests/metro/app/*.java
java  -cp DubaiMetro.jar:/tmp/t metro.app.UiSmokeTest
```

On Windows use `;` instead of `:` in the class path.

## OOP concepts used (where to find them)

| Concept | Where |
|---|---|
| Encapsulation | `Train`, `Doors`, `Atp` and `ScoreCard` keep their state private. The UI changes the train only through `DriveSession` actions (`notchUp`, `toggleDoors`...), which enforce the rules. |
| Inheritance | `Vehicle` -> `Train` / `ServiceTrain`; `WorldObject` -> `StaticMesh` -> `Building` -> 12 building types |
| Abstraction | abstract `Vehicle.update()`, `Building.shape()`, `WorldObject.render()` |
| Polymorphism | `World` draws a `List<WorldObject>` without knowing the concrete types; `GameApp` drives any `Screen`; trains are driven by any `TrainOperator` |
| Interfaces | `Screen`, `SimListener`, `TrainOperator` |
| Observer pattern | `SimListener`: the HUD (`Toasts`), the `SoundEngine` and the drive screen all react to simulation events |
| Strategy pattern | `TrainOperator`: the player or the `AutoPilot` (used for the menu demo, timetable and tests) |
| State pattern | `Screen` (menu / drive / results), `Phase`, `Doors.State`, `Atp.Status` |
| Template method | `Building.build()` calls the subclass's `shape()` |
| Factory | `RouteFactory.redLine()`, `World.makeBuilding()` |
| Enums with data and behaviour | `Difficulty`, `TimeOfDay`, `Grade.of()` |
| Exceptions | `DriveSession` rejects invalid routes; `HighScores` and `SoundEngine` recover from I/O and audio errors |
| Collections and generics | lists of stations, zones, penalties, world objects; `Properties` for scores |
| Threads / concurrency | the renderer draws frame bands in parallel on a thread pool (`ExecutorService`); the sound engine synthesises audio on its own thread (volatile fields) |
| File I/O | best scores saved to `~/.dubai-metro-redline-scores.properties` |
| Testing | `SimSelfTest` (19 checks, including an autopilot run of the whole line on every difficulty) |

## Notes

- Station order and names follow the current Red Line (Max, World Trade Centre, Emirates Towers,
  Financial Centre, Burj Khalifa / Dubai Mall, Business Bay, Garmin, Equiti, Mall of the Emirates).
  Distances, curves, speeds and train performance are simplified for gameplay.
- All 3D models are generated in code. The distant skyline panorama (`assets/skyline.png`) is
  made from our own skyline photo with `tools/prepare_skyline.py`.
- In the cab view you sit at the driver's desk: the speed screen, stop/passenger screen,
  master controller lever (moves with W/S), door OPEN/CLOSE lamps, horn, reverser key and the
  emergency stop button all react to the train. Drag the mouse to look around the cab.
- Every pixel keeps its distance from the camera in a depth buffer, so overlapping shapes never
  draw in the wrong order; details that lie on a surface (rails, road markings) use a small depth bias.
- Surfaces use procedural textures (window grids, masonry, metal, concrete, asphalt, tile),
  the sun casts shadows, bright lights bloom and an ACES-style tone curve finishes the picture.
- Rendering uses all CPU cores: each frame is split into horizontal bands drawn in parallel
  (`FrameTarget` + a thread pool in `Renderer3D`). If the frame rate is still low, press G for
  Fast graphics. The game also lowers its 3D resolution automatically on slower machines.

## Screenshots

| | |
|---|---|
| ![Menu](screenshots/01_menu.png) | ![Platform](screenshots/02_station_platform.png) |
| ![Cab by day](screenshots/03_cab_day.png) | ![Chase camera](screenshots/08_chase_day.png) |
| ![Side camera at night](screenshots/05_side_camera_night.png) | ![Trackside camera at night](screenshots/14_trackside_night.png) |
| ![Line map](screenshots/09_line_map.png) | ![Results](screenshots/10_results.png) |

## Tools used

- Java 17 (JDK), Swing and Java2D only: no game engine, no external libraries
- Graphviz for the diagrams, Python + Pillow/NumPy for the one-off skyline image script

## Download

```
git clone https://github.com/yellamsettysushanth/DubaiMetro-RedLineDriver.git
cd DubaiMetro-RedLineDriver
java -jar DubaiMetro.jar
```

Or download `DubaiMetro.jar` from this repository and double-click it.

## License

Released under the [MIT License](LICENSE).
