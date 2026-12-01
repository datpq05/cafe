# Build từ thư mục gốc repo vì migration nằm ở database/migrations.
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src/cafe-be
COPY cafe-be/.mvn .mvn
COPY cafe-be/mvnw cafe-be/pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY database/migrations /src/database/migrations
COPY cafe-be/src src
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 10001 app
USER app
COPY --from=build /src/cafe-be/target/cafe-be-*.jar /app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app.jar"]
