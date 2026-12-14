CONNECTLY Real-Time, Privacy-First Messaging Platform Project Blueprint & Learning Guide Version: 1.0 Project Type: Full-Stack Web Application Development Approach: Learn While Building Architecture: Modular Monolith Backend: Java + Spring Boot Frontend: React Database: PostgreSQL Communication: REST APIs + WebSocket/STOMP
1. PROJECT VISION 1.1 Introduction Connectly is a real-time, privacy-focused messaging platform inspired by Instagram Direct Messages and WhatsApp. The application allows registered users to discover other users through unique usernames and communicate privately after obtaining permission through an initial chat request. Users can exchange:
• Text messages. • Images. • Videos. The platform should provide an immediate messaging experience, where messages appear without refreshing the application. Privacy, security, reliability, and maintainability are fundamental requirements. 1.2 Problem Statement Many messaging platforms allow users to receive unwanted messages from unknown people. Connectly aims to introduce an additional privacy layer by requiring an initial chat request before establishing a conversation. The intended workflow: 1. User A searches for User B. 2. User A sends a chat request. 3. User B receives the request. 4. User B accepts or rejects it. 5. If accepted, a private conversation becomes available.

6. Both users can exchange messages and media. 1.3 Project Objectives The primary objectives are:
1. Develop a full-stack application using industry-relevant technologies. 2. Understand client-server communication. 3. Learn Spring Boot application architecture. 4. Understand database relationships and data persistence. 5. Implement real-time communication using WebSocket. 6. Implement authentication and authorization. 7. Handle image and video uploads. 8. Understand asynchronous communication. 9. Learn debugging and testing techniques. 10. Deploy a functional application. 1.4 Project Success Criteria The project should eventually satisfy these conditions: • Users can register and authenticate securely. • Users can search for other users. • Chat requests require recipient approval. • Unauthorized users cannot access conversations. • Messages are stored persistently. • Messages appear immediately for connected recipients. • Offline recipients can retrieve missed messages. • Images and videos can be exchanged. • The application handles connection failures gracefully. • The application is deployed and accessible online.
2. DEVELOPMENT PHILOSOPHY 2.1 Learn Before Implementing The project must not be developed by blindly copying generated code. Every development milestone must follow this process: Step 1: Learn

Understand the programming concepts and technologies required. Step 2: Understand the problem Identify why the feature is required and what problem it solves. Step 3: Design Understand the architecture, database changes, APIs, and interactions. Step 4: Implement Write the code incrementally. Step 5: Test Verify expected and unexpected scenarios. Step 6: Debug Understand the root cause of errors instead of blindly applying fixes. Step 7: Explain Explain the complete implementation in your own words. 2.2 Rules for AI Assistance AI should act as a senior technical mentor. It must:
• Explain concepts before generating code. • Avoid generating entire modules without explanation. • Explain why a particular technology is being used. • Explain alternative approaches. • Provide small implementation tasks. • Explain every important class and configuration. • Encourage independent coding. • Review code and identify problems. • Explain debugging procedures. • Suggest test cases. • Ask conceptual questions to verify understanding. AI must not: • Generate large amounts of unexplained code. • Introduce unnecessary technologies. • Overcomplicate simple requirements.

• Automatically agree with poor architectural decisions. • Skip testing. • Fix errors without explaining their causes. 2.3 Completion Criteria for Every Learning Milestone A milestone is complete only when: 1. The underlying concepts are understood. 2. The architecture is understood. 3. The implementation works. 4. Important test cases pass. 5. Common failure scenarios are understood. 6. The developer can explain the implementation independently.
3. TECHNOLOGY STACK 3.1 Backend: Java and Spring Boot Java Purpose:
• Programming language for backend development. • Object-oriented application development. • Business logic implementation. Concepts to revise: • Classes and objects. • Interfaces and inheritance. • Collections. • Exception handling. • Generics. • Streams. • Java 8+ features. • Multithreading fundamentals. • Concurrency fundamentals. Spring Boot Purpose: Build the backend application and expose services to the frontend.

