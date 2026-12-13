FROM debian:bookworm-slim
RUN apt-get update && apt-get install -y --no-install-recommends openjdk-17-jdk-headless aapt apksigner zipalign curl ca-certificates unzip zip && rm -rf /var/lib/apt/lists/*
WORKDIR /tools
RUN curl -fsSL --retry 3 https://dl.google.com/android/repository/platform-33-ext5_r01.zip -o p.zip && unzip -j p.zip '*/android.jar' && rm p.zip
RUN curl -fsSL --retry 3 https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.7.18/r8-8.7.18.jar -o r8.jar
WORKDIR /tmp/build
RUN echo '4fade8d5e04130bd8ccd74d5fec6c86b01ad75c3ee877ccc5d660255c4c78646  /tools/android.jar' | sha256sum -c - && \
    echo '58366f77067207c39a17d469de7b05701d2877212a9c55201bcb0af43e59e903  /tools/r8.jar' | sha256sum -c -
