FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/order-api-1.0.0.jar app.jar
EXPOSE 8002
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
