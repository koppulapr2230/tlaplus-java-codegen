# Prompting AI Assistants with TLA+ Specifications

This guide explains how to effectively use TLA+ specifications to get better code from AI assistants.

## Why This Works

AI assistants excel when given:
1. **Clear requirements** - TLA+ provides mathematically precise requirements
2. **Explicit constraints** - Invariants become assertions
3. **State machine structure** - Actions map to methods
4. **Edge cases** - The spec already explored them via model checking

## Basic Prompt Structure

```
I have a TLA+ specification for [COMPONENT NAME]. Generate a thread-safe 
[LANGUAGE] implementation that preserves these properties:

**From the spec:**
1. [INVARIANT 1]: [Plain English explanation]
2. [INVARIANT 2]: [Plain English explanation]
3. [ACTION 1] precondition: [Explanation]
4. [ACTION 2] precondition: [Explanation]
5. [LIVENESS PROPERTY]: [Explanation]

**TLA+ Spec:**
```tla
[PASTE YOUR SPEC HERE]
```

Generate code with:
- Comments mapping to TLA+ states and transitions
- Assertions for invariants
- Proper concurrency primitives matching the spec
```

## Example: BoundedBuffer

### Full Prompt

```
I have a TLA+ specification for a bounded buffer. Generate a thread-safe 
Java implementation that preserves these properties:

**From the spec:**
1. TypeInvariant: buffer length is always 0 <= len <= MaxSize
2. Put precondition: can only add when Len(buffer) < MaxSize
3. Take precondition: can only remove when Len(buffer) > 0
4. Waiting producers must be signaled when space becomes available
5. Waiting consumers must be signaled when items become available
6. SafetyInvariant: no overflow/underflow ever occurs
7. Liveness (NoDeadlock): system never blocks permanently
8. Liveness (Progress): waiting threads eventually proceed (requires fairness)

**TLA+ Spec:**
```tla
---------------------------- MODULE BoundedBuffer ----------------------------
EXTENDS Integers, Sequences

CONSTANTS MaxSize, Producers, Consumers
VARIABLES buffer, waitingProducers, waitingConsumers

TypeInvariant ==
    /\ buffer \in Seq(Nat)
    /\ Len(buffer) <= MaxSize
    /\ waitingProducers \subseteq Producers
    /\ waitingConsumers \subseteq Consumers

Init ==
    /\ buffer = <<>>
    /\ waitingProducers = {}
    /\ waitingConsumers = {}

Put(p, item) ==
    /\ p \in Producers
    /\ Len(buffer) < MaxSize
    /\ buffer' = Append(buffer, item)
    /\ waitingProducers' = waitingProducers \ {p}
    /\ UNCHANGED waitingConsumers

ProducerWait(p) ==
    /\ p \in Producers
    /\ Len(buffer) = MaxSize
    /\ waitingProducers' = waitingProducers \cup {p}
    /\ UNCHANGED <<buffer, waitingConsumers>>

Take(c) ==
    /\ c \in Consumers
    /\ Len(buffer) > 0
    /\ buffer' = Tail(buffer)
    /\ waitingConsumers' = waitingConsumers \ {c}
    /\ UNCHANGED waitingProducers

ConsumerWait(c) ==
    /\ c \in Consumers
    /\ Len(buffer) = 0
    /\ waitingConsumers' = waitingConsumers \cup {c}
    /\ UNCHANGED <<buffer, waitingProducers>>

SafetyInvariant ==
    /\ Len(buffer) >= 0
    /\ Len(buffer) <= MaxSize
=============================================================================
```

Generate Java code with:
- Explicit comments mapping to TLA+ states and transitions
- Assertions for the TypeInvariant and SafetyInvariant
- Use ReentrantLock with Conditions (not synchronized/wait/notify)
- Use a fair lock to ensure liveness
- Include tryPut/tryTake non-blocking variants
```

## Key Prompting Tips

### 1. Translate TLA+ to Plain English First

AI assistants understand plain English better than TLA+ syntax. Include both:

```
**Invariant (TLA+):** Len(buffer) <= MaxSize
**Meaning:** The buffer size must never exceed the maximum capacity
```

### 2. Specify the Mapping You Want

Tell the AI how TLA+ concepts should map to code:

```
Map TLA+ concepts to Java as follows:
- waitingProducers set → threads blocked on a Condition
- waitingConsumers set → threads blocked on a Condition  
- Put action → put() method
- Take action → take() method
```

### 3. Request Traceability Comments

Ask for comments that link back to the spec:

```
Include comments like:
// TLA+ Put(p, item): buffer' = Append(buffer, item)
// TLA+ SafetyInvariant: Len(buffer) <= MaxSize
```

### 4. Ask for Specific Assertions

```
Add Java assertions that check these TLA+ invariants:
- assert buffer.size() <= maxSize : "TypeInvariant violated"
- assert buffer.size() >= 0 : "SafetyInvariant violated"
```

### 5. Reference Liveness for Design Choices

```
The spec requires weak fairness (WF_vars), which means waiting 
threads must eventually proceed. Use a fair lock (ReentrantLock(true)) 
to ensure this property.
```

## Follow-Up Prompts

### Generating Tests

```
Based on the TLA+ spec, generate JUnit tests that verify:
1. Init state (buffer starts empty)
2. TypeInvariant holds under concurrent stress
3. SafetyInvariant (NoOverflow, NoUnderflow) under stress
4. NoDeadlock - producer/consumer completes
5. Progress - blocked threads eventually unblock

Structure tests to clearly reference which TLA+ property they verify.
```

### Adding New Operations

```
Add a `peek()` operation to the BoundedBuffer. First, specify it in TLA+:

Peek(c) ==
    /\ c \in Consumers
    /\ Len(buffer) > 0
    /\ UNCHANGED <<buffer, waitingProducers, waitingConsumers>>

Then implement it in Java following the same patterns as Take().
```

### Debugging Issues

```
The implementation might have a bug. Here's the TLA+ spec and Java code.
Verify that each Java method correctly implements its corresponding 
TLA+ action, especially:
1. Preconditions match
2. State transitions match
3. Proper signaling occurs
```

## Common TLA+ to Code Patterns

| TLA+ Pattern | Java Pattern |
|--------------|--------------|
| `x' = x \cup {e}` | `collection.add(e)` |
| `x' = x \ {e}` | `collection.remove(e)` |
| `Len(seq)` | `list.size()` |
| `Head(seq)` | `list.get(0)` or `queue.peek()` |
| `Tail(seq)` | Remove first element |
| `Append(seq, e)` | `list.add(e)` |
| `e \in S` | `set.contains(e)` |
| `UNCHANGED x` | Don't modify `x` in this method |
| `WF_vars(Action)` | Use fair synchronization |

## Anti-Patterns to Avoid

### ❌ Don't: Give spec without explanation
```
Here's a TLA+ spec, generate Java code.
[spec]
```

### ✅ Do: Explain the spec
```
Here's a TLA+ spec for X. The key properties are:
1. ...
2. ...
Generate Java code that preserves these properties.
[spec]
```

### ❌ Don't: Ask for implementation without specifying primitives
```
Make it thread-safe.
```

### ✅ Do: Specify concurrency approach
```
Use ReentrantLock with Condition objects. Use a fair lock 
because the spec requires eventual progress for waiting threads.
```

## Advanced: Model Checking Results as Test Cases

If you ran TLC and found specific scenarios, include them:

```
TLC found these reachable states that should be handled:
1. Buffer full with 3 waiting producers
2. Buffer empty with 2 waiting consumers
3. Rapid alternation between full and empty

Generate tests that specifically exercise these scenarios.
```
