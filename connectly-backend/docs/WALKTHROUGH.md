## Step 1 — Project structure

Filled in the Maven project name and description and removed empty license, developer and SCM metadata. The only application configuration file was already `src/main/resources/application.yml`. Added package documentation for `config`, `common`, `auth`, `user`, `chatrequest`, `conversation`, `message`, `media` and `notification`.

These descriptions make ownership clear before features are implemented. The package declarations introduce no runtime behavior.

### Data flow

Spring Boot reads YAML at startup. The existing home page is still served as a static resource. Future requests will pass from a controller that validates input shape to a stateless service that enforces business rules. The service can use its own repository for PostgreSQL access or call another feature through its service.

### Verify

From the folder containing `pom.xml`, run `.\mvnw.cmd clean compile` in PowerShell and check for `BUILD SUCCESS`.

### Check your understanding

1. Why keep a single application configuration file?
2. What does package-info.java document, and what does it enforce?
3. Why should a chat request service call the user service instead of the user repository?

## Step 2 — Database configuration and local files

Spring resolves the datasource settings from the environment at startup. DB_URL defaults to jdbc:postgresql://localhost:5432/connectly_db and DB_USERNAME defaults to connectly_user. DB_PASSWORD has no fallback, so the repository supplies no password. The datasource uses these values to connect to PostgreSQL. Hibernate validates the schema without changing it.

Extended the existing .gitignore with environment files and logs. It already covered Maven output and IDE files. Ignore rules do not remove files from Git history.

From PowerShell in the Maven project directory, enter the password at the hidden prompt. The session value is inherited by Maven and Spring Boot.

```powershell
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Database password' -AsSecureString)).Password
```

Keep the database password in this process environment only. Enter it again when you open a new terminal. Spring Boot also needs a JWT signing key. For local development, PowerShell 7 can generate one for this session if none is already configured.

```powershell
if (!$env:JWT_SECRET) {
    $env:JWT_SECRET = [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(48))
}
```

Run `.\mvnw.cmd spring-boot:run` and check for a successful database connection and application startup. Stop with Ctrl+C.

### Check your understanding

1. Which settings have local defaults, and why is the password different?
2. Why might an already open IDE miss a newly saved user environment variable?
3. What does Hibernate do if a mapped table is missing with ddl-auto set to validate?

## Step 3 — HTTP liveness check

Added `common/controller/HealthController.java` under the main Java package and `common/controller/HealthControllerTest.java` under the matching test package. The existing MVC test starter provides the test tools.

A client sends `GET /api/health`. Spring MVC matches the path to the controller method. The method returns a one-entry map, and Spring writes it as JSON with HTTP 200 and body `{"status":"UP"}`. No business rule or database query is needed. This tells a caller that the application can respond over HTTP. It does not establish that PostgreSQL is available.

### Run from the folder containing pom.xml

```powershell
.\mvnw.cmd test
```

The full suite includes the existing `@SpringBootTest`, which starts the application context and needs PostgreSQL and DB_PASSWORD as described in Step 2. To run just the MVC test without a database, use the following command.

```powershell
.\mvnw.cmd "-Dtest=HealthControllerTest" test
```

### HealthControllerTest.java line by line

