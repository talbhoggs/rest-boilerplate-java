#!/bin/zsh
# Selects the JDK used by this project. Keep in sync with the Java version in pom.xml.
JAVA_VERSION=17.0.18-amzn

sdk use java "$JAVA_VERSION" || { echo "Install it first: sdk install java $JAVA_VERSION"; return 1 2>/dev/null || exit 1; }
java -version
