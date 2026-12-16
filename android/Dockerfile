FROM --platform=$BUILDPLATFORM debian:bookworm-slim AS tools
RUN apt-get update && apt-get install -y --no-install-recommends openjdk-17-jdk-headless aapt apksigner zipalign curl ca-certificates unzip zip && rm -rf /var/lib/apt/lists/*
WORKDIR /tools
RUN curl -fsSL --retry 3 https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.7.18/r8-8.7.18.jar -o r8.jar
WORKDIR /tmp/build
RUN echo '58366f77067207c39a17d469de7b05701d2877212a9c55201bcb0af43e59e903  /tools/r8.jar' | sha256sum -c -
RUN curl -fsSL --retry 3 https://dl.google.com/android/repository/platform-37.0_r02.zip -o sdk.zip && unzip -p sdk.zip '*/android.jar' > /tools/android37.jar && rm sdk.zip && sha256sum /tools/android37.jar
RUN echo 'bf1b4387cc7ca94fc6ef684f040d9d16fbf16248e181819f020736ea2053f177  /tools/android37.jar' | sha256sum -c -
COPY kotlin-tools.sh /tools/
RUN sh /tools/kotlin-tools.sh /kt
FROM tools AS downloads
RUN curl -fsSL --retry 3 https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/9.1.0-14792394/aapt2-9.1.0-14792394-linux.jar -o a.jar && \
    echo 'e7ae17af6e4093c771243e82d66462353de87befaac206bfb43e557ac1c34440  a.jar' | sha256sum -c - && \
    unzip -j a.jar aapt2 -d /tools && chmod +x /tools/aapt2
FROM debian:bookworm-slim AS resources
COPY --from=downloads /tools/aapt2 /tools/android37.jar /tools/