Concepts to learn: • Spring Boot fundamentals. • Dependency Injection. • Inversion of Control. • Beans and Application Context. • Spring MVC. • Controllers. • Services. • Repositories. • DTOs. • Configuration and profiles. • Global exception handling. • Bean validation.
Spring Security Purpose: Protect application resources and manage authentication and authorization. Concepts:
• Authentication. • Authorization. • Password hashing. • Security filter chain. • JWT. • Access tokens. • Refresh tokens. • Role-based access control. • Method-level authorization. • WebSocket authentication. Spring Data JPA and Hibernate Purpose: Interact with PostgreSQL using Java entities and repositories. Concepts: • Entities. • Primary keys.

• Foreign keys. • Relationships. • One-to-one relationships. • One-to-many relationships. • Many-to-many relationships. • Lazy loading. • Eager loading. • Transactions. • JPQL. • Native SQL. • Database indexing. • N+1 query problem. 3.2 Frontend: React Purpose: Build the messaging interface and manage application interactions. Concepts to learn: • Components. • JSX. • Props. • State. • Hooks. • useState. • useEffect. • useContext. • React Router. • Controlled components. • Forms and validation. • Conditional rendering. • Component communication. • API integration. • Error handling. • State management.

• File uploads. • WebSocket integration. Use JavaScript initially. TypeScript can be introduced later. 3.3 Styling: Bootstrap Purpose: Build a responsive and consistent user interface. Learn: • Grid system. • Containers. • Rows and columns. • Flexbox utilities. • Responsive breakpoints. • Forms. • Modals. • Navigation. • Utility classes. Avoid spending too much time on advanced styling before the core application works. 3.4 Database: PostgreSQL Purpose: Persist users, conversations, messages, requests, and media metadata. Learn: • Relational database fundamentals. • SQL. • Primary keys. • Foreign keys. • Constraints. • Joins. • Indexes. • Transactions. • Normalization. • Database migrations. • Query optimization. 3.5 Communication: REST APIs

Purpose: Handle normal request-response operations between React and Spring Boot. Examples:
• Login. • Registration. • User search. • Profile retrieval. • Chat request creation. • Chat request acceptance. • Conversation retrieval. • Message history. • Media upload. Learn HTTP methods, status codes, request headers, response bodies, DTOs, and error responses. 3.6 Communication: WebSocket and STOMP Purpose: Enable immediate communication between connected users. REST is generally request-response based. WebSocket provides a persistent, bidirectional communication channel. STOMP provides a structured messaging protocol over WebSocket. Learn: • HTTP versus WebSocket. • WebSocket handshake. • Persistent connections. • STOMP concepts. • Publishers and subscribers. • Destinations. • Message brokers. • Authentication. • Authorization. • Connection lifecycle. • Reconnection. • Message delivery. • Offline message handling.

3.7 Supporting Technologies • Maven: dependency management and builds. • Git: version control. • GitHub: source code management. • Postman: API testing. • Docker: application containerization. • Docker Compose: local service orchestration. • Redis: optional future distributed messaging and presence support. • JUnit: backend unit testing. • Mockito: dependency mocking. • React Testing Library: frontend testing.
4. SYSTEM ARCHITECTURE 4.1 Architectural Approach Use a modular monolithic architecture. This means the application will have one deployable backend application with multiple logically separated modules. Why this approach?
• Easier to understand. • Easier to debug. • Simpler deployment. • Less infrastructure. • Clear separation of responsibilities. • Can evolve as the application grows. Microservices are not required for the initial version. 4.2 High-Level Architecture The application contains these major components: 1. React frontend. 2. Spring Boot backend. 3. REST API layer. 4. WebSocket communication layer.

5. PostgreSQL database. 6. Media storage. Communication Flow React frontend communicates with Spring Boot using: • HTTP/REST for normal application operations. • WebSocket/STOMP for real-time communication. Spring Boot communicates with PostgreSQL for persistence. Spring Boot manages media metadata and accesses the media storage system. 4.3 Logical Backend Modules Authentication Module Responsibilities: • Registration. • Login. • Token generation. • Token validation. • Logout. • Refresh token handling. User Module Responsibilities: • User profiles. • Username search. • Profile updates. • User information retrieval. Chat Request Module Responsibilities: • Send requests. • Receive requests. • Accept requests. • Reject requests. • Prevent duplicate requests. • Validate request status.

