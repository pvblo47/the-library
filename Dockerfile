# Build the application with the project's pinned Gradle wrapper.
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace
COPY gradle/ gradle/
COPY gradlew settings.gradle build.gradle ./
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
# A temporary schema triggers protoc, gRPC and Java dependency downloads.
# Source edits reuse this layer. Clean removes generated warm-up files before compilation.
RUN mkdir -p src/main/proto && echo 'syntax = "proto3"; message Warmup {}' > src/main/proto/warmup.proto && ./gradlew --no-daemon installDist -x test && rm src/main/proto/warmup.proto
COPY src/ src/
RUN ./gradlew --offline --no-daemon clean installDist -x test

# Run the installed distribution on a JRE with a writable SQLite directory.
FROM eclipse-temurin:21-jre-noble AS runtime
WORKDIR /app
RUN groupadd --system library && useradd --system --gid library --home-dir /data library && install -d -m 0750 -o library -g library /data
COPY --from=build /workspace/build/install/library/ /app/
ENV DB_PATH=/data/database.db
ENV GRPC_BIND_HOST=0.0.0.0
EXPOSE 7070 50051
USER library
CMD ["/app/bin/library"]