| Line | Purpose |
| --- | --- |
| 1 | Places the test in the same Java package as the controller. |
| 3 | Imports JUnit's `@Test` annotation for test discovery. |
| 4 | Imports `@Autowired` for constructor injection. |
| 5 | Imports Spring Boot's `@WebMvcTest` for focused MVC tests. |
| 6 | Imports `JsonCompareMode` to select how strictly to compare JSON. |
| 7 | Imports `MockMvc`, the in-process MVC test client. |
| 9 | Imports the static `get` method to build a GET request. |
| 10 | Imports `content` to check the response body. |
| 11 | Imports `status` to check the HTTP status code. |
| 13 | Explains why this test avoids a database dependency. |
| 14 | Loads MVC support and selects HealthController without starting the full application. |
| 15 | Declares the test class. JUnit can discover it without a public modifier. |
| 17 | Declares a final field so the client reference stays fixed after construction. |
| 19 | Asks Spring to supply the test constructor's arguments. |
| 20 | Receives the configured MockMvc client through the constructor. |
| 21 | Saves that client for the test method. |
| 22 | Closes the constructor. |
| 24 | Marks the next method as a JUnit test. |
| 25 | Names the expected behavior. An exception from MockMvc propagates to JUnit and fails the test. |
| 26 | Dispatches a simulated GET through Spring MVC, exercising route selection and JSON serialization without opening a port. |
| 27 | Requires HTTP 200. A missing route returning 404 would fail here. |
| 28 | Compares parsed JSON strictly. The escaped quotes are Java string syntax. A wrong value, missing key or extra field fails even when the status is 200. Whitespace is irrelevant. |
| 29 | Closes the test method. |
| 30 | Closes the test class. |

### Check your understanding

1. Why can this MVC test pass while the application context test fails?
2. What bug could an HTTP 200 assertion alone miss?
3. What does this endpoint tell you if PostgreSQL becomes unavailable after startup?

## Step 4 — Consistent API errors

Added ApiError, ResourceNotFoundException and GlobalExceptionHandler under `com.connectly.common.exception`. GlobalExceptionHandlerTest uses test-only routes so the running application gains no failure endpoints.

A controller can use `@Valid` to reject invalid input before a service runs. A service can throw ResourceNotFoundException without knowing about HTTP. Spring MVC directs failures to the shared advice, which chooses a status and a public message. Spring serializes the ApiError record with timestamp, numeric status, HTTP reason, message and request path. The path excludes the query string.

| Failure | Status | Client message |
| --- | --- | --- |
| Invalid request body or MVC parameter constraint | 400 | Request validation failed. |
| ResourceNotFoundException | 404 | Resource not found. |
| Unexpected exception | 500 | An unexpected error occurred. |

The advice keeps Spring MVC's status and headers for known HTTP failures. For example, the wrong HTTP method still returns 405 with an Allow header.

### Why clients receive only public messages

Exception text and stack traces may contain SQL, file paths, credentials or private messages. Clients can store or share these details, including in screenshots and bug reports. Even a missing-resource message could reveal another user's identifier. The advice builds responses from controlled messages and never serializes the exception. Keep server logs access-controlled and avoid including secrets or message contents in exceptions.

### Verify

From the Maven project directory, run `.\mvnw.cmd "-Dtest=GlobalExceptionHandlerTest" test` for the MVC checks or `.\mvnw.cmd test` for the full suite. The full suite also needs the database settings from Step 2. The simulated 500 deliberately logs an exception on the server. The test checks that its details stay out of the JSON.

### Check your understanding

1. Why should the service throw a missing-resource exception instead of returning an HTTP response?
2. Why might a validation failure occur before a controller method runs?
3. How could a stack trace or query string expose private data even if the message field is generic?

## Flyway V1 - initial PostgreSQL schema

Boot's spring-boot-starter-flyway runs migrations before JPA validation.
The runtime flyway-database-postgresql module provides PostgreSQL support.
Boot manages both versions. The existing JDBC driver connects using the
datasource environment settings. Flyway reads db/migration, applies V1 once
and records its checksum in flyway_schema_history. Use V2 for later changes.
Hibernate stays on validate.

Every table uses a generated-always bigint identity primary key for a unique,
non-null row reference. All foreign keys are required so dependent rows have
owners. All timestamps use timestamptz to represent instants. Creation, initial
update and join times default to now() and cannot be null. Writers must advance
updated_at on edits. Optional timestamps represent events that have yet to occur.

