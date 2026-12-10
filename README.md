# FuelStop

Names: David Kohorn
Working Individually

## How FuelStop Fits Ubicomp

FuelStop is built to simplify the fuel searching process for drives. Instead of typing a search, choosing a radius and scrolling a list, the app understands where users are and their heading to automatically recommend feasible stations. The app allows users to immediately and quickly find a station, with options to filter their searches and favorite stations for future reference. Other than observing the map and station information, the app does not have much other interaction required during the drive. The app tracks location in the background so stations pop up quickly when needed, but has an automatic turn off if you forget to close the app or have already made your stop.

## Sensor Usage

FuelStop uses the GPS, Accelerometer, Gyroscope and Magnetometer hardware sensors. It also uses a direction virtual sensor, calculated based on the hardware sensors. The `HeadingEstimator` class combines these sensors for usage in the app. This is what creates a search circle in front of the driver adjusted with the following conditions:

- When driving straight, use the GPS bearing and 20% compass for smoothing
- When turning, the compass gets 70% weight so the search zone swings with the car and does not lag with the GPS
- When driving slowly or stopped, use just the compass
- When missing fresh readings, keep the latest heading for 2 minutes then wait for new one
- To account for the orientation of the phone (flat/upright or landscape/portrait), the `OrientationMath` class adjusts the angle for what is considered "straight"
- To filter out stations that are falling behind the driver, `RoutePredictor.isAhead` creates a cone on your direction to save only stations within

## Where each sensor is used

| Sensor | Type | File / class | How it helps |
|---|---|---|---|
| GPS | Hardware | `model/location/PlayServicesLocationRepository.kt` (`PlayServicesLocationRepository`) | Gives the driver's position, speed and bearing. Updates about every 3 seconds and only after moving at least 10 m. Position places the search zone. Bearing is the most trustworthy heading while moving. Speed decides whether that bearing can be trusted. |
| Gyroscope (`TYPE_GYROSCOPE`) | Hardware | `model/sensors/SensorTurnRepository.kt` (`SensorTurnRepository`), `model/sensors/TurnDetector.kt` (`TurnDetector`) | Measures how fast the car is turning around the vertical axis. `TurnDetector` turns that rate into a steady "turning / not turning" signal, which tells `HeadingEstimator` to trust the compass more during a turn. |
| Accelerometer (`TYPE_GRAVITY`/`TYPE_ACCELEROMETER`) | Hardware | `model/sensors/SensorTurnRepository.kt` | Gives the direction of "up" in the phone's own axes. The gyroscope rate is projected onto it, so turns are measured correctly however the phone is mounted. |
| Rotation vector (`TYPE_ROTATION_VECTOR`: magnetometer + accelerometer + gyroscope) | Virtual | `model/sensors/SensorOrientationRepository.kt` (`SensorOrientationRepository`), with the math in `model/sensors/OrientationMath.kt` (`OrientationMath`) | Gives the compass heading, converted from magnetic to true north with `GeomagneticField`. `OrientationMath` uses the top of the phone when it lies flat and the back of the phone when it's upright in a mount. The compass reacts instantly, so it carries the heading through turns and when the car is stopped. |
| Direction of travel | Virtual | `model/location/HeadingEstimator.kt` (`HeadingEstimator`), run by `model/location/HeadingTracker.kt` (`HeadingTracker`) | Combines the GPS bearing, the compass and the turn signal into one smoothed heading. It also reports which source the heading came from (`GPS`, `COMPASS`, `FUSED` or `HELD`). `HeadingTracker` runs the sensors and publishes the result to the map screen and the background service. `RoutePredictor` uses it to place the search zone and filter stations. |

## Background task

The background task exists in `model/service/HeadingService.kt` (`HeadingService`), a ForegroundService of type `location`. It uses:
- `model/service/MovementIdleMonitor.kt` (`MovementIdleMonitor`) to decide when the driver has stopped moving
- `util/TrackingNotification.kt` for its notifications
- `MainActivity.kt` (`startBackgroundTracking()`) to start it

