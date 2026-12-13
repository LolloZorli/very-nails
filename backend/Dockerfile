FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml settings.xml ./
RUN for attempt in 1 2 3 4 5; do \
      mvn -B -ntp -s settings.xml dependency:go-offline && break; \
      if [ "$attempt" -eq 5 ]; then exit 1; fi; \
      sleep $((attempt * 10)); \
    done
COPY src ./src
RUN for attempt in 1 2 3 4 5; do \
      mvn -B -ntp -s settings.xml -DskipTests package && break; \
      if [ "$attempt" -eq 5 ]; then exit 1; fi; \
      sleep $((attempt * 10)); \
    done

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/target/app.jar app.jar
RUN addgroup -S app && adduser -S app -G app
USER app
ENV JAVA_TOOL_OPTIONS="-Xmx320m -XX:+UseSerialGC" TZ=Europe/Rome
EXPOSE 10000
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
  CMD wget -q -O /dev/null http://127.0.0.1:10000/api/catalog || exit 1
CMD ["java","-jar","app.jar"]
