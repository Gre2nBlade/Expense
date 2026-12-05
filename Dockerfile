FROM eclipse-temurin:21-jdk-alpine
WORKDIR /app
COPY api /app/api
COPY web /app/web
RUN mkdir -p /app/classes \
    && find /app/api -name '*.java' -print \
    && javac -encoding UTF-8 -cp "/app/api/lib/*" -d /app/classes $(find /app/api -name '*.java')
EXPOSE 8080
CMD ["java", "-cp", "/app/api/lib/*:/app/classes", "ExpenseServer"]
