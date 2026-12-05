# =============================================================================
# Middle tier image: Spring Boot REST API.
# Two stages: a big JDK image compiles the app, a small JRE image runs it.
# =============================================================================

# ---- Stage 1: build the jar with the Maven wrapper -------------------------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# Copy only the build files first and download dependencies. Docker caches
# this layer, so later builds skip the download unless pom.xml changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Now the source code. Tests run in CI and with ./mvnw test, so skip them here.
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/contacts-api-*.jar app.jar

# ---- Stage 2: the runtime image (no compiler, no Maven, no source) ---------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
# Run as a normal user, not root.
RUN addgroup -S app && adduser -S app -G app
USER app
COPY --from=build /workspace/app.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
