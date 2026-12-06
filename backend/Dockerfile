FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
RUN addgroup -S app && adduser -S app -G app
USER app
ENV JAVA_TOOL_OPTIONS="-Xmx320m -XX:+UseSerialGC" TZ=Europe/Rome
EXPOSE 10000
CMD ["java","-jar","app.jar"]
