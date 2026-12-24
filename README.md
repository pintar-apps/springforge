<div align="center">

<h1>Springforge</h1>

**A modular backend built with Java 21 and Spring Boot**

Springforge is a backend project consisting of two independent Spring Boot applications: **Core** and **Auth**. Together, they provide project management, user authentication, authorization, and secure communication using JWT

</div>

## Features

### Auth
- User registration and login
- Username and email authentication
- RSA signed JWT access tokens (RS256)
- JWKS endpoint for public key distribution
- Refresh token management and revocation
- BCrypt password hashing
- Multiple roles per user
- CSRF protection

### Core
- User profile retrieval
- Project creation and management
- Retrieve all projects belonging to the authenticated user
- Project ownership validation
- JWT authentication using Auth JWKS

## Technology Stack

- Java 21
- Spring Boot 4.2.1
- Spring Security
- Spring Data JPA
- Spring Web MVC
- Spring Validation
- Spring OAuth2 Resource Server
- JWT / RSA / JWKS
- MariaDB
- Flyway
- Gradle 9.9.4

## Getting Started

### Requirements

- Java 21
- MariaDB/MySQL

### 1. Clone the repository

```bash
git clone https://github.com/pintar-apps/springforge.git
cd springforge
```

### 2. Create databases and users

Execute the following SQL commands in MariaDB/MySQL

```sql
-- =========================================
-- DATABASES
-- =========================================
CREATE DATABASE springforge_auth
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

CREATE DATABASE springforge_core
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- =========================================
-- AUTH RUNTIME USER
-- =========================================
CREATE USER 'springforge_auth'@'%'
IDENTIFIED BY 'password';

GRANT SELECT, INSERT, UPDATE, DELETE
ON springforge_auth.*
TO 'springforge_auth'@'%';

-- =========================================
-- AUTH MIGRATION USER
-- =========================================
CREATE USER 'springforge_auth_migration'@'%'
IDENTIFIED BY 'password';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX
ON springforge_auth.*
TO 'springforge_auth_migration'@'%';

-- =========================================
-- CORE RUNTIME USER
-- =========================================
CREATE USER 'springforge_core'@'%'
IDENTIFIED BY 'password';

GRANT SELECT, INSERT, UPDATE, DELETE
ON springforge_core.*
TO 'springforge_core'@'%';

-- =========================================
-- CORE MIGRATION USER
-- =========================================
CREATE USER 'springforge_core_migration'@'%'
IDENTIFIED BY 'password';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX
ON springforge_core.*
TO 'springforge_core_migration'@'%';

-- =========================================
-- VERIFY PRIVILEGES
-- =========================================
SHOW GRANTS FOR 'springforge_auth'@'%';
SHOW GRANTS FOR 'springforge_auth_migration'@'%';

SHOW GRANTS FOR 'springforge_core'@'%';
SHOW GRANTS FOR 'springforge_core_migration'@'%';

FLUSH PRIVILEGES;
```

### 3. Run the applications

Start **Auth** first:

```bash
./gradlew :auth:bootRun
```

Then start **Core** in another terminal:

```bash
./gradlew :core:bootRun
```

Use `./gradlew`.

| Application | URL |
|---|---|
| Auth | http://localhost:8082 |
| Core | http://localhost:8081 |

Flyway automatically applies database migrations during startup. Auth also initializes its RSA keys in `./data/keys/` when needed.

### 4. Health checks

| Application | Endpoint |
|---|---|
| Auth | `GET /actuator/health` |
| Core | `GET /actuator/health` |

## API Overview

### Auth API

Base URL: `http://localhost:8082`

All JSON requests use `Content-Type: application/json`.

#### CSRF Token

`GET /api/v1/auth/csrf`

Returns the CSRF token required for protected state changing requests.

Example response:

```json
{
  "headerName": "X-XSRF-TOKEN",
  "parameterName": "_csrf",
  "token": "<csrf-token>"
}
```

#### Register

`POST /api/v1/auth/register`

Request body:

```json
{
  "username": "john.doe",
  "email": "john@example.com",
  "password": "SecurePassword123!"
}
```

