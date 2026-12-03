FROM scratch AS deps
ADD --checksum=sha256:dd0ce1b55a3ed2080cb70f9c655850cda86c206862310009dcb5e5c95265a5e0 https://repo.maven.apache.org/maven2/com/google/code/gson/gson/2.13.2/gson-2.13.2.jar /lib/gson.jar
ADD --checksum=sha256:2a32a9dcbc42d67a50ad3a0de5efd102c8d2be46720045f2cbd6689f160ab7c7 https://repo.maven.apache.org/maven2/org/postgresql/postgresql/42.7.8/postgresql-42.7.8.jar /lib/postgresql.jar

FROM eclipse-temurin:21-jdk-alpine AS jdk

FROM alpine:3.23 AS build
RUN --mount=from=jdk,target=/toolchain --mount=type=bind,target=/src --mount=from=deps,source=/lib,target=/deps \
    mkdir -p /out/classes /out/lib && cp /deps/*.jar /out/lib/ && chmod 644 /out/lib/*.jar && \
    LD_LIBRARY_PATH=/toolchain/usr/lib:/toolchain/lib /toolchain/opt/java/openjdk/bin/javac -encoding UTF-8 -cp '/out/lib/*' -d /out/classes /src/services/common/*.java /src/services/catalog/*.java

FROM alpine:3.23 AS runtime
RUN --mount=from=jdk,target=/toolchain \
    PATH=/toolchain/usr/bin:$PATH LD_LIBRARY_PATH=/toolchain/usr/lib:/toolchain/lib /toolchain/opt/java/openjdk/bin/jlink \
    --add-modules java.net.http,jdk.httpserver,java.sql,java.management,java.naming,java.security.jgss,jdk.security.auth,jdk.unsupported \
    --strip-debug --no-header-files --no-man-pages --output /runtime && \
    cp -L /toolchain/usr/lib/libstdc++.so.6 /toolchain/usr/lib/libgcc_s.so.1 /runtime/lib/

FROM runtime
ENV LD_LIBRARY_PATH=/runtime/lib
COPY --from=build /out/ /app/
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["/runtime/bin/java", "-cp", "/app/classes:/app/lib/*", "Catalog"]