When the app is closed, it keeps the shared `HeadingTracker` running GPS, compass and gyroscope. When you come back to the app, your position and heading are already known and stations load right away, instead of waiting for a new heading. Additionally, Once the app has been in the background for 1 minute without you moving at least 100m, the service stops itself. It then sends a notification to the user, so they are alerted that station searching may slow down (this also exists as a toggleable setting). If the app has been started, is not active on screen, and the user is not moving, within a minute the notification should deliver.

## Persistence

| What | Stored with | Where | Contents |
|---|---|---|---|
| Saved Station History | Room (database `fuelstop.db`, table `saved_stations`) | `model/local/AppDatabase.kt`, `SavedStationEntity.kt`, `SavedStationDao.kt`, `SavedStationsRepository.kt` | Each station you save with its associated information. These stations show in the Saved tab and as yellow markers on the map whenever they appear in your search zone. |
| Settings | DataStore (Preferences, file `settings`) | `model/settings/SettingsRepository.kt` | Dark theme toggle, EV or gas mode toggle, look-ahead distance, zone radius, background tracking on/off |

## Run Instructions and APIs

API keys:
- `MAPS_API_KEY` for Google mapping services and querying regular station information
- `STATIONS_API_KEY` for querying EV station information from developer.nlr.gov

Instructions:
1. Connect device to computer and run build from AndroidStudio.
2. On the device, allow location and notification permissions. If notifications are not enabled, it will not block anything from running.
3. Have the phone relitively stable in a moving vehicle. There is a minumum speed threshold to trigger functionality so it will not work if walking. 

Behavior Triggering:

| To see | Do this |
|---|---|
| The smart updating search zone | Move in any direction or turn the device. Adjust the zone size and distance with the sliders in settings menu. |
| Station updates | Move at least 0.3 mi or turn more than about 24° (different amounts required for different zone distances/sizes. These values are for the default options). |
| EV mode | Toggle the EV or Gas indicator in the settings menu. The marker color on the map should change to green. |
| Saved stations | Click a marker on the map, click more info, then click save. The marker will now show yellow when within the search zone. |
| See marker information | Tap more info after selecting a marker on the map screen. The screen also has a button to open a map app to route to the station. |
| Background tracking and the idle notification | Background tracking is on by default. Will turn off if not moving for 1 minute or via the toggle in settings. |

## Testing and limitations

Real world tested scenarios with the physical device:
| # | What you did | What was expected | What happened |
|---|---|---|---|
| 1 | Driving along a bendy road with maxed out distance | Expected recommendations to be extremely out of the way, since the direction of travel would not align with the direction of the route. | The expected situation was accurate, and often times the search zone would be over an area where no stations existed, sometimes tricking me to think that the APIs stopped working. |
| 2 | With the app not currently active but still running in the background, move the phone to a different bearing and reopen the app to see what happened. Tested with the background location setting on and off seperately. | When background service is off I expected a laggy or slow move back to correct position. With the background service on I expected a quick snap to the correct location. | There was not a very noticable difference between the background service being on or off. I did not test it in different environments (where connection may be poor) so it may differ there. Both options showed both slow and quick snaps, likely dependant on how quick the background math happened or if the GPS and APIs happeneing to move very quickly. | 
| 3 | Driving on a highway where the road does not turn quickly and with default search zone settings | Expected there to be a high number of stations that were perfectly on route. | The predicted scenario was accurate. Even with a more drastic bend in the highway, the search zone still covered stations that were within the route. |

### Thresholds and Rules

