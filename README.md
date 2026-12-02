# turapp — backend

Spring Boot REST API for the turapp trip-tracking application. Handles users, trips, trackpoints, planned routes, trip import (GPX files and Garmin Connect), terrain-aware routing, and map overlays (national parks and nature reserves). Pairs with the React web frontend (`turapp-web/`) and the [Android frontend](https://github.com/kleiverun/turappfront).

## Tech stack

| | |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 4.1.0 |
| Security | Spring Security + JWT |
| Database | MySQL (JPA / Hibernate) |
| Build tool | Maven |
| Extra | GPX import (routes and trips), Garmin Connect import (FIT SDK), elevation from OpenTopoData, national parks & nature reserves from Miljødirektoratet |

## Project structure

```
src/main/java/com/ole/turapp/
├── controller/
│   ├── UserController.java              # POST /api/users, POST /api/users/login
│   ├── TripController.java              # CRUD + GPX import under /api/users/{userId}/trips
│   ├── TrackPointController.java        # POST /api/trackpoints, GET /api/trips/{id}/trackpoints
│   ├── RouteController.java             # Planned routes + GPX route import
│   ├── TerrainRouteController.java      # POST /api/route/terrain
│   ├── GarminController.java            # Garmin Connect activity import
│   ├── NationalParkController.java      # GET /api/national-parks
│   └── NatureReserveController.java     # GET /api/nature-reserves
├── service/
│   ├── UserService.java
│   ├── TripService.java
│   ├── TrackPointService.java
│   ├── RouteService.java
│   ├── GpxRouteParser.java              # Parses GPX <rte> elements into routes
│   ├── GpxTrackParser.java              # Parses GPX <trk> elements into one trip
│   ├── GpxTripService.java              # Saves a parsed GPX track as a trip
│   ├── GarminClient.java                # Garmin Personal API: token + activity download
│   ├── GarminService.java               # Unzips, parses and saves a Garmin activity
│   ├── FitActivityParser.java           # Parses FIT files with Garmin's FIT SDK
│   ├── TerrainRouteService.java         # Terrain-aware routing between two points
│   ├── ElevationService.java            # OpenTopoData lookups, throttled with retries
│   ├── NationalParkService.java         # Imports/serves national park polygons
│   └── NatureReserveService.java        # Imports/serves nature reserve polygons (paginated)
├── model/                               # JPA entities
├── repository/                          # Spring Data repositories
├── dto/                                 # Request/response DTOs
├── exception/                           # GlobalExceptionHandler, ApiError, domain exceptions
└── config/
    ├── SecurityConfig.java              # JWT filter chain; public: login, register, map overlays
    ├── JwtAuthFilter.java
    └── AuthUtils.java                   # Current user + ownership checks
```

## API endpoints

All endpoints except registration, login, terrain routing and the map overlays require `Authorization: Bearer <token>`. Users can only reach their own data: another user's trip, route or trackpoints answers `404`, and a `userId` in the path that isn't yours answers `403`. Errors come back as JSON with a `message` field.

### Users
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/users` | Register a user |
| `POST` | `/api/users/login` | Log in — returns JWT token |
| `GET`  | `/api/users/{userId}` | Get your own user |

### Trips
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/users/{userId}/trips` | Create a trip |
| `GET`  | `/api/users/{userId}/trips` | List trips for a user |
| `GET`  | `/api/users/{userId}/trips/{tripId}` | Get a single trip |
| `PATCH`| `/api/users/{userId}/trips/{tripId}` | Update a trip |
| `DELETE`| `/api/users/{userId}/trips/{tripId}` | Delete a trip |
| `POST` | `/api/users/{userId}/trips/{tripId}/end` | End a trip |
| `POST` | `/api/users/{userId}/trips/import` | Import a recorded GPX track as a trip (see below) |

#### GPX trip import

Send the file as `multipart/form-data` in the `file` field. All `<trkpt>` points in all `<trk>`/`<trkseg>` elements become one finished trip with its trackpoints (position, `<ele>`, `<time>`). Returns `201` with `{ pointCount, trip }`.

- **Name:** `<trk><name>`, then `<metadata><name>`, then the activity type and date, e.g. "Hiking 2026-09-19".
- **Distance** is summed per segment, so a pause between segments is not counted. **Duration** is first to last point.
- Points without `<time>` are skipped. A file with no track points or no timestamps (typically a planned route saved as a track) answers `400`; use the route import for those.
- A trip with exactly the same start time answers `409`, which also catches an activity already imported from Garmin.

### Garmin Connect
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/users/{userId}/garmin/activities/{activityId}/import` | Import a Garmin activity as a trip |

Uses Garmin's Personal API, which is tied to one Garmin account, so only the user set in `GARMIN_PERSONAL_API_USER_ID` can import (others get `403`). The original file is downloaded, the `.fit` is extracted and parsed with Garmin's FIT SDK. Importing the same activity twice answers `409`; a missing configuration answers `503`.

### Trackpoints
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/trackpoints` | Save trackpoints (batch) |
| `GET`  | `/api/trips/{tripId}/trackpoints` | Get trackpoints for a trip |

### Planned routes
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/users/{userId}/routes` | Create a route |
| `POST` | `/api/users/{userId}/routes/import` | Import `<rte>` routes from GPX (multipart `file`) |
| `GET`  | `/api/users/{userId}/routes` | List routes |
| `GET`  | `/api/users/{userId}/routes/with-points` | List routes with points |
| `GET`  | `/api/routes/{routeId}/points` | Get points for a route |
| `PATCH`| `/api/users/{userId}/routes/{routeId}` | Update a route |
| `DELETE`| `/api/users/{userId}/routes/{routeId}` | Delete a route |

### Terrain routing (public)
| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/api/route/terrain` | Route between two points using terrain elevation. Answers `503` if the elevation service is unavailable |

### Map overlays (public)
| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET`  | `/api/national-parks` | All national park polygons |
| `GET`  | `/api/national-parks/import` | Re-fetch from Miljødirektoratet |
| `GET`  | `/api/nature-reserves` | All nature reserve polygons |
| `GET`  | `/api/nature-reserves/import` | Re-fetch from Miljødirektoratet (paginated, ~2700 reserves) |

## Running locally

### Prerequisites
- JDK 25
- MySQL running on `localhost:3306`
- A database named `turapp`

### Setup

1. Create the database:
   ```sql
   CREATE DATABASE turapp;
   ```

2. Configure `src/main/resources/application.properties`:
   ```properties
   spring.datasource.url=jdbc:mysql://localhost:3306/turapp
   spring.datasource.username=root
   spring.datasource.password=your_password
   spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver

   spring.jpa.hibernate.ddl-auto=update
   spring.jpa.show-sql=true
   spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.MySQLDialect

   spring.servlet.multipart.max-file-size=25MB
   spring.servlet.multipart.max-request-size=25MB

   app.jwt.secret=your_jwt_secret

   # Optional: Garmin Connect import
   app.garmin.api-key=${GARMIN_API_KEY:}
   app.garmin.personal-api-user-id=${GARMIN_PERSONAL_API_USER_ID:}
   ```

   For Garmin import, set `GARMIN_API_KEY` (your Garmin Personal API key) and `GARMIN_PERSONAL_API_USER_ID` (the turapp user id that owns that Garmin account) as environment variables. Never commit the key.

3. Build and run:
   ```bash
   ./mvnw spring-boot:run
   ```

   The server starts on port `8080`. National parks and nature reserves are fetched from Miljødirektoratet automatically on first startup. Restart the server after pulling new code; a request to an endpoint the running server doesn't have yet answers `404`.

### Tests

```bash
./mvnw test
```

Runs unit, controller, repository and integration tests. Repository tests and `OwnershipIntegrationTest` use in-memory H2, but `TurappApplicationTests` loads the full app and needs the local MySQL database. CI (`.github/workflows/ci.yml`) runs the same with a MySQL service on pushes to `main` and on pull requests against `main`.

### Android emulator
The emulator reaches the host machine's localhost at `http://10.0.2.2:8080/`.

### Physical Android device
The device must be on the same Wi-Fi as the PC. Use the PC's LAN IP, e.g. `http://192.168.0.207:8080/`. Allow inbound TCP port 8080 in Windows Firewall.
