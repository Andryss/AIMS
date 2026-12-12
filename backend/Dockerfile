FROM eclipse-temurin:17-jre

WORKDIR /app
RUN mkdir -p /app/storage && chown -R 10001:10001 /app
COPY --chown=10001:10001 target/*.jar /app/app.jar
USER 10001:10001
ENV AIMS_STORAGE_BASE_PATH=/app/storage
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