| Table | Rules and reasons |
| --- | --- |
| users | Required username, email, password hash and display name give each account login credentials and a visible name. Separate unique lower() indexes stop case variants of either login identifier. Bio and profile image are optional. |
| chat_requests | Sender and receiver must differ to prevent self-requests. Status starts PENDING and permits only PENDING, ACCEPTED, REJECTED or CANCELLED. A partial unique index sorts the two IDs with least/greatest so concurrent opposite requests conflict while resolved history remains possible. Deleting either user removes obsolete requests. |
| conversations | Required type defaults to ONE_TO_ONE. Low ID must be less than high ID to exclude self-chat and reversed pairs. Pair uniqueness prevents duplicate threads. Both user references restrict deletion to preserve shared history. |
| conversation_participants | Unique conversation and user prevent duplicate membership. Deleting a conversation removes memberships. Restrict user deletion to preserve membership history. The service must add both members of the stored pair and authorize access. |
| messages | Required type limits payloads to TEXT, IMAGE or VIDEO. Content may be absent for media. Required client ID is unique per conversation and sender so retries cannot insert duplicates. Conversation deletion removes messages. Sender deletion is restricted to preserve authorship. |
| message_attachments | Required storage key, file name, MIME type and nonnegative byte count identify and describe the file. Message deletion removes dependent metadata. Storage cleanup is separate. |
| message_receipts | One row per message and recipient keeps delivery and read times together. Removing either parent removes obsolete receipts. |
| user_blocks | Distinct users prevent self-blocks. A unique ordered pair prevents duplicates while allowing reciprocal blocks. Deleting either account clears the relationship. |
| refresh_tokens | A required unique hash identifies one session without storing raw tokens. Expiry is mandatory to bound lifetime. Revocation time is optional for active sessions. Account deletion removes all its sessions. |

Unique indexes cover lookups by their leading columns. Additional indexes cover
request inbox and outbox by status, high user, participant user, message sender,
attachment message, receipt user, blocked user and token owner. The conversation
and message ID index supports ordered history and cursor pagination.

### Review questions

1. Why does reversing sender and receiver still conflict for pending requests?
2. How can two senders reuse a client message ID safely?
3. Why restrict sender deletion but cascade attachment deletion?

## Phase 2 - Authentication

Set DB_URL, DB_USERNAME and DB_PASSWORD for PostgreSQL. Use a dedicated test
database for clean verify. Provide JWT_SECRET through the process environment
for both tests and startup. Generate at least 32 cryptographically random bytes
and use their Base64 text as the secret. The app uses the UTF-8 text directly
and rejects blank values and keys shorter than 32 bytes. Length cannot prove
entropy. Keep the same secret across instances. Set FRONTEND_ORIGIN to one
exact origin such as http://localhost:5173. Omitting it denies cross-origin access.

Boot 4.2's spring-boot-starter-security-oauth2-resource-server includes Security
and Nimbus JOSE. This gives us the standard bearer filter and JWT verification
without writing a parser or adding a second JWT library. Nimbus pins HS256,
checks the connectly issuer, numeric subject and expiry with zero clock skew.
Synchronize server clocks. No HTTP session, cookie auth or HTTP Basic is used.
CSRF is disabled because browsers do not automatically attach the bearer header
or the JSON refresh credential. Revisit CSRF before accepting cookies. Use HTTPS.

| Route | Request and result |
| --- | --- |
| POST /api/auth/register | Send username, email, password and optional displayName. Returns 201 with a profile. Missing display name defaults to username. A case-insensitive duplicate returns 409. |
| POST /api/auth/login | Send username and password. Returns accessToken, refreshToken, tokenType and expiresIn (900 seconds). Wrong credentials return the same 401 and run BCrypt even for an unknown username. |
| GET /api/users/me | Send Authorization with Bearer and the JWT. Its subject selects the current user's profile. |
| POST /api/auth/refresh | Send refreshToken in JSON. Each successful rotation returns a fresh token pair. |
| POST /api/auth/logout | Send refreshToken in JSON. Returns 204 and revokes that family's refresh access. Discard both tokens locally. |

