# ==============================================================
#  IndustrialSense — sensor-api container image
# ==============================================================
#  Multi-stage build: compile the full Maven reactor (sensor-simulator
#  + sensor-api) inside a JDK 25 image (no official Maven+JDK25 image
#  exists yet, so Maven is installed manually), then run the packaged
#  Spring Boot jar on a slim JRE. Build context must be the repo root
#  (see docker-compose.yml) so this stage can see the parent pom and
#  the sensor-simulator module sensor-api depends on.
#
#  Maven is fetched with a tiny inline Java program (JDK's own
#  HttpClient) rather than curl/wget + apt-get: this image's apt mirror
#  is unreliable in some network environments, and the JDK we already
#  have is sufficient to fetch one zip file.
# ==============================================================

FROM eclipse-temurin:25-jdk AS builder

ARG MAVEN_VERSION=3.9.9

COPY <<'EOF' /tmp/Download.java
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;

public class Download {
    public static void main(String[] args) throws Exception {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(args[0])).build();
        HttpResponse<Path> response = client.send(request,
                HttpResponse.BodyHandlers.ofFile(Path.of(args[1])));
        if (response.statusCode() != 200) {
            throw new RuntimeException("Download failed: HTTP " + response.statusCode());
        }
    }
}
EOF

RUN java /tmp/Download.java \
        "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/${MAVEN_VERSION}/apache-maven-${MAVEN_VERSION}-bin.tar.gz" \
        /tmp/maven.tar.gz \
    && tar -xzf /tmp/maven.tar.gz -C /opt \
    && ln -s "/opt/apache-maven-${MAVEN_VERSION}/bin/mvn" /usr/local/bin/mvn \
    && rm /tmp/maven.tar.gz /tmp/Download.java

WORKDIR /build
COPY pom.xml .
COPY sensor-simulator sensor-simulator
COPY sensor-api sensor-api
RUN mvn -q -pl sensor-simulator,sensor-api -am clean package -DskipTests

# ---- Runtime ----
FROM eclipse-temurin:25-jre

RUN useradd --system --no-create-home appuser

WORKDIR /app
COPY --from=builder /build/sensor-api/target/sensor-api-*.jar app.jar
USER appuser

EXPOSE 8081
# Plain TCP liveness check (bash's /dev/tcp) — avoids depending on curl/wget
# being present in the runtime image.
HEALTHCHECK --interval=10s --timeout=5s --start-period=30s --retries=5 \
    CMD bash -c '</dev/tcp/localhost/8081' || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
