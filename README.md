# API Gateway

Single entry point for the microservices system built with Spring Cloud Gateway (WebFlux).

## How to Build and Start the Whole Stack

1. Place all three repositories in the same parent folder:
   ```text
    parent-folder/
        api-gateway-adv/
        user-service-adv/
        authentication-service-adv/
   ```

2. Create a `.env` file from `.env.example`:
   ```bash
   cp .env.example .env
   ```

3. Generate a 256-bit Base64 JWT secret and set the same value in `DOCKER_JWT_SECRET` (and `JWT_SECRET` for local runs) across all services (API Gateway, User Service, Authentication Service etc.):
   ```bash
   openssl rand -base64 32
   ```
   
4. Build images and start all services with one command:
   ```bash
   docker compose up --build -d
   ```

The gateway will be available at `http://localhost:8080`.

## Environment Variables
See `.env.example` for the full list:
- `SERVER_PORT`, `DOCKER_HOST_PORT` - gateway port (`8080`)
- `DOCKER_JWT_SECRET` - Base64-encoded 256-bit secret key for JWT verification
- `DOCKER_INTERNAL_SERVICE_SECRET` - shared secret for internal service calls (min 32 chars)
- `USER_DB_*`, `USER_REDIS_*` - PostgreSQL and Redis settings for User Service
- `AUTH_DB_*`, `JWT_ACCESS_EXPIRATION`, `JWT_REFRESH_EXPIRATION` - PostgreSQL and token TTL settings for Authentication Service
- `ADMIN_*` - initial admin user credentials