Conversation Module Responsibilities:
• Create conversations. • Manage participants. • Retrieve conversations. • Verify conversation membership. Messaging Module Responsibilities: • Send messages. • Persist messages. • Retrieve message history. • Update delivery status. • Update read status. Media Module Responsibilities: • Image upload. • Video upload. • File validation. • Media metadata. • Media retrieval. • Access control. Notification Module Responsibilities: • Notify users about incoming requests. • Notify users about incoming messages. • Notify users about relevant status changes.
5. FUNCTIONAL REQUIREMENTS 5.1 Authentication Users should be able to:
• Register.

• Log in. • Log out. • Maintain authenticated sessions. • Change passwords in a future version. Security requirements: • Passwords must never be stored as plain text. • Use a suitable password hashing algorithm. • Protect private endpoints. • Validate token expiration. • Prevent unauthorized access. 5.2 User Profiles Each user should have: • User ID. • Unique username. • Email address. • Hashed password. • Display name. • Profile image. • Bio. • Account creation timestamp. The username will be used for user discovery. 5.3 User Search Users can search by username. Expected behavior: • Partial matching. • Case-insensitive search. • Paginated results. • Exclude the current user from results. • Do not expose private user information. 5.4 Chat Requests A user cannot initiate an ordinary private conversation with another user without permission.

Possible request statuses: • PENDING. • ACCEPTED. • REJECTED. • CANCELLED.
Expected workflow: 1. Sender searches for recipient. 2. Sender creates a request. 3. Request is persisted. 4. Recipient receives a notification. 5. Recipient accepts or rejects. 6. If accepted, a conversation becomes active. 7. Both users can communicate.
Important business rules: • Prevent duplicate pending requests. • Prevent requests to blocked users. • Prevent unauthorized request acceptance. • Only accepted requests allow messaging. • Define behavior for repeated requests. • Enforce all rules on the backend.
5.5 One-to-One Messaging Users should be able to:
• Send text messages. • Receive messages instantly. • Retrieve previous messages. • View message timestamps. • See delivery status. • See read status. • See unread counts. Message statuses: • SENT.

• DELIVERED. • READ. These statuses must have clear definitions. For example: • SENT: The server successfully persisted the message. • DELIVERED: The recipient's authenticated client acknowledged receipt. • READ: The recipient opened the relevant conversation and acknowledged reading it. 5.6 Media Sharing Supported media: • Images. • Videos. Requirements: • File size validation. • MIME type validation. • Secure file storage. • Image previews. • Video playback. • Upload progress. • Upload error handling. • Private media access. Never trust a file extension alone to determine file safety or type. 5.7 Presence Show online and offline status. Possible future enhancements: • Last seen. • Typing indicators. • Active session tracking. Presence should not be treated as perfectly reliable. Network interruptions can make a user appear offline unexpectedly.
6. DATABASE DESIGN

6.1 Proposed Tables USERS

Column

Purpose

id

Primary key

username Unique username

email

Unique email

password_hash Secure password hash

display_name Display name

profile_image Profile image reference

bio

User biography

created_at Account creation date

updated_at Last update

CHAT_REQUESTS

Column Purpose

id

Primary key

sender_id Request sender

receiver_id Request recipient

status Request status

created_at Creation time

updated_at Last update

CONVERSATIONS

Column

Purpose

id

Primary key

conversation_type Conversation type

created_at

Creation time

updated_at

Last update

CONVERSATION_PARTICIPANTS

Column

Purpose

id

Primary key

conversation_id Conversation reference

user_id

Participant reference

joined_at

Joining time

MESSAGES

Column

Purpose

id

Primary key

conversation_id Conversation reference

sender_id

Message sender

message_type TEXT, IMAGE, VIDEO

content

Text content, where applicable

created_at Message creation time

updated_at Last update

MESSAGE_ATTACHMENTS

Column Purpose

id

Primary key