Registration validates 3-30 lowercase letters, digits or underscores, an email
and a password of at least eight characters within BCrypt's 72 UTF-8 byte limit.
UserService stores only a cost-12 BCrypt hash. Login permits ten attempts per
remote address per fixed minute, including successes. The in-memory counters
reset on restart, differ across instances and may group users behind a proxy.
The map caps distinct addresses at 10,000 per window. Use a shared limiter and
trusted proxy configuration before scaling.

V2 assigns each existing token a separate UUID and requires new logins to supply
a family ID. A partial unique index allows one unrevoked token per family.
The database stores SHA-256 hashes of random 256-bit refresh credentials.
Each expires after 30 days. Rotation locks the family's oldest row, reads current
state, revokes the active token and inserts its successor in one transaction.
Replaying an ancestor commits family revocation before returning 401. Serialize
client refresh calls because concurrent retries also count as replay. Retain
ancestors while the family is active. Existing stateless access JWTs remain
valid until expiry after logout or replay.

### Review questions

1. Why is a fast hash appropriate for random refresh credentials and unsuitable for passwords?
2. Why must a replay response leave the revocation transaction committed?
3. What would change if a browser sent refresh credentials in cookies?

## Phase 3 - Profiles and username search

All four routes require a bearer token. The user service returns only id,
username, displayName, profileImage and bio. Registration shares this DTO.
Neither email nor password hash is selected into a profile.

- GET /api/users/me reads the caller ID from the validated JWT.
- PUT /api/users/me replaces the caller's editable fields and advances updated_at.
  Supply a nonblank displayName (100 characters maximum). Omitting profileImage
  (2048 maximum) or bio (500 maximum) clears that field. Identity and credentials
  cannot be changed here.
- GET /api/users/{id} returns public fields or 404 for an unknown user.
- GET /api/users/search?q=ann&page=0&size=20 searches username substrings.
  Supply a nonblank query of at most 30 characters. Paging starts at zero and
  defaults to 20 results. Positive sizes above 50 are capped at 50.

The controller builds a Spring Data PageRequest. The repository escapes !, %
and _ before binding the LIKE pattern. PostgreSQL compares lowercase values,
excludes the caller and accounts that blocked them, then sorts by lowercase
username and ID before applying the offset. One extra row determines hasNext.
The response contains content, page, size and hasNext.

Flyway V3 enables pg_trgm and adds a GIN index on lower(username) for substring
matches. The database must provide pg_trgm and permit its installation or an
administrator must enable it first. Very short patterns can still require a
scan. No Maven dependencies were added.

### Review questions

1. Why does parameter binding alone leave LIKE wildcards active?
2. What happens if blocked accounts are removed after pagination?
3. How does using the JWT subject prevent edits to another user's profile?

## Phase 4 - Blocking and chat requests

All routes require a bearer token. The authenticated subject supplies the caller ID.

- POST and DELETE /api/blocks/{userId} add or remove the caller's directional
  block. Both are idempotent and return 204. GET /api/blocks lists only the
  caller's blocks with userId and createdAt. Removing one side leaves any
  reciprocal block intact.
- POST /api/chat-requests accepts {"receiverId":42} and returns 201 with the
  request ID, senderId, receiverId, status, createdAt and updatedAt.
  GET /api/chat-requests/received and /sent list the caller's incoming and
  outgoing history, including resolved requests, newest ID first.
- POST /api/chat-requests/{id}/accept and /reject require the receiver.
  POST /api/chat-requests/{id}/cancel requires the sender. Each returns the
  updated request. Wrong roles get 403 and resolved requests cannot change.

