FROM ghcr.io/graalvm/jdk-community:25.0.2
 WORKDIR /app
    COPY target/graalpy-pricing-engine-1.0.0-SNAPSHOT.jar /app/graalpy-pricing-engine-1.0.0-SNAPSHOT.jar
	COPY target/lib/ /app/lib/
   	CMD ["java", "-jar", "graalpy-pricing-engine-1.0.0-SNAPSHOT.jar"]