message_id Message reference

storage_key Media storage reference

file_name Original filename

mime_type File MIME type

file_size File size

created_at Upload time

MESSAGE_RECEIPTS

Column Purpose

id

Primary key

message_id Message reference

Column Purpose

user_id Recipient reference

delivered_at Delivery timestamp

read_at Read timestamp

USER_BLOCKS

Column Purpose

id

Primary key

blocker_id User who blocks

blocked_id User being blocked

created_at Block timestamp

6.2 Important Relationships • One user can send many chat requests. • One user can receive many chat requests. • A conversation can have multiple participants. • A user can participate in multiple conversations. • A conversation contains multiple messages. • A message can have multiple attachments. • A message can have multiple recipient receipts.
6.3 Important Database Decisions Do not assume that accepting a request automatically creates a conversation without checking existing relationships. The system must prevent duplicate active conversations for the same two users. Consider database constraints and transactional operations. For example, accepting a request and activating its conversation should be handled consistently. Use database migrations to maintain schema changes over time.

7. API DESIGN
The following is a proposed API plan. Exact request and response DTOs should be designed during implementation.
7.1 Authentication APIs

Method Endpoint

Purpose

POST /api/auth/register Register

POST /api/auth/login Login

POST /api/auth/refresh Refresh token

POST /api/auth/logout Logout

7.2 User APIs

Method Endpoint

Purpose

GET /api/users/me

Current user

GET /api/users/search?q= Search users

GET /api/users/{id}

Retrieve public profile

PUT /api/users/me

Update profile

7.3 Chat Request APIs

Method Endpoint

Purpose

POST /api/chat-requests

Send request

GET /api/chat-requests/received Incoming requests

GET /api/chat-requests/sent

Sent requests

POST /api/chat-requests/{id}/accept Accept request

POST /api/chat-requests/{id}/reject Reject request

POST /api/chat-requests/{id}/cancel Cancel request

7.4 Conversation APIs

Method Endpoint

Purpose

GET /api/conversations

Retrieve conversations

GET /api/conversations/{id}

Conversation details

GET /api/conversations/{id}/messages Message history

7.5 Media APIs

Method Endpoint

Purpose

POST /api/media/upload Upload media

Method Endpoint

Purpose

GET /api/media/{id} Retrieve authorized media

The backend must verify authorization before returning private media.

8. REAL-TIME COMMUNICATION DESIGN 8.1 Why WebSocket? Imagine User A sends a message to User B. With ordinary REST polling, User B's browser must repeatedly ask the backend whether a new message exists. This creates unnecessary requests and delays. WebSocket establishes a persistent connection. The backend can communicate with connected clients when new events occur. 8.2 Message Lifecycle
1. User A connects to the application. 2. User B connects to the application. 3. Both establish authenticated WebSocket connections. 4. User A sends a message. 5. Backend validates the sender. 6. Backend checks conversation membership. 7. Backend checks messaging permission. 8. Backend persists the message. 9. Backend publishes the saved message to the recipient. 10. Recipient's interface updates immediately. 11. Recipient acknowledges delivery. 12. Read acknowledgement is sent when the message is read. 8.3 Proposed WebSocket Destinations Client-to-server destinations: • /app/chat.send • /app/chat.typing • /app/chat.read Server-to-client destinations:

• /user/queue/messages • /user/queue/notifications • /user/queue/receipts • /topic/conversations/{conversationId} These are proposed destinations, not a requirement to use every destination immediately. Authorization must be enforced for every subscription and incoming operation. 8.4 Important Reliability Concepts Learn these concepts before implementing advanced messaging: • Message persistence. • Acknowledgements. • Delivery receipts. • Duplicate message prevention. • Reconnection. • Offline users. • Event ordering. • Idempotency. • Message synchronization. A WebSocket connection alone does not guarantee reliable delivery. Persist messages before attempting recipient delivery. When a recipient reconnects, retrieve messages from the database.
9. MEDIA STORAGE DESIGN 9.1 Why Not Store Images Directly in PostgreSQL? Images and videos can be large. Storing their binary content directly in relational database rows can complicate backups, performance, and storage management. A better approach is:
1. Receive the file. 2. Validate the file. 3. Store the file in media storage. 4. Save the storage reference and metadata in PostgreSQL.

