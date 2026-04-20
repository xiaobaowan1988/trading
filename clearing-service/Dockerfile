FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/clearing-service-1.0.0.jar app.jar
EXPOSE 8003
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
