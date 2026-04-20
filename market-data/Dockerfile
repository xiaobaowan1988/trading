FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/market-data-1.0.0.jar app.jar
EXPOSE 8004
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