ChatRequestService rejects self-requests (400), missing targets (404), blocks in
either direction (403), existing conversations and pending duplicates (409).
A reverse pending request returns 409 with instructions to review the inbox.
Sending a request never silently accepts another person's invitation. Blocking
keeps pending history and prevents acceptance while either block exists.
Rejection delays only the original sender. The recipient can send a request back immediately.
The sent list includes retryAt for rejected requests, calculated from the decision time. Set
CHAT_REQUEST_REJECTION_COOLDOWN to a duration such as 48h to override it.
Cancellation allows a new request immediately.

UserService locks both user rows in ascending ID order before creation, blocking
or a decision. This serializes operations involving a common user. An update
guarded by PENDING selects one winning decision. Acceptance joins the request
update, ConversationService's ordered pair insert and both memberships in one
transaction. V1's unique indexes guard against concurrent duplicate inserts.
A uniqueness conflict returns 409 and rolls back the entire operation.

### Review questions

1. Why should a reverse request require an explicit decision?
2. Why check for a block again when accepting a pending request?
3. What happens to the request if inserting the conversation fails?

## Phase 5 - Conversations and message history

All three routes take the user ID from the validated bearer token.

- GET /api/conversations returns the caller's conversations in descending
  activity order, using creation time for empty conversations. Each DTO includes
  the peer's public profile, unreadCount and lastMessage. The latest message
  by ID includes its type and up to 120 characters of preview text. Empty
  conversations have no last message.
- GET /api/conversations/{id} returns one summary. ConversationService exposes
  assertMember(conversationId, userId) for every module accessing an existing
  conversation. Detail and history use it and scope their SQL to the caller.
  Missing conversations and non-members receive the same generic 404.
- GET /api/conversations/{id}/messages?limit=30 returns content newest ID first.
  Use nextBeforeId as beforeId for older messages while hasNext is true.
  The cursor is exclusive. Positive limits up to 100 are allowed. The query
  reads one extra row using the existing conversation and message ID index.

One list query joins membership and peer data with PostgreSQL lateral subqueries
for the latest message and unread count. Incoming messages without a receipt or
with a null read_at count as unread. Own messages never count. Fetching history
does not acknowledge reads. The integration test verifies one JdbcClient SQL
call for both one and eleven conversations. Counting unread messages still
requires examining matching history in PostgreSQL.

### Review questions

1. Why do missing conversations and unauthorized membership checks share a 404?
2. Why does the next page exclude the cursor message?
3. How can one SQL statement still become slower as history grows?

## Phase 6 - Real-time text messages

Boot's spring-boot-starter-websocket adds Spring WebSocket and STOMP support.
The simple broker holds subscriptions in one application instance. PostgreSQL
holds the messages and receipts. This setup has no shared broker or durable
outbound retry queue. Use WSS and HTTPS in deployment.

### Connect and subscribe

1. Open /ws with the configured FRONTEND_ORIGIN (same origin by default).
   The HTTP upgrade is public so a browser can connect. Send a STOMP 1.2
   CONNECT frame with the native Authorization header set to Bearer followed by
   a space and the access JWT. Keep tokens out of URLs.
2. The inbound interceptor verifies the JWT with the REST decoder, removes
   the Authorization header and sets the authenticated numeric user ID.
   Invalid frames get a generic ERROR. At JWT expiry the server closes the
   socket with code 1008, including idle connections. Refresh over HTTP and
   reconnect with a fresh JWT.
3. Subscribe to /user/queue/messages, /user/queue/acks and /user/queue/errors.
   Spring resolves these relative destinations for the authenticated user.
   Explicit user IDs, wildcard subscriptions and direct broker sends are
   rejected. /topic/conversations/{id} requires membership. Text delivery
   uses private queues only.

### Send, commit and acknowledge

4. SEND JSON with content-type application/json to /app/chat.send. Example

       {"conversationId":42,"clientMessageId":"phone-389","content":"Hello"}

   Both strings must be nonblank. The client ID is limited to 128 characters
   and content to 4000. The server derives the sender from CONNECT, checks
   membership, resolves the other participant and checks both block directions
   under the same user locks as blocking. Errors go to the originating
   session's /user/queue/errors with a status and a safe message.
