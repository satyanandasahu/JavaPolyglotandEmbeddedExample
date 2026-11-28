FROM eclipse-temurin:26-jdk
WORKDIR /app

# Cached once unless OS/Python build packages change
RUN apt-get update && apt-get install -y --no-install-recommends \
        python3 \
        python3-pip \
        python3-dev \
        python3-numpy \
        python3-setuptools \
        build-essential \
    && rm -rf /var/lib/apt/lists/*

# Cached once unless jep version changes
RUN pip3 install --no-cache-dir --break-system-packages --no-build-isolation jep==4.4.0

# Only this layer rebuilds when you update the JAR in target/
COPY target/jep-pricing-engine-1.0.0-SNAPSHOT.jar /app/jep-pricing-engine-1.0.0-SNAPSHOT.jar

CMD ["sh", "-c", "JEP_DIR=$(python3 -c 'import sysconfig, os; p = os.path.join(sysconfig.get_path(\"purelib\"), \"jep\"); print(p if os.path.isdir(p) else os.path.join(sysconfig.get_path(\"platlib\"), \"jep\"))') && exec java -Djava.library.path=\"$JEP_DIR\" -cp /app/jep-pricing-engine-1.0.0-SNAPSHOT.jar com.example.pricing.PricingEngine"]