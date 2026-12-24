FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .
COPY docker-settings.xml /root/.m2/settings.xml

RUN mvn -s /root/.m2/settings.xml dependency:go-offline -B

COPY src ./src

RUN mvn -s /root/.m2/settings.xml clean package -DskipTests -B

FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/Hr-Stack.jar app.jar

EXPOSE 10000

ENTRYPOINT ["java","-jar","app.jar"]