5. A transaction inserts the message and an initially undelivered receipt.
   V1 enforces uniqueness by conversation, sender and clientMessageId. Keep
   the same ID for retries. A retry returns the original server ID without
   replacing content or sending a duplicate to the recipient.
6. Only after commit does the listener publish the new text to the recipient
   and a SENT acknowledgement to the sender. The acknowledgement includes
   conversationId, clientMessageId and messageId. SENT means persisted.
   A rollback emits neither event. After a crash between commit and push,
   history remains available through resync.
7. After receiving a message, the recipient sends JSON such as {"messageId":91}
   to /app/chat.delivered. Membership and receipt ownership are checked.
   The first acknowledgement sets delivered_at. Repeats preserve it.
   Delivery does not mark the message read.

### Reconnect and limits

8. Reconnect, subscribe and call GET /api/conversations/42/messages?afterId=90&limit=30
   with the last synchronized server ID (zero to start). Results are strictly
   newer and oldest first. Continue with nextAfterId while hasNext is true.
   Deduplicate live and recovered events by server ID. Acknowledge recovered
   messages too. Use beforeId separately for older history. Both modes cap
   pages at 100 and require membership.

The inbound STOMP limit is 32 KiB. Outbound buffering is limited to 256 KiB
with a 10-second send time limit. The first frame is due within 10 seconds.
The send limiter allows 60 validated attempts per user per fixed minute across
their sockets on this process. Restarting resets counters. Multiple instances
would require a shared limiter and a broker capable of cross-instance routing.

### Review questions

1. Why close an idle socket when its JWT expires?
2. Why wait for commit before notifying either participant?
3. How do clientMessageId and the server ID solve different retry problems?

## Phase 7 - Receipts, typing and presence

### Message state and unread counts

Subscribe to /user/queue/receipts. After commit the original sender receives
conversationId, messageId, userId (the recipient) and status. Apply status
changes monotonically from SENT to DELIVERED to READ. A block in either
direction suppresses these live notifications.

- SEND /app/chat.delivered with {"messageId":91} when the recipient client
  receives a message. Delivery alone leaves the unread count unchanged.
- SEND /app/chat.read with {"conversationId":42,"upToMessageId":91} after the
  user views the conversation through message 91. The server checks membership
  and that the boundary ID belongs to that conversation. READ covers all
  incoming messages up to and including that ID. It implies delivery, fills
  missing receipts and preserves earlier timestamps. The READ event carries
  the inclusive boundary. Repeated or older acknowledgements cannot undo reads.
- The conversation list and detail queries count incoming messages with no
  receipt or a null read_at for the current user. All tabs share that database
  state. Refresh summaries after reconnecting. Fetching history never marks it read.

### Typing

SEND /app/chat.typing with {"conversationId":42,"typing":true} while composing
and false when finished. Only the unblocked conversation peer receives the
indicator on /user/queue/typing. The server uses the authenticated user ID.
No typing state is stored. Clients should refresh the signal while composing
and clear it after expiresInMs (5000 for start, zero for stop) if updates stop.

### Presence and reliability

Subscribe to /user/queue/presence for {userId, online} updates. A new subscriber
gets the currently online peers. Both participants must share a conversation
with an accepted request and no block in either direction. Pending requests
alone grant no visibility. The first authenticated STOMP session announces
online. Multiple tabs contribute distinct session IDs. Closing the last tab
schedules offline after PRESENCE_GRACE (default 5s). Reconnecting during the
grace period cancels that transition. Duplicate disconnect events are harmless.

