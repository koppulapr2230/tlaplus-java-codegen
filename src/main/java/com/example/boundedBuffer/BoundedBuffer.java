package com.example.boundedBuffer;

import java.util.LinkedList;
import java.util.Queue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe bounded buffer implementing the TLA+ BoundedBuffer specification.
 * 
 * <h2>TLA+ to Java Mapping</h2>
 * <pre>
 * TLA+ Variable          → Java Implementation
 * ─────────────────────────────────────────────
 * buffer                 → this.buffer (Queue)
 * waitingProducers       → threads blocked on notFull condition
 * waitingConsumers       → threads blocked on notEmpty condition
 * MaxSize                → this.maxSize
 * </pre>
 * 
 * <h2>Invariants Preserved</h2>
 * <ul>
 *   <li>TypeInvariant: 0 ≤ Len(buffer) ≤ MaxSize</li>
 *   <li>SafetyInvariant: No overflow or underflow ever occurs</li>
 *   <li>Liveness: Fair lock ensures waiting threads eventually proceed</li>
 * </ul>
 * 
 * @param <T> the type of elements held in this buffer
 * @see <a href="../../../specs/BoundedBuffer.tla">TLA+ Specification</a>
 */
public class BoundedBuffer<T> {
    
    // TLA+: buffer ∈ Seq(Nat) with Len(buffer) ≤ MaxSize
    private final Queue<T> buffer;
    
    // TLA+: CONSTANT MaxSize
    private final int maxSize;
    
    // Lock for thread-safe access
    private final ReentrantLock lock;
    
    // TLA+: waitingProducers ⊆ Producers
    // Threads waiting on this condition represent the waitingProducers set
    private final Condition notFull;
    
    // TLA+: waitingConsumers ⊆ Consumers  
    // Threads waiting on this condition represent the waitingConsumers set
    private final Condition notEmpty;

    /**
     * Creates a bounded buffer with the specified maximum size.
     * 
     * <h3>TLA+ Mapping: Init</h3>
     * <pre>
     * Init ==
     *     /\ buffer = <<>>
     *     /\ waitingProducers = {}
     *     /\ waitingConsumers = {}
     * </pre>
     * 
     * @param maxSize the maximum number of elements the buffer can hold
     * @throws IllegalArgumentException if maxSize is not positive
     */
    public BoundedBuffer(int maxSize) {
        if (maxSize <= 0) {
            throw new IllegalArgumentException("MaxSize must be positive (TLA+: MaxSize ∈ Nat \\ {0})");
        }
        this.maxSize = maxSize;
        this.buffer = new LinkedList<>();
        
        // Fair lock ensures liveness property: ProducerProgress and ConsumerProgress
        // TLA+: WF_vars(Next) - weak fairness means enabled actions eventually occur
        this.lock = new ReentrantLock(true);
        this.notFull = lock.newCondition();
        this.notEmpty = lock.newCondition();
    }

