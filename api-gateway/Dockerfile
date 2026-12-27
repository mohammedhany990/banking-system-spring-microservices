FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./pom.xml
COPY admin/pom.xml ./admin/pom.xml
COPY customer/pom.xml ./customer/pom.xml
COPY account/pom.xml ./account/pom.xml
COPY transaction/pom.xml ./transaction/pom.xml
COPY user/pom.xml ./user/pom.xml
COPY loan/pom.xml ./loan/pom.xml
COPY card/pom.xml ./card/pom.xml
COPY notification/pom.xml ./notification/pom.xml
COPY api-gateway/pom.xml ./api-gateway/pom.xml
COPY eureka-server/pom.xml ./eureka-server/pom.xml
COPY config-server/pom.xml ./config-server/pom.xml
COPY contract/pom.xml ./contract/pom.xml
COPY security/pom.xml ./security/pom.xml
COPY api-gateway/src ./api-gateway/src
COPY contract/src ./contract/src
COPY security/src ./security/src
RUN mvn -q -B -pl api-gateway -am -DskipTests package
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/api-gateway/target/*.jar app.jar
EXPOSE 8888
ENTRYPOINT ["java", "-jar", "app.jar"]
