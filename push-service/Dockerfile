FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/push-service-1.0.0.jar app.jar
EXPOSE 8005
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