| Rule | Value | Where | Why this value |
|---|---|---|---|
| Trust GPS bearing | Speed ≥ 2 m/s | `HeadingEstimator.MIN_GPS_SPEED_MPS` | Below walking-jog speed, GPS bearing jumps around randomly |
| Learn compass correction | Speed ≥ 4 m/s, not turning, 15% per update | `HeadingEstimator` | Only learn when GPS bearing is clearly reliable. The slow rate keeps one bad reading from spoiling it. |
| Compass weight | 20% straight, 70% turning (40% before the correction is learned) | `HeadingEstimator` | GPS is best on straight roads but lags in turns, while the compass is instant but can be off by a constant amount |
| Heading smoothing | 1 s straight, 0.25 s turning | `HeadingEstimator` | Steady on the highway, but follows a corner quickly |
| Readings count as stale after | GPS 6 s, compass 2 s, turn 1 s. Last heading kept for 2 min. | `HeadingEstimator` | GPS arrives about every 3 s; the sensors arrive many times a second |
| Turning | Starts above 8°/s for 250 ms, ends below 4°/s for 500 ms | `TurnDetector` | Two thresholds and minimum durations stop flickering. Potholes and jolts are too short to count, and gentle highway curves stay below 8°/s. |
| Phone counts as flat | Tilted less than about 45° | `OrientationMath.FLAT_THRESHOLD` | Halfway between lying flat and standing upright in a mount |
| Recommendation zone | Default 2.5 mi ahead, 2 mi radius (adjustable 0.5–10 mi and 1–5 mi) | `SettingsRepository`, `RoutePredictor` | A few minutes of driving ahead at road speeds. The user can tune it. |
| "Ahead" cone | Zone width seen from the driver + 15°, kept between 30° and 75° each side (about 68° at the defaults). Stations within 100 m are always kept. | `RoutePredictor` | Tracks the zone size, with slack for heading error and curving roads, and never includes anything behind the driver |
| Search again when | Moved ≥ max(200 m, 15% of radius), about 480 m by default, **or** turned enough to shift the zone by half a radius (10°–30°, about 24° by default). At most every 4 s. | `RoutePredictor`, `MapViewModel.MIN_SEARCH_INTERVAL_MS` | Searches only when the zone has meaningfully changed, to keep API cost down, while still updating within seconds of a turn |
| Background idle stop | Less than 100 m of movement in 1 minute, checked every 10 s | `MovementIdleMonitor`, `HeadingService` | 100 m is well above GPS jitter while parked. 1 minute saves battery quickly after parking. |

### Context Failure, Other Problems, and Future Adjustments

Problems:
- Jolts or off movements to the phone: If someone is holdig the phone in their hand, the car hits a bump, or some other interference turns the phone suddenly, the compass will take over and the recommendations will be unhelpful.
- Stations not on the route: The smart system uses a straight line projection, which may not be accurate when the road has a bend. The purpose of the zone adjustment features in settings is partially to combat this, but ideally the prediction can be used on its own. A user may have to manually turn the phone to line up the prediction with the route when inside of a turn.
- Incorrect filtering: There are multiple features to help with smoothing that can filter out stations that should have been recommended. When the road curves, the filtering cone can misalign momentarilly.
- Delayed updates: When something does not meet an adjustment threshold, there is a few seconds of delay before getting the updated station set.
- Unreliable APIs: Both APIs rely on databases that update slowly or require reports from each station to stay up to date. There is missing information (namely fuel prices for EV stations) that is missing because of this.

Improvements:
- Predict the route along actual roads, from a navigation route or a roads API, instead of a straight-line cone. Could also calculate or learn the road currently traveled to apply another filter on the search zone to keep stations closest to the traveled road.
- Tune threshold values for more accurate station updating for each movement scenario (especially turns).
- More feaures in the background:
    - Notify when a saved station is coming up.
    - Fetch stations in addition to location
    - Update saved stations so their info does not get stale.
- Cache recent results to cut API cost and fill gaps in pricing data.
- Find more APIs to get the information that is missing (ie. EV fuel prices) or use some sraping technology to find them manually.