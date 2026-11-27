# ---------- Backend image (Spring Boot) ----------
# Stage 1 "build": has the full JDK + Maven, compiles and packages the jar. Thrown away afterwards.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
# Cap Maven's memory so the build fits on a small server that's also running other apps.
ENV MAVEN_OPTS="-Xmx512m -XX:+UseSerialGC"
# Copy only the build files first: Docker caches this layer, so dependencies are re-downloaded
# only when pom.xml changes, not on every code change.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests \
 && java -Djarmode=layertools -jar target/minipay-0.1.0.jar extract --destination target/layers

# Stage 2 "runtime": only a JRE (no compiler, no Maven, no source) -> smaller and less to attack.
FROM eclipse-temurin:21-jre
WORKDIR /app
# Never run as root inside the container.
RUN groupadd --system --gid 10001 app && useradd --system --uid 10001 --gid app app
# Spring Boot "layers": libraries change rarely, our code often. Separate layers = fast pushes.
COPY --from=build /app/target/layers/dependencies/ ./
COPY --from=build /app/target/layers/spring-boot-loader/ ./
COPY --from=build /app/target/layers/snapshot-dependencies/ ./
COPY --from=build /app/target/layers/application/ ./
USER 10001
EXPOSE 8080
# Use up to 75% of the container's memory limit for the Java heap.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError" \
    SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
