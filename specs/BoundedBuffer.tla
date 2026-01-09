---------------------------- MODULE BoundedBuffer ----------------------------
\* TLA+ Specification for a Thread-Safe Bounded Buffer
\* This specification captures the essential properties that any correct
\* implementation must satisfy.
\*
\* Author: Generated for TLA+ to Java Code Generation Demo
\* Usage: Use with TLC model checker to verify properties before implementation

EXTENDS Integers, Sequences, FiniteSets

CONSTANTS MaxSize,      \* Maximum buffer capacity
          Producers,    \* Set of producer process IDs
          Consumers     \* Set of consumer process IDs

VARIABLES buffer,              \* The buffer contents (sequence of items)
          waitingProducers,    \* Set of producers waiting for space
          waitingConsumers     \* Set of consumers waiting for items

vars == <<buffer, waitingProducers, waitingConsumers>>

-----------------------------------------------------------------------------
\* Type Invariant - Defines valid states
\* This maps directly to class field constraints in Java
-----------------------------------------------------------------------------
TypeInvariant ==
    /\ buffer \in Seq(Nat)
    /\ Len(buffer) <= MaxSize
    /\ Len(buffer) >= 0
    /\ waitingProducers \subseteq Producers
    /\ waitingConsumers \subseteq Consumers

-----------------------------------------------------------------------------
\* Initial State
\* Maps to constructor initialization in Java
-----------------------------------------------------------------------------
Init ==
    /\ buffer = <<>>
    /\ waitingProducers = {}
    /\ waitingConsumers = {}

-----------------------------------------------------------------------------
\* Producer Actions
-----------------------------------------------------------------------------

\* Put: Producer successfully adds an item to the buffer
\* Precondition: Buffer is not full
\* Postcondition: Item added, producer removed from waiting set
\* Java: public void put(T item) - the successful path
Put(p, item) ==
    /\ p \in Producers
    /\ Len(buffer) < MaxSize                        \* Precondition
    /\ buffer' = Append(buffer, item)               \* Add item
    /\ waitingProducers' = waitingProducers \ {p}   \* No longer waiting
    /\ UNCHANGED waitingConsumers

\* ProducerWait: Producer must wait because buffer is full
\* Java: while (buffer.size() >= maxSize) { notFull.await(); }
ProducerWait(p) ==
    /\ p \in Producers
    /\ Len(buffer) = MaxSize                        \* Buffer is full
    /\ waitingProducers' = waitingProducers \cup {p} \* Add to wait set
    /\ UNCHANGED <<buffer, waitingConsumers>>

-----------------------------------------------------------------------------
\* Consumer Actions
-----------------------------------------------------------------------------

\* Take: Consumer successfully removes an item from the buffer
\* Precondition: Buffer is not empty
\* Postcondition: Item removed, consumer removed from waiting set
\* Java: public T take() - the successful path
Take(c) ==
    /\ c \in Consumers
    /\ Len(buffer) > 0                              \* Precondition
    /\ buffer' = Tail(buffer)                       \* Remove first item
    /\ waitingConsumers' = waitingConsumers \ {c}   \* No longer waiting
    /\ UNCHANGED waitingProducers

\* ConsumerWait: Consumer must wait because buffer is empty
\* Java: while (buffer.isEmpty()) { notEmpty.await(); }
ConsumerWait(c) ==
    /\ c \in Consumers
    /\ Len(buffer) = 0                              \* Buffer is empty
    /\ waitingConsumers' = waitingConsumers \cup {c} \* Add to wait set
    /\ UNCHANGED <<buffer, waitingProducers>>

-----------------------------------------------------------------------------
\* Next State Relation
-----------------------------------------------------------------------------
Next ==
    \/ \E p \in Producers, item \in 1..10 : Put(p, item)
    \/ \E p \in Producers : ProducerWait(p)
    \/ \E c \in Consumers : Take(c)
    \/ \E c \in Consumers : ConsumerWait(c)

-----------------------------------------------------------------------------
\* Specification
-----------------------------------------------------------------------------
Spec == Init /\ [][Next]_vars /\ WF_vars(Next)

-----------------------------------------------------------------------------
\* Safety Properties
\* These become assertions and invariant checks in Java
-----------------------------------------------------------------------------

\* Buffer never overflows
NoOverflow == Len(buffer) <= MaxSize

\* Buffer never underflows (length is never negative)
NoUnderflow == Len(buffer) >= 0

\* Combined safety invariant
SafetyInvariant ==
    /\ NoOverflow
    /\ NoUnderflow
    /\ TypeInvariant

-----------------------------------------------------------------------------
\* Liveness Properties
\* These influence the choice of fair locks and signaling in Java
-----------------------------------------------------------------------------

\* No deadlock: At least one action is always enabled
NoDeadlock ==
    \/ \E p \in Producers, item \in 1..10 : ENABLED Put(p, item)
    \/ \E p \in Producers : ENABLED ProducerWait(p)
    \/ \E c \in Consumers : ENABLED Take(c)
    \/ \E c \in Consumers : ENABLED ConsumerWait(c)

\* Waiting producers eventually get to produce (requires fairness)
ProducerProgress ==
    \A p \in Producers : 
        (p \in waitingProducers) ~> (p \notin waitingProducers)

\* Waiting consumers eventually get to consume (requires fairness)
ConsumerProgress ==
    \A c \in Consumers :
        (c \in waitingConsumers) ~> (c \notin waitingConsumers)

=============================================================================
\* Modification History
\* Created for demonstrating TLA+ to Java code generation with AI assistants
