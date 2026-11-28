# Jep Pricing Engine

A small Java command-line application that calculates an order discount by running a **user-supplied Python rule script** through [Jep](https://github.com/ninia/jep) (Java Embedded Python), which embeds the real **CPython** interpreter inside the JVM.

You paste a Python script, and the engine runs it against an order total and an item count. The script sets a variable called `discount`, which the engine reads back.

---

## Table of Contents

1. [How it works](#how-it-works)
2. [Prerequisites](#prerequisites)
3. [Project structure](#project-structure)
4. [Build](#build)
5. [Run](#run)
6. [Writing rule scripts](#writing-rule-scripts)
7. [Docker](#docker)
8. [Troubleshooting](#troubleshooting)
9. [Jep vs GraalVM](#jep-vs-graalvm)
10. [Security note](#security-note)

---

## How it works

1. The app prompts for a Python rule script, ended by a line containing only `END`.
2. It creates a Jep `SharedInterpreter` and sets three Python variables:

   | Variable      | Python type | Value                  |
   |---------------|-------------|------------------------|
   | `order_total` | `float`     | `4500.0`               |
   | `item_count`  | `int`       | `6`                    |
   | `discount`    | `float`     | `0.0` (default)        |

3. It runs the script with `interp.exec(...)`. `exec` returns nothing, so the script must **assign** `discount`.
4. It reads `discount` back. If the value is not a number, it throws an `IllegalStateException`.
5. It prints the order total, discount, and final price (`order_total - discount`).

Because `discount` is pre-set to `0.0`, a script that never assigns it simply gives a discount of `0.00`.

---

## Prerequisites

| Requirement | Version | Notes |
|---|---|---|
| JDK | **26** | Set in `pom.xml` (`maven.compiler.source/target`) and in the Docker base image `eclipse-temurin:26-jdk` |
| Maven | 3.9 or newer | To build the shaded jar |
| CPython | 3.x with headers (`python3-dev`) | Jep drives the real CPython installed on the machine |
| Jep (Python package) | **4.4.0** | Installed with `pip`. Provides the native library |
| C compiler | `build-essential` (gcc, make) | Needed because Jep is built from source by `pip` |
| Docker | Any recent version | Only for the container workflow |

### Jep has two parts, and their versions must match

| Part | Where | Version in this project |
|---|---|---|
| Java library | Maven dependency in `pom.xml` | `4.4.0` |
| Native library + Python package | `pip install jep==...` | `4.4.0` |

If the Java jar and the native library come from different Jep versions, loading Jep can fail. Keep both identical.

### Clean-ups for `pom.xml`

- The `<jep.version>` property is set to `4.2.2` but never used, while the dependency hard-codes `4.4.0`. Use the property so there is a single source of truth:

  ```xml
  <jep.version>4.4.0</jep.version>
  ...
  <version>${jep.version}</version>
  ```

- The dependency uses `groupId` `org.ninia`. If you ever see a resolution failure, check the current coordinates on [Maven Central](https://central.sonatype.com/) / the [Jep project](https://github.com/ninia/jep). I recall the published group id being `black.ninia`, but I couldn't verify that here.

---

## Project structure

```
.
├── Dockerfile
├── pom.xml
├── README.md
└── src/main/java/com/example/pricing/PricingEngine.java
```

The main class is `com.example.pricing.PricingEngine`.

---

## Build

```bash
mvn clean package
```

The `maven-shade-plugin` produces a single "fat" jar that includes the Jep Java classes and sets the main class:

```
target/jep-pricing-engine-1.0.0-SNAPSHOT.jar
```

---

## Run

### Locally

Jep needs to find its native library, so point `java.library.path` at the folder where `pip` installed it.

1. Install Python, headers, and Jep (Debian/Ubuntu example):

   ```bash
   sudo apt-get install -y python3 python3-pip python3-dev python3-setuptools build-essential
   pip3 install --break-system-packages --no-build-isolation jep==4.4.0
   ```

   Use a virtual environment instead if you prefer to avoid `--break-system-packages`.

2. Find the Jep folder and run:

   ```bash
   JEP_DIR=$(python3 -c 'import sysconfig, os; p = os.path.join(sysconfig.get_path("purelib"), "jep"); print(p if os.path.isdir(p) else os.path.join(sysconfig.get_path("platlib"), "jep"))')

   java -Djava.library.path="$JEP_DIR" \
        -cp target/jep-pricing-engine-1.0.0-SNAPSHOT.jar \
        com.example.pricing.PricingEngine
   ```

### Example session

```
Available variables in Python: order_total (4500.0), item_count (6), discount (default 0.0)
Enter your Python rule script setting 'discount' (end with 'END' on its own line):
if item_count >= 5 and order_total > 2000:
    discount = order_total * 0.10
END
Order Total: 4500.00
Discount:    450.00
Final Price: 4050.00
```
### Docker Execution
 ```bash
1. mvn clean package 
2. docker build -t jep-pricing-engine . 
3. docker run --rm -i jep-pricing-engine
 ```
---

## Writing rule scripts

Rules for your script:

- It is **plain Python**, run as a block of statements.
- It must **assign a number to `discount`**. A trailing bare expression like `discount` is not needed and is not used.
- It can read `order_total` and `item_count`.
- End your input with a line containing only `END`.

### Examples

Discount of 10% for large orders:

```python
if item_count >= 5 and order_total > 2000:
    discount = order_total * 0.10
```

Tiered discount:

```python
if order_total > 5000:
    discount = order_total * 0.15
elif order_total > 2000:
    discount = order_total * 0.10
elif item_count >= 10:
    discount = order_total * 0.05
```

Using a Python library (needs it installed in the same Python that Jep uses, such as `numpy` in the Docker image):

```python
import numpy as np
discount = float(np.clip(order_total * 0.10, 0, 500))
```

### Errors you may see from a script

| Message | Meaning |
|---|---|
| `Rule script must set numeric variable 'discount', got: ...` | `discount` was set to something that is not a number (for example `None` or a string) |
| A Python traceback wrapped in a `jep.JepException` | Syntax error or runtime error in your script |

---

## Docker

The provided `Dockerfile`:

- starts from `eclipse-temurin:26-jdk`
- installs Python 3, `pip`, headers, `numpy`, `setuptools`, and a C toolchain
- installs `jep==4.4.0` with pip (the native library)
- copies the shaded jar
- at startup, locates the pip-installed Jep folder and runs the app with `-Djava.library.path` set to it

### Build and run

```bash
mvn clean package
docker build -t jep-pricing-engine .
docker run -i --rm jep-pricing-engine
```

**The `-i` flag is required**, because the app reads the script from standard input.

Rebuild the jar (`mvn clean package`) **and** the image (`docker build`) after changing code. The image layers are ordered so that only the jar layer rebuilds when you update code, so the Python and Jep installs stay cached.

You can also pipe a script in:

```bash
printf 'if item_count >= 5 and order_total > 2000:\n    discount = order_total * 0.10\nEND\n' \
  | docker run -i --rm jep-pricing-engine
```

---

## Troubleshooting

| Problem | Likely cause | Fix |
|---|---|---|
| `UnsatisfiedLinkError: no jep in java.library.path` | The JVM can't find the native Jep library | Pass `-Djava.library.path` pointing at the folder where `pip` installed `jep` (the Docker `CMD` computes this automatically) |
| Errors on startup about a version mismatch or failing to initialize | Maven Jep version differs from the `pip` Jep version | Make both `4.4.0` (or both the same version) |
| `pip install jep` fails to build | Missing compiler or Python headers | Install `build-essential`, `python3-dev`, and `python3-setuptools` |
| `error: externally-managed-environment` | Newer Debian/Ubuntu Python blocks system-wide pip | Use `--break-system-packages` (as in the Dockerfile) or a virtual environment |
| `ModuleNotFoundError` inside a script | The package isn't installed in the Python that Jep uses | Install it with `pip3` in the same environment (or add it to the Dockerfile) |
| Discount is always `0.00` | The script never assigned `discount` | Assign `discount = ...` in the script |
| Container exits immediately | Missing `-i` | `docker run -i --rm jep-pricing-engine` |
| Warnings about restricted/native access on newer JDKs | JDK restricts native library loading | If you see them, add `--enable-native-access=ALL-UNNAMED` before `-cp`/`-jar` |

---

## Jep vs GraalVM

This project is a Jep-based counterpart to the GraalVM Polyglot version.

| | **Jep (this project)** | **GraalVM Polyglot** |
|---|---|---|
| Python | Real CPython (native) | GraalPy (runs on the JVM) |
| Result | Script **assigns** `discount`, Java reads it | Script's **last expression** is the result |
| Languages | Python only | Ruby, Python, JavaScript, ... |
| Python packages | Anything that works on CPython (numpy, etc.) | Limited for native C extensions |
| Setup | Needs Python, compiler, and native Jep install | Maven dependencies only |
| Sandboxing | None | Configurable |

---

## Security note

Jep gives scripts the **full power of CPython** inside your JVM process. A rule script can read files, open network connections, run system commands, and call into Java, and there is no sandbox. A bad script can also crash the whole process.

**Only run scripts from trusted sources.** If scripts come from untrusted users, don't use this approach as-is. Use a sandboxed engine (such as GraalVM with restricted access) or run each script in an isolated, resource-limited container.