5. Retrieve media through an authorized backend endpoint. 9.2 Development and Production Development: Use local file storage. Production: Use suitable object storage, preferably an S3-compatible service. Do not assume free cloud storage will always be available. Review current quotas, bandwidth restrictions, and pricing before deployment.
10. SECURITY REQUIREMENTS Security is not a final development phase. It must be considered throughout development. Important topics: Authentication
• Secure password hashing. • Token expiration. • Refresh token handling. • Secure logout. • Credential protection. Authorization • Verify conversation membership. • Verify chat request ownership. • Prevent unauthorized message sending. • Protect private profiles. • Protect media access. WebSocket Security • Authenticate connections. • Validate incoming messages. • Authorize subscriptions. • Prevent unauthorized conversation subscriptions. • Validate destination permissions. File Upload Security

• Validate MIME types. • Validate file sizes. • Generate safe storage filenames. • Prevent path traversal. • Avoid publicly exposing private media. • Consider malware scanning before production use. General Application Security • Input validation. • SQL injection prevention. • Cross-site scripting prevention. • CSRF considerations. • Rate limiting. • CORS configuration. • Secure error handling. • Avoid exposing passwords, tokens, and private information in logs. Privacy Decisions Define how blocking, rejection, account deletion, and conversation deletion should work. Avoid claiming that ordinary HTTPS or JWT authentication provides end-to-end encryption. End-to-end encryption is a separate advanced engineering project.
11. FRONTEND DESIGN 11.1 Main Screens Registration Page
• Username. • Email. • Password. • Registration button. Login Page • Email or username. • Password. • Login button.

Main Messaging Page The main interface should contain: LEFT SIDEBAR:
• User profile. • Search. • Conversation list. • Chat requests. • Notifications. MAIN CHAT WINDOW: • Conversation header. • Recipient information. • Message history. • Message input. • Attachment button. • Send button. 11.2 UI Design Principles • Simple and clean. • Responsive. • Minimal unnecessary animations. • Clear message hierarchy. • Distinguishable sent and received messages. • Visible timestamps. • Clear loading and error states. • Appropriate empty states. • Accessible controls. Build the desktop experience first, then make it responsive.
12. PROPOSED FOLDER STRUCTURE 12.1 Backend text connectly-backend/

│ ├── src/main/java/com/connectly/ ││ │ ├── ConnectlyApplication.java ││ │ ├── config/ │ │ ├── SecurityConfig.java │ │ ├── WebSocketConfig.java │ │ └── CorsConfig.java ││ │ ├── auth/ │ │ ├── controller/ │ │ ├── service/ │ │ ├── dto/ │ │ └── security/ ││ │ ├── user/ │ │ ├── controller/ │ │ ├── service/ │ │ ├── repository/ │ │ ├── entity/ │ │ └── dto/ ││ │ ├── chatrequest/ │ │ ├── controller/ │ │ ├── service/ │ │ ├── repository/ │ │ ├── entity/ │ │ └── dto/ ││

│ ├── conversation/ │ │ ├── controller/ │ │ ├── service/ │ │ ├── repository/ │ │ ├── entity/ │ │ └── dto/ ││ │ ├── message/ │ │ ├── controller/ │ │ ├── service/ │ │ ├── repository/ │ │ ├── entity/ │ │ └── dto/ ││ │ ├── media/ │ │ ├── controller/ │ │ ├── service/ │ │ └── storage/ ││ │ ├── notification/ ││ │ └── common/ │ ├── exception/ │ ├── response/ │ └── validation/ │ └── src/main/resources/
├── application.yml └── db/migration/ This is a starting structure. We should refine it as the application grows.

