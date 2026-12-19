FROM node:22-bookworm-slim AS ui
WORKDIR /ui
COPY connectly-frontend/package*.json ./
RUN npm ci
COPY connectly-frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
COPY connectly-backend/ ./
COPY --from=ui /ui/dist/ src/main/resources/static/
RUN sed -i 's/\r$//' mvnw && sh mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=render
EXPOSE 10000
ENTRYPOINT ["java","-XX:ActiveProcessorCount=2","-XX:+UseSerialGC","-Xmx220m","-Xss512k","-jar","app.jar"]
