FROM eclipse-temurin:25-jre
WORKDIR /app
COPY pdf-renderer/target/pdf-renderer-0.0.1-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8091
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