    /**
     * Inserts the specified element into this buffer, waiting if necessary
     * for space to become available.
     * 
     * <h3>TLA+ Mapping: Put(p, item) and ProducerWait(p)</h3>
     * <pre>
     * Put(p, item) ==
     *     /\ p ∈ Producers
     *     /\ Len(buffer) < MaxSize           ← precondition (we wait until true)
     *     /\ buffer' = Append(buffer, item)  ← state transition
     *     /\ waitingProducers' = waitingProducers \ {p}
     *     /\ UNCHANGED waitingConsumers
     * 
     * ProducerWait(p) ==
     *     /\ Len(buffer) = MaxSize           ← triggers wait
     *     /\ waitingProducers' = waitingProducers ∪ {p}
     * </pre>
     * 
     * @param item the element to add
     * @throws InterruptedException if interrupted while waiting
     * @throws NullPointerException if the specified element is null
     */
    public void put(T item) throws InterruptedException {
        if (item == null) {
            throw new NullPointerException("Null elements not permitted");
        }
        
        lock.lock();
        try {
            // TLA+ ProducerWait(p): Len(buffer) = MaxSize → add to waitingProducers
            while (buffer.size() >= maxSize) {
                // This thread joins waitingProducers set
                notFull.await();
                // Upon wake: thread leaves waitingProducers set
            }
            
            // TLA+ Put action: buffer' = Append(buffer, item)
            buffer.add(item);
            
            // INVARIANT CHECK: TypeInvariant ∧ SafetyInvariant
            assert buffer.size() <= maxSize : 
                "TLA+ SafetyInvariant VIOLATED: Len(buffer) > MaxSize (overflow)";
            assert buffer.size() > 0 : 
                "TLA+ INTERNAL ERROR: buffer should not be empty after put";
            
            // Signal waiting consumers
            // After Put, the Take(c) precondition (Len(buffer) > 0) becomes satisfiable
            notEmpty.signal();
            
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head of this buffer, waiting if necessary
     * until an element becomes available.
     * 
     * <h3>TLA+ Mapping: Take(c) and ConsumerWait(c)</h3>
     * <pre>
     * Take(c) ==
     *     /\ c ∈ Consumers
     *     /\ Len(buffer) > 0                 ← precondition (we wait until true)
     *     /\ buffer' = Tail(buffer)          ← state transition
     *     /\ waitingConsumers' = waitingConsumers \ {c}
     *     /\ UNCHANGED waitingProducers
     * 
     * ConsumerWait(c) ==
     *     /\ Len(buffer) = 0                 ← triggers wait
     *     /\ waitingConsumers' = waitingConsumers ∪ {c}
     * </pre>
     * 
     * @return the head of this buffer
     * @throws InterruptedException if interrupted while waiting
     */
    public T take() throws InterruptedException {
        lock.lock();
        try {
            // TLA+ ConsumerWait(c): Len(buffer) = 0 → add to waitingConsumers
            while (buffer.isEmpty()) {
                // This thread joins waitingConsumers set
                notEmpty.await();
                // Upon wake: thread leaves waitingConsumers set
            }
            
            // TLA+ Take action: 
            // - Return value corresponds to Head(buffer)
            // - buffer' = Tail(buffer)
            T item = buffer.poll();
            
            // INVARIANT CHECK: TypeInvariant ∧ SafetyInvariant
            assert buffer.size() >= 0 : 
                "TLA+ SafetyInvariant VIOLATED: Len(buffer) < 0 (underflow)";
            assert item != null : 
                "TLA+ INTERNAL ERROR: item should not be null after non-empty check";
            
            // Signal waiting producers
            // After Take, the Put(p, item) precondition (Len(buffer) < MaxSize) may become satisfiable
            notFull.signal();
            
            return item;
            
        } finally {
            lock.unlock();
        }
    }

    /**
     * Inserts the specified element if possible without blocking.
     * 
     * <h3>TLA+ Mapping: Checks Put precondition without ProducerWait</h3>
     * <pre>
     * \* Returns TRUE iff Put(p, item) action is enabled
     * CanPut == Len(buffer) < MaxSize
     * </pre>
     * 
     * @param item the element to add
     * @return {@code true} if the element was added, {@code false} if buffer was full
     */
    public boolean tryPut(T item) {
        if (item == null) {
            throw new NullPointerException("Null elements not permitted");
        }
        
        lock.lock();
        try {
            // Check if Put action is enabled (precondition satisfied)
            if (buffer.size() >= maxSize) {
                return false; // ProducerWait would be required
            }
            
            buffer.add(item);
            notEmpty.signal();
            return true;
            
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head of this buffer if available.
     * 
     * <h3>TLA+ Mapping: Checks Take precondition without ConsumerWait</h3>
     * <pre>
     * \* Returns non-null iff Take(c) action is enabled
     * CanTake == Len(buffer) > 0
     * </pre>
     * 
     * @return the head of this buffer, or {@code null} if buffer was empty
     */
    public T tryTake() {
        lock.lock();
        try {
            // Check if Take action is enabled (precondition satisfied)
            if (buffer.isEmpty()) {
                return null; // ConsumerWait would be required
            }
            
            T item = buffer.poll();
            notFull.signal();
            return item;
            
        } finally {
            lock.unlock();
        }
    }

    /**
     * Inserts the specified element, waiting up to the specified time if necessary.
     * 
     * @param item the element to add
     * @param timeout how long to wait before giving up
     * @param unit the time unit of the timeout argument
     * @return {@code true} if successful, {@code false} if timeout elapsed
     * @throws InterruptedException if interrupted while waiting
     */
    public boolean put(T item, long timeout, TimeUnit unit) throws InterruptedException {
        if (item == null) {
            throw new NullPointerException("Null elements not permitted");
        }
        
        long nanos = unit.toNanos(timeout);
        lock.lock();
        try {
            while (buffer.size() >= maxSize) {
                if (nanos <= 0) {
                    return false;
                }
                nanos = notFull.awaitNanos(nanos);
            }
            
            buffer.add(item);
            notEmpty.signal();
            return true;
            
        } finally {
            lock.unlock();
        }
    }

    /**
     * Retrieves and removes the head, waiting up to the specified time if necessary.
     * 
     * @param timeout how long to wait before giving up
     * @param unit the time unit of the timeout argument
     * @return the head of this buffer, or {@code null} if timeout elapsed
     * @throws InterruptedException if interrupted while waiting
     */
    public T take(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        lock.lock();
        try {
            while (buffer.isEmpty()) {
                if (nanos <= 0) {
                    return null;
                }
                nanos = notEmpty.awaitNanos(nanos);
            }
            
            T item = buffer.poll();
            notFull.signal();
            return item;
            
        } finally {
            lock.unlock();
        }
    }

    // =========================================================================
    // Observable State (for testing and monitoring)
    // Maps to TLA+ state inspection
    // =========================================================================

    /**
     * Returns the number of elements in this buffer.
     * TLA+: Len(buffer)
     */
    public int size() {
        lock.lock();
        try {
            return buffer.size();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns the maximum capacity of this buffer.
     * TLA+: MaxSize
     */
    public int capacity() {
        return maxSize;
    }

    /**
     * Returns the remaining capacity of this buffer.
     * TLA+: MaxSize - Len(buffer)
     */
    public int remainingCapacity() {
        lock.lock();
        try {
            return maxSize - buffer.size();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns {@code true} if this buffer contains no elements.
     * TLA+: Len(buffer) = 0
     */
    public boolean isEmpty() {
        lock.lock();
        try {
            return buffer.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns {@code true} if this buffer is at maximum capacity.
     * TLA+: Len(buffer) = MaxSize
     */
    public boolean isFull() {
        lock.lock();
        try {
            return buffer.size() >= maxSize;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns an estimate of the number of threads waiting to put.
     * TLA+: Cardinality(waitingProducers) (approximate)
     */
    public int getWaitingProducerCount() {
        lock.lock();
        try {
            return lock.getWaitQueueLength(notFull);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns an estimate of the number of threads waiting to take.
     * TLA+: Cardinality(waitingConsumers) (approximate)
     */
    public int getWaitingConsumerCount() {
        lock.lock();
        try {
            return lock.getWaitQueueLength(notEmpty);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public String toString() {
        lock.lock();
        try {
            return String.format("BoundedBuffer[size=%d, capacity=%d, waitingProducers≈%d, waitingConsumers≈%d]",
                buffer.size(), maxSize, 
                lock.getWaitQueueLength(notFull),
                lock.getWaitQueueLength(notEmpty));
        } finally {
            lock.unlock();
        }
    }
}