| Field | Type | Validation |
|---|---|---|
| username | String | Required, 3–50 characters; letters, numbers, `.`, `_`, `-` |
| email | String | Required, valid email, max. 255 characters |
| password | String | Required, 12–72 characters |

Response: `201 Created`

```json
{
  "id": "user-uuid",
  "username": "john.doe",
  "email": "john@example.com",
  "roles": ["USER"],
  "enabled": true,
  "createdAt": "2026-12-20T12:00:00Z"
}
```

#### Login

`POST /api/v1/auth/login`

Request body:

```json
{
  "identifier": "john.doe",
  "password": "SecurePassword123!"
}
```

| Field | Type | Validation |
|---|---|---|
| identifier | String | Required, username or email, max. 255 characters |
| password | String | Required, max. 72 characters |

Response: `200 OK`

```json
{
  "accessToken": "<jwt-access-token>",
  "tokenType": "Bearer",
  "expiresIn": 600,
  "user": {
    "id": "user-uuid",
    "username": "john.doe",
    "email": "john@example.com",
    "roles": ["USER"],
    "enabled": true,
    "createdAt": "2026-12-20T12:00:00Z"
  }
}
```

The response also sets an HTTP only refresh token cookie named `REFRESH`.

#### Refresh Token

`POST /api/v1/auth/refresh`

Request body: None.

Cookie: `REFRESH`

Returns a new access token and refresh token cookie.

Response: `200 OK` with the same response structure as Login.

#### Logout

`POST /api/v1/auth/logout`

Request body: None.

Cookie: `REFRESH`

Revokes the refresh token and clears the refresh token cookie.

Response: `204 No Content`.

#### JWKS

`GET /.well-known/jwks.json`

Returns the public RSA keys used to verify JWT signatures.

No request body required.

### Core API

Base URL: `http://localhost:8081`

All Core API endpoints require a valid access token:

```http
Authorization: Bearer <access-token>
```

#### Get Current User

`GET /api/v1/core/me`

Request body: None.

Response: `200 OK`

```json
{
  "id": "user-uuid",
  "username": "john.doe",
  "email": "john@example.com",
  "roles": ["USER"]
}
```

#### Get All Projects

`GET /api/v1/core/projects`

Request body: None.

Returns all projects belonging to the authenticated user.

Response: `200 OK`

```json
[
  {
    "id": "project-uuid",
    "name": "My Project",
    "description": "Project description",
    "createdAt": "2026-12-20T12:00:00Z",
    "updatedAt": "2026-12-20T12:00:00Z"
  }
]
```

#### Get Project

`GET /api/v1/core/projects/{id}`

Path parameter:

| Parameter | Type | Description |
|---|---|---|
| id | UUID | Project identifier |

Request body: None.

Response: `200 OK` with a single project object.

#### Create Project

`POST /api/v1/core/projects`

Request body:

```json
{
  "name": "My Project",
  "description": "Project description"
}
```

| Field | Type | Validation |
|---|---|---|
| name | String | Required, max. 100 characters |
| description | String | Optional, max. 500 characters |

Response: `201 Created` with a project object.

#### Update Project

`PUT /api/v1/core/projects/{id}`

Path parameter: `id` – project UUID.

Request body:

```json
{
  "name": "Updated Project",
  "description": "Updated description"
}
```

Uses the same validation rules as Create Project.

Response: `200 OK` with the updated project object.

#### Delete Project

`DELETE /api/v1/core/projects/{id}`

Path parameter: `id` – project UUID.

Request body: None.

Response: `204 No Content`.

> **Note:** Users can only access and manage projects they own. Refresh and logout require a refresh cookie and CSRF protection
## Building and Testing

Build the entire project:

```bash
./gradlew build
```

Run all tests:

```bash
./gradlew test
```

Build individual modules:

```bash
./gradlew :core:build
./gradlew :auth:build
```

Run individual module tests:

```bash
./gradlew :core:test
./gradlew :auth:test
```

## Security

- RS256 signed JWT access tokens
- JWKS-based public key verification
- BCrypt password hashing
- SHA-256 hashed refresh token storage
- HTTP-only refresh token cookies
- CSRF protection
- JWT-based access-token authentication
- Role-based authorization
- Project ownership validation