Online means the server still considers a session connected or within grace.
It cannot confirm human attention or message delivery. Network loss, sleeping
devices and delayed disconnect detection may leave stale status beyond the
grace period. Expired tokens close sockets. Presence and timers are local to
one process and disappear on restart. Live events are best effort and have no
replay. Discard stale status on disconnect or block, then resubscribe on
reconnect or after a new acceptance. Multiple servers would need shared
session tracking, expiry and cross-instance event delivery.

### Review questions

1. Why does READ imply delivery while delivery leaves unread counts unchanged?
2. Why should a client clear typing even without a stop event?
3. What prevents one closing tab from marking a user offline?

## Phase 8 - Private image and video sharing

POST /api/media/upload requires a bearer token and multipart fields conversationId
and file. Uploading sends one message immediately. A successful 201 response
contains id (the media ID), messageId, conversationId, contentType and size in
bytes. Each new upload creates a new message, so check history if the response
is lost before retrying.

1. Spring caps the multipart file at the larger configured limit with 1 MiB
   extra for request overhead. MEDIA_IMAGE_MAX defaults to 10MB and
   MEDIA_VIDEO_MAX to 50MB. The service checks membership, rejects empty files
   and path-like names, inspects up to 4096 bytes, and applies the detected
   format's limit. JPEG, PNG, WebP, GIF, MP4 and WebM signatures are accepted.
   The detected type overrides the extension and client Content-Type. Signature
   checks do not prove a file is decodable or malware-free.
2. MessageService applies the same send limit, membership and block rules as
   text messages. The media message, recipient receipt and attachment metadata
   share one transaction. Only after commit does /user/queue/messages receive
   the message ID, mediaId, senderId, conversationId, messageType and contentType.
   Message history also returns mediaId for reconnects.
3. FileStorage separates storage from the API. LocalFileStorage streams bytes
   to a new random key. The original name stays in database metadata. Set
   MEDIA_DIRECTORY to an exclusive, private, writable directory outside all
   static roots, separate for each database. The default is .connectly/media
   under the server user's home directory. A future object storage adapter
   must provide a repeatable resource for range reads.
4. GET /api/media/{id} requires a bearer token. Missing media and non-members
   receive 404. The response uses the detected MIME type, inline disposition,
   nosniff, sandbox and private no-store caching. Spring MVC serves byte ranges
   after authorization. A valid range returns 206 and an unsatisfiable range
   returns 416. Supply authorization on each range request.
5. Storage writes cannot participate in database rollback. An hourly job
   checks managed files older than 24 hours against message_attachments and
   removes unreferenced files, including leftovers after failed transactions
   and message deletion. V4 indexes storage_key uniquely for these lookups.
   Back up and restore media and database state together.

### Review questions

1. Why apply the per-format size limit after inspecting the bytes?
2. Why must a range request pass the same membership check as a full download?
3. How can an upload leave a file behind after a database rollback?

## Frontend - React client

The Vite project lives in connectly-frontend at the repository root. Run npm ci
and npm run dev there with the backend on port 8080 and FRONTEND_ORIGIN set to
http://localhost:5173. Vite proxies /api and /ws. See the frontend README for
production routing and environment details.

React Router protects the workspace. Registration signs in immediately. Axios
loads the user's profile and sends a bearer token. The two tokens live only
in tab memory. Reloading requires login again. localStorage would persist them
for later scripts. Memory reduces persistence but active cross-site scripting
could still use the session. Requests share one refresh operation so concurrent
401 responses do not trigger refresh token replay.

Search by username and send a request. Accept it in the other account to
create a conversation. The client lists previews and unread counts and uses
STOMP for messages, acknowledgements, typing and presence. History recovery
uses server IDs. Media selection starts upload immediately with progress and
cancellation. Authorized downloads use temporary blob URLs, revoked on unmount.
On phones the inbox and chat occupy separate views.

### Review questions

1. Why must simultaneous requests share one refresh operation?
2. Why merge live and recovered messages by server ID?
3. Why use an authenticated download instead of including a JWT in a media URL?
