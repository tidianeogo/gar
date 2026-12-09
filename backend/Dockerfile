# --- construction (sur l'architecture de la machine de build : le résultat est indépendant du processeur)
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# --- exécution
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd -r -u 1001 gar
COPY --from=build /src/target/gar-backend.jar app.jar
USER gar
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
