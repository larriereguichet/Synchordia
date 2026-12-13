# build.Dockerfile: the toolchain that builds and tests Synchordia, run by bin/gradle.
# JDK 21 (the app's source and target level) and Google's command-line tools; Gradle's Android
# plugin downloads the SDK platform and build tools it needs into $ANDROID_HOME, a named volume
# seeded from this image (bin/gradle names it by this file's content), so they are fetched once
# per version of this file.
FROM eclipse-temurin:21-jdk-noble

ARG CMDLINE_TOOLS=17093898
ARG CMDLINE_TOOLS_SHA1=004febf4fc1c08a429c3a8bb9811ce5b48c69652
ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=$PATH:/opt/android-sdk/cmdline-tools/latest/bin:/opt/android-sdk/platform-tools

RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*
RUN curl -fsSL -o /tmp/tools.zip \
      "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS}_latest.zip" \
    && echo "${CMDLINE_TOOLS_SHA1}  /tmp/tools.zip" | sha1sum -c - \
    && mkdir -p "$ANDROID_HOME/cmdline-tools" \
    && unzip -q /tmp/tools.zip -d "$ANDROID_HOME/cmdline-tools" \
    && mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest" \
    && rm /tmp/tools.zip \
    && yes | sdkmanager --licenses > /dev/null \
    && sdkmanager "platform-tools" > /dev/null \
    && chmod -R a+rwX "$ANDROID_HOME"
# the Gradle home, a named volume seeded from here: writable by the calling user (bin/gradle)
RUN mkdir -p /gradle && chmod a+rwX /gradle
