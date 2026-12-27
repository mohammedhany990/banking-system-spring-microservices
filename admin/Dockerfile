FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./pom.xml
COPY admin/pom.xml ./admin/pom.xml
COPY contract/pom.xml ./contract/pom.xml
COPY security/pom.xml ./security/pom.xml
COPY admin/src ./admin/src
COPY contract/src ./contract/src
COPY security/src ./security/src
RUN mvn -q -B -pl admin -am -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/admin/target/*.jar app.jar
EXPOSE 8088
ENTRYPOINT ["java", "-jar", "app.jar"]