12.2 Frontend text connectly-frontend/ │ ├── public/ │ ├── src/ │ ├── assets/ ││ │ ├── components/ │ │ ├── common/ │ │ ├── chat/ │ │ ├── user/ │ │ └── requests/ ││ │ ├── pages/ │ │ ├── Login.jsx │ │ ├── Register.jsx │ │ ├── Home.jsx │ │ └── Profile.jsx ││ │ ├── layouts/ ││ │ ├── services/ │ │ ├── api.js │ │ ├── authService.js │ │ ├── userService.js │ │ └── chatService.js ││ │ ├── hooks/

││ │ ├── context/ ││ │ ├── websocket/ ││ │ ├── utils/ ││ │ ├── App.jsx │ └── main.jsx │ └── package.json
13. DEVELOPMENT ROADMAP Development must be incremental.

PHASE 0: Programming and Technical Foundation
 Learn or revise:
• Java fundamentals. • OOP. • SQL. • HTTP. • REST. • Git. • Maven. • Spring Boot fundamentals. • React fundamentals. Deliverable: A clear understanding of the tools and technologies before implementation.

PHASE 1: Architecture and Environment
 Learn: • Client-server architecture. • Three-tier architecture.

• Modular monolith. • Database design. • Spring Boot project structure. • React project structure. • Maven dependencies. • Environment configuration. Implement: • Create GitHub repository. • Generate Spring Boot project. • Create React project. • Install PostgreSQL. • Connect Spring Boot to PostgreSQL. • Verify basic frontend/backend communication. Deliverable: A working development environment.

PHASE 2: Authentication
 Learn: • Authentication versus authorization. • Password hashing. • Spring Security. • JWT. • Security filters. • Protected endpoints. • React protected routes. Implement: • Registration. • Login. • Token handling. • Logout. • Protected profile endpoint. Deliverable:

Users can securely register and log in.

PHASE 3: User Profiles and Search
 Learn:
• Entity relationships. • JPA repositories. • DTOs. • Query methods. • Pagination. • React forms. • API integration. Implement: • Profile retrieval. • Profile update. • Username search. • Search results. Deliverable: Users can discover other users.

PHASE 4: Chat Requests
 Learn: • Business rules. • State transitions. • Database transactions. • Foreign key relationships. • Authorization. Implement: • Create chat request. • Retrieve received requests. • Retrieve sent requests. • Accept requests. • Reject requests. • Prevent duplicate requests.

Deliverable: A working privacy-first request workflow.

PHASE 5: Conversation Management
 Learn:
• Many-to-many relationships. • Conversation participants. • Transaction boundaries. • Database constraints. • Query optimization. Implement: • Conversation creation. • Participant management. • Conversation list. • Conversation authorization. Deliverable: Users can access accepted conversations.

PHASE 6: Real-Time Text Messaging
 Learn: • HTTP versus WebSocket. • WebSocket handshake. • STOMP. • Message brokers. • Subscriptions. • Publishers. • Asynchronous events. • Connection lifecycle. Implement: • Authenticated WebSocket connection. • Message sending. • Message persistence. • Recipient delivery.

• Message history. • Reconnection handling. Deliverable: Working real-time one-to-one messaging.

PHASE 7: Messaging Improvements
 Learn: • Acknowledgement patterns. • Event synchronization. • Message ordering. • Unread state management. • Presence limitations. Implement: • Delivery receipts. • Read receipts. • Typing indicators. • Online/offline status. • Unread message counts. Deliverable: A more complete messaging experience.

PHASE 8: Media Sharing
 Learn: • Multipart requests. • File handling. • MIME types. • Object storage. • File security. • Streaming. Implement: • Image uploads. • Video uploads. • Media metadata.

• Media retrieval. • Image previews. • Video playback. Deliverable: Users can exchange images and videos.

PHASE 9: Testing and Deployment
 Learn: • Unit testing. • Integration testing. • API testing. • Frontend testing. • Docker. • Environment variables. • Deployment. • Logging. • Monitoring. Implement: • Backend tests. • Frontend tests. • End-to-end scenarios. • Docker configuration. • Deployment. • Production configuration. Deliverable: A deployed and demonstrable application.
14. TESTING STRATEGY Testing must be part of every milestone. Authentication Tests
• Valid registration. • Duplicate username.

