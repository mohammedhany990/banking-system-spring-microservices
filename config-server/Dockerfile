FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./pom.xml
COPY config-server/pom.xml ./config-server/pom.xml
COPY config-server/src ./config-server/src
RUN mvn -q -B -pl config-server -am -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/config-server/target/*.jar app.jar
EXPOSE 8889
ENTRYPOINT ["java", "-jar", "app.jar"]
