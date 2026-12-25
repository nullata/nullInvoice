# Build stage
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY nullInvoice/pom.xml ./pom.xml
RUN mvn dependency:go-offline -B
COPY nullInvoice/src ./src
# The build reads it from the folder above the Maven project, as in the repo.
COPY VERSION /VERSION
RUN mvn clean package -DskipTests -B

# Runtime stage
FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
