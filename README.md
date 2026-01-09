# TLA+ Guided Java Code Generation with AI Assistants

[![Java](https://img.shields.io/badge/Java-17+-blue.svg)](https://openjdk.java.net/)
[![TLA+](https://img.shields.io/badge/TLA%2B-Formal%20Spec-green.svg)](https://lamport.azurewebsites.net/tla/tla.html)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

This project demonstrates how **TLA+ formal specifications** can be used to guide AI code assistants (like Claude, GPT, Copilot) to generate higher-quality, more correct Java implementations of concurrent systems.

## 🎯 The Problem

When asking AI assistants to generate concurrent code, they often:
- Miss subtle race conditions
- Use incorrect synchronization primitives  
- Violate invariants that aren't explicitly stated
- Produce code that's hard to verify against requirements

## 💡 The Solution

By providing a **TLA+ specification** as context, the AI assistant has:
- Explicit **invariants** to preserve as assertions
- Clear **state transitions** to implement as methods
- **Preconditions** and **postconditions** for each action
- **Liveness properties** that influence design choices (e.g., fair locks)

## 📁 Project Structure

```
tlaplus-java-codegen/
├── specs/
│   ├── BoundedBuffer.tla       # TLA+ specification
│   └── BoundedBuffer.cfg       # TLC model checker config
├── src/
│   ├── main/java/com/example/boundedBuffer/
│   │   └── BoundedBuffer.java  # Generated implementation
│   └── test/java/com/example/boundedBuffer/
│       └── BoundedBufferTest.java  # Spec-derived tests
├── docs/
│   └── PROMPTING_GUIDE.md      # How to prompt AI with specs
├── pom.xml
└── README.md
```

## 🚀 Quick Start

### Prerequisites

- Java 17+
- Maven 3.6+
- (Optional) TLA+ Toolbox for model checking

### Build and Test

```bash
# Clone the repository
git clone https://github.com/YOUR_USERNAME/tlaplus-java-codegen.git
cd tlaplus-java-codegen

# Build
mvn clean compile

# Run tests (validates TLA+ properties)
mvn test

# Run with assertions enabled (checks TLA+ invariants at runtime)
mvn test -DargLine="-ea"
```

### Model Check the Spec (Optional)

```bash
# Using TLC command line (if installed)
cd specs
tlc BoundedBuffer.tla -config BoundedBuffer.cfg
```

## 📐 TLA+ to Java Mapping

| TLA+ Concept | Java Implementation |
|--------------|---------------------|
| `VARIABLES buffer` | `Queue<T> buffer` field |
| `CONSTANT MaxSize` | `int maxSize` constructor param |
| `waitingProducers` | Threads blocked on `Condition notFull` |
| `waitingConsumers` | Threads blocked on `Condition notEmpty` |
| `Put(p, item)` action | `public void put(T item)` method |
| `Take(c)` action | `public T take()` method |
| `TypeInvariant` | Runtime assertions + unit tests |
| `SafetyInvariant` | Concurrent stress tests |
| `WF_vars(Next)` (fairness) | `ReentrantLock(true)` (fair lock) |

## 🤖 Using TLA+ with AI Assistants

### Prompt Template

```
I have a TLA+ specification for [component]. Generate a thread-safe 
Java implementation that preserves these properties:

**From the spec:**
1. [List key invariants]
2. [List action preconditions]
3. [List liveness requirements]

**TLA+ Spec:**
[Paste your spec]

Generate Java code with:
- Comments mapping to TLA+ states and transitions
- Assertions for invariants
- Proper synchronization matching wait sets
```

### Example Prompt for BoundedBuffer

See [docs/PROMPTING_GUIDE.md](docs/PROMPTING_GUIDE.md) for detailed prompting examples.

## ✅ What Gets Better with TLA+

| Without TLA+ | With TLA+ |
|--------------|-----------|
| May use wrong sync primitives | Explicit wait sets → proper `Condition` usage |
| Missing fairness | Spec requires fairness → fair lock chosen |
| Vague invariants | Assertions trace directly to spec |
| Untested edge cases | Spec already explored state space |
| Hard to review | Comments link to formal properties |

## 🧪 Test Coverage

Tests are organized by TLA+ properties:

```java
// TLA+ Init tests
@Test void initBufferIsEmpty() { ... }

// TLA+ TypeInvariant tests  
@Test void typeInvariantSizeBounds() { ... }

// TLA+ SafetyInvariant tests
@Test void safetyNoOverflowConcurrent() { ... }
@Test void safetyNoUnderflowConcurrent() { ... }

// TLA+ Liveness tests
@Test void livenessNoDeadlock() { ... }
@Test void livenessProducerProgress() { ... }
@Test void livenessConsumerProgress() { ... }
```

## 📚 Additional Examples (Coming Soon)

- [ ] Distributed Lock (Raft-style)
- [ ] Leader Election
- [ ] Two-Phase Commit
- [ ] Rate Limiter

## 🔗 Resources

- [TLA+ Home](https://lamport.azurewebsites.net/tla/tla.html)
- [Learn TLA+](https://learntla.com/)
- [TLA+ Video Course](https://lamport.azurewebsites.net/video/videos.html)
- [Practical TLA+](https://www.apress.com/gp/book/9781484238288)

## 📄 License

MIT License - See [LICENSE](LICENSE) for details.

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch
3. Add new TLA+ specs and corresponding Java implementations
4. Ensure all tests pass
5. Submit a pull request

---

**Key Insight**: TLA+ specifications act as a precise "contract" that AI assistants can use to generate implementations that are correct by construction, rather than hoping the AI gets it right by chance.