• Duplicate email. • Invalid login. • Incorrect password. • Expired token. • Unauthorized endpoint access. Chat Request Tests • Send request. • Duplicate request. • Accept request. • Reject request. • Cancel request. • Unauthorized acceptance. • Blocked-user request. Messaging Tests • Send text message. • Retrieve message history. • Unauthorized conversation access. • Message persistence. • Offline recipient. • Reconnection. • Duplicate message handling. Media Tests • Valid image. • Valid video. • Invalid file type. • Oversized file. • Unauthorized media retrieval. • Failed upload. Integration Tests Test complete workflows. Example:

User A registers → User B registers → User A searches for User B → User A sends request → User B accepts → User A sends a message → User B receives the message instantly.
This is one of the most important end-to-end tests.

15. FREE DEVELOPMENT TOOLS Recommended tools:

Tool

Purpose

IntelliJ IDEA Community or another Java IDE Backend

Visual Studio Code

Frontend

PostgreSQL

Database

pgAdmin

Database management

Postman

API testing

Git

Version control

GitHub

Repository

Docker

Containerization

Excalidraw

Architecture diagrams

JUnit

Backend tests

Mockito

Mocking

React Testing Library

Frontend tests

Prefer open-source and free-tier services.
Always verify current hosting limits before selecting a deployment provider.
Do not design the application around a paid third-party service when a free local development alternative is sufficient.

16. IMPORTANT ENGINEERING DECISIONS 1. Use Spring Boot rather than combining Spring Boot and Django. 2. Use React for the frontend. 3. Use PostgreSQL as the primary database. 4. Use REST for standard application operations. 5. Use WebSocket/STOMP for real-time events.

6. Use a modular monolith instead of microservices. 7. Store media outside PostgreSQL. 8. Use database transactions for critical business operations. 9. Enforce authorization in the backend. 10. Add Redis only when there is a real requirement. 11. Implement security from the beginning. 12. Introduce end-to-end encryption as a separate advanced milestone. 13. Keep the MVP focused on one-to-one messaging.
17. FUTURE ENHANCEMENTS These are deliberately excluded from the initial MVP.
• Group chats. • Voice messages. • Message editing. • Message deletion. • Message reactions. • Message search. • Push notifications. • Multiple device support. • End-to-end encryption. • Voice and video calls. • Advanced notification preferences. • Message forwarding. • File sharing beyond images and videos. Do not start these features until the core messaging experience is reliable.
18. PROJECT LEARNING CHECKLIST Use this checklist to track your progress. Foundation
• Understand client-server architecture. • Revise Java OOP.

• Understand HTTP and REST. • Revise SQL. • Understand Spring Boot. • Understand React. • Set up Git and GitHub. Backend • Understand Dependency Injection. • Understand Controller-Service-Repository. • Understand DTOs. • Understand JPA. • Understand database relationships. • Understand Spring Security. • Understand JWT. • Understand transactions. Frontend • Understand React components. • Understand props and state. • Understand hooks. • Understand routing. • Understand API integration. • Understand state management. Real-Time Communication • Understand WebSocket. • Understand STOMP. • Understand the handshake. • Understand subscriptions. • Understand message delivery. • Understand reconnection. • Understand offline message retrieval. Production • Understand testing.

• Understand Docker. • Understand environment configuration. • Understand deployment. • Understand logging. • Understand basic monitoring.
19. FINAL DEVELOPMENT AGREEMENT The objective is not to finish Connectly as quickly as possible. The objective is to become capable of designing, implementing, testing, debugging, and explaining a real-world software application. For every feature, the developer should eventually be able to answer:
1. What problem does this feature solve? 2. Why did we choose this technology? 3. How does the implementation work? 4. How does data flow through the application? 5. What happens when an error occurs? 6. How is the feature tested? 7. What security considerations exist? 8. What alternatives were considered? 9. How could this feature be improved? Definition of success: I should be able to explain Connectly from the database level to the user interface, understand how its components communicate, independently debug problems, and confidently discuss its architecture in a technical interview. The project must be a learning journey as much as it is a software development exercise.
END OF PROJECT BLUEPRINT Project: Connectly Development Philosophy: Understand First, Implement Second.
