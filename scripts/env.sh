# VOID — build environment. Source it:  . scripts/env.sh
# Project-local: changes nothing global. JDK 17 is keg-only (brew openjdk@17) so JDK 25 stays the default elsewhere.
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$PATH"
