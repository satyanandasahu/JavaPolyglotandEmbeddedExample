# Polyglot Pricing Engine

A small Java command-line application that calculates an order discount by running a **user-supplied rule script** written in **Ruby, Python, or JavaScript**, using the [GraalVM Polyglot API](https://www.graalvm.org/latest/reference-manual/embed-languages/).

You pick a language, paste a rule script, and the engine evaluates it against an order total and an item count. The script's final value is used as the discount.

---

## Table of Contents

1. [How it works](#how-it-works)
2. [Prerequisites](#prerequisites)
3. [Project structure](#project-structure)
4. [Build](#build)
5. [Run](#run)
6. [Writing rule scripts](#writing-rule-scripts)
7. [Docker](#docker)
8. [Troubleshooting and known warnings](#troubleshooting-and-known-warnings)
9. [Security note](#security-note)

---

## How it works

1. The app asks which language to use (`ruby`, `python`, `javascript`/`js`).
2. It asks for a rule script, ended by a line containing `END`.
3. It creates a GraalVM `Context` for that language and exposes two variables to the script:

   | Variable      | Type    | Default value |
   |---------------|---------|---------------|
   | `order_total` | double  | `4500.0`      |
   | `item_count`  | int     | `6`           |

4. The value of the **last expression** in the script is returned as the discount.
5. The app prints the order total, discount, and final price (`order_total - discount`).

### How variables reach the script

The engine publishes the variables in two places:

- **Language bindings** (`context.getBindings(language)`): in **JavaScript** and **Python** these become global names, so `item_count` works directly.
- **Polyglot bindings** (`context.getPolyglotBindings()`): **Ruby** does not treat bound names as local variables, so Ruby scripts must import them explicitly (see [Ruby](#ruby)).

---

## Prerequisites

| Requirement | Version | Notes |
|---|---|---|
| JDK | **25** (GraalVM Community 25.0.2 recommended) | Matches `maven.compiler.source/target` in `pom.xml` |
| Maven | 3.9 or newer | To build the project and copy dependencies |
| Docker | Any recent version | Only needed for the container workflow |
| Internet access | | To download Maven dependencies the first time |

Check your setup:

```bash
java -version
mvn -version
docker --version
```

### Dependencies (from `pom.xml`)

| Artifact | Purpose |
|---|---|
| `org.graalvm.polyglot:polyglot` | Polyglot embedding API |
| `org.graalvm.polyglot:ruby` | Ruby (TruffleRuby) |
| `org.graalvm.polyglot:python` | Python (GraalPy) |
| `org.graalvm.polyglot:js` | JavaScript (GraalJS) |

> **Keep all language versions identical.** The `ruby` dependency in `pom.xml` is currently pinned to `25.0.0` while the others use `${graalvm.version}` (`25.0.2`). Change it to `${graalvm.version}` to avoid version mismatch errors:
>
> ```xml
> <artifactId>ruby</artifactId>
> <version>${graalvm.version}</version>
> <type>pom</type>
> ```
>
> If you only use some languages, remove the dependencies you don't need to shrink the build and image.

---

## Project structure

```
.
├── Dockerfile
├── pom.xml
├── README.md
└── PricingEngine.java      # place under src/main/java if you use the standard Maven layout
```

> The `maven-jar-plugin` and `exec-maven-plugin` in `pom.xml` use `PricingEngine` (the default package) as the main class.

---

## Build

```bash
mvn clean package
```

This produces:

- `target/graalpy-pricing-engine-1.0.0-SNAPSHOT.jar`: the application jar
- `target/lib/`: all dependency jars (copied during `prepare-package`)

The jar's manifest sets `Main-Class: PricingEngine` and adds `lib/` to the classpath, so **the `lib` folder must stay next to the jar** when you run it.

---

## Run

### Locally

```bash
java --enable-native-access=ALL-UNNAMED \
     -Dpolyglot.log.file=/tmp/truffle.log \
     -jar target/graalpy-pricing-engine-1.0.0-SNAPSHOT.jar
```

Or through Maven:

```bash
mvn compile exec:java
```

### Example session

```
Choose your Polyglot - ruby, python, javascript
python
Available variables in python: order_total (4500.0), item_count (6)
Enter your python rule script (end with 'END'):
discount = 0.0
if item_count >= 5 and order_total > 2000:
    discount = order_total * 0.10
discount
END
Order Total: 4500.00
Discount:    450.00
Final Price: 4050.00
```

### Docker 
```bash
1. mvn clean package dependency:copy-dependencies -DoutputDirectory=target/lib
2. docker build -t graalvm-pricing-engine .
3. docker run --rm -i graalvm-pricing-engine

```

---

## Writing rule scripts

General rules for **every** language:

- The **last line must be an expression** that evaluates to a number. This is the discount.
- Do not end the script with an assignment (Python especially). End with the bare variable name.
- End your input with a line containing `END`.

### Ruby

Ruby requires the **two import lines at the top** of the script, with no blank lines before them:

```ruby
order_total = Polyglot.import('order_total')
item_count  = Polyglot.import('item_count')
discount = 0.0
if item_count >= 5 && order_total > 2000
  discount = order_total * 0.10
end
discount
```

Without the import lines you get:

```
NameError: undefined local variable or method `item_count'
```

### Python

```python
discount = 0.0
if item_count >= 5 and order_total > 2000:
    discount = order_total * 0.10
discount
```

### JavaScript

```javascript
let discount = 0.0;
if (item_count >= 5 && order_total > 2000) {
  discount = order_total * 0.10;
}
discount;
```

All three examples should print a discount of `450.00` with the default inputs.

---

## Docker

### Recommended `Dockerfile`

```dockerfile
FROM ghcr.io/graalvm/jdk-community:25.0.2
WORKDIR /app

ENV LANG=en_US.UTF-8 \
    LC_ALL=en_US.UTF-8

COPY target/graalpy-pricing-engine-1.0.0-SNAPSHOT.jar /app/
COPY target/lib/ /app/lib/

ENTRYPOINT ["java", \
  "--enable-native-access=ALL-UNNAMED", \
  "-Dpolyglot.log.file=/tmp/truffle.log", \
  "-jar", "graalpy-pricing-engine-1.0.0-SNAPSHOT.jar"]
```

### Build and run

```bash
mvn clean package
docker build -t pricing-engine .
docker run -i --rm pricing-engine
```

**The `-i` flag is required**, because the app reads the language and script from standard input.

> Always rebuild the jar (`mvn clean package`) **and** the image (`docker build`) after changing code. The container runs whatever jar was copied in at build time.

You can also pipe a script in non-interactively:

```bash
printf 'python\ndiscount = 0.0\nif item_count >= 5 and order_total > 2000:\n    discount = order_total * 0.10\ndiscount\nEND\n' \
  | docker run -i --rm pricing-engine
```

---

## Troubleshooting and known warnings

| Message | Cause | Fix |
|---|---|---|
| `NameError: undefined local variable or method 'item_count'` (Ruby) | Script is missing the `Polyglot.import` lines | Add the two import lines at the top of the Ruby script |
| `WARNING: A restricted method in java.lang.System has been called` / `Use --enable-native-access=ALL-UNNAMED` | Truffle loads native code; newer JDKs warn about it | Add `--enable-native-access=ALL-UNNAMED` **before** `-jar` |
| `sun.misc.Unsafe::objectFieldOffset ... will be removed in a future release` | Comes from inside Truffle 25.0.2 (`HotSpotTruffleRuntime`) | Cannot be fixed from this project. Harmless. Should disappear in a newer GraalVM release |
| `[To redirect Truffle log output to a file ...]` | Truffle log notice | Add `-Dpolyglot.log.file=/tmp/truffle.log` |
| `[ruby] WARNING: Encoding.find('locale') is US-ASCII` | System locale not set | Set `LANG=en_US.UTF-8` and `LC_ALL=en_US.UTF-8` (the Dockerfile above does this). If the locale is missing in the image, try `C.UTF-8` |
| `IllegalArgumentException` / "Unsupported language" | Language id not available or misspelled | Use `ruby`, `python`, or `js` / `javascript` |
| Empty or truncated script | More than one `Scanner` reading `System.in` | Use a single `Scanner` for the whole program |
| Python result is empty / `asDouble()` fails | Script ends with an assignment, not an expression | End the script with the bare variable, e.g. `discount` |
| Container exits immediately waiting for input | Missing `-i` | `docker run -i --rm pricing-engine` |

---

## Security note

The engine creates its context with `allowAllAccess(true)`. This lets rule scripts access the host file system, environment, threads, and Java classes. **That is dangerous if scripts come from untrusted users.**

For untrusted input, restrict the context, for example:

```java
Context.newBuilder(language)
       .allowAllAccess(false)
       .build();
```

and consider adding resource limits (execution time, memory) before exposing this to anyone you don't trust.
