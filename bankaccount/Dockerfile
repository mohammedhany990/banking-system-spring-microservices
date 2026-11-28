FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./pom.xml
COPY bankaccount/pom.xml ./bankaccount/pom.xml
COPY bankaccount/src ./bankaccount/src
RUN mvn -q -B -pl bankaccount -am -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/bankaccount/target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
