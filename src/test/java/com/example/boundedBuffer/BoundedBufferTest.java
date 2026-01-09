package com.example.boundedBuffer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.DisplayName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Test suite for BoundedBuffer that validates TLA+ specification properties.
 * 
 * Tests are organized by the TLA+ properties they verify:
 * - TypeInvariant tests
 * - SafetyInvariant tests (NoOverflow, NoUnderflow)
 * - Liveness tests (NoDeadlock, Progress properties)
 * - Action tests (Put, Take, Wait behaviors)
 */
class BoundedBufferTest {

    // =========================================================================
    // TLA+ Init Tests - Constructor behavior
    // =========================================================================

    @Test
    @DisplayName("Init: buffer starts empty")
    void initBufferIsEmpty() {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(5);
        
        // TLA+: Init => buffer = <<>>
        assertTrue(buffer.isEmpty());
        assertEquals(0, buffer.size());
    }

    @Test
    @DisplayName("Init: MaxSize must be positive")
    void initRequiresPositiveMaxSize() {
        // TLA+: MaxSize ∈ Nat \ {0}
        assertThrows(IllegalArgumentException.class, () -> new BoundedBuffer<>(0));
        assertThrows(IllegalArgumentException.class, () -> new BoundedBuffer<>(-1));
    }

    @Test
    @DisplayName("Init: capacity equals MaxSize")
    void initCapacityEqualsMaxSize() {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(10);
        assertEquals(10, buffer.capacity());
    }

    // =========================================================================
    // TLA+ TypeInvariant Tests
    // =========================================================================

    @Test
    @DisplayName("TypeInvariant: size is always between 0 and MaxSize")
    void typeInvariantSizeBounds() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(3);
        
        // TLA+: 0 ≤ Len(buffer) ≤ MaxSize at all times
        assertEquals(0, buffer.size());
        assertTrue(buffer.size() >= 0 && buffer.size() <= 3);
        
        buffer.put(1);
        assertTrue(buffer.size() >= 0 && buffer.size() <= 3);
        
        buffer.put(2);
        assertTrue(buffer.size() >= 0 && buffer.size() <= 3);
        
        buffer.put(3);
        assertTrue(buffer.size() >= 0 && buffer.size() <= 3);
        assertEquals(3, buffer.size()); // At MaxSize
        
        buffer.take();
        assertTrue(buffer.size() >= 0 && buffer.size() <= 3);
    }

    // =========================================================================
    // TLA+ Put Action Tests
    // =========================================================================

    @Test
    @DisplayName("Put: adds item when buffer not full")
    void putAddsItemWhenNotFull() throws InterruptedException {
        BoundedBuffer<String> buffer = new BoundedBuffer<>(3);
        
        // TLA+: Len(buffer) < MaxSize => Put enabled
        buffer.put("item1");
        assertEquals(1, buffer.size());
        assertFalse(buffer.isEmpty());
    }

    @Test
    @DisplayName("Put: tryPut returns false when buffer full")
    void tryPutReturnsFalseWhenFull() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(2);
        
        buffer.put(1);
        buffer.put(2);
        assertTrue(buffer.isFull());
        
        // TLA+: Len(buffer) = MaxSize => Put NOT enabled (would need ProducerWait)
        assertFalse(buffer.tryPut(3));
        assertEquals(2, buffer.size());
    }

    @Test
    @DisplayName("Put: null items rejected")
    void putRejectsNull() {
        BoundedBuffer<String> buffer = new BoundedBuffer<>(5);
        
        assertThrows(NullPointerException.class, () -> buffer.put(null));
        assertThrows(NullPointerException.class, () -> buffer.tryPut(null));
    }

    // =========================================================================
    // TLA+ Take Action Tests
    // =========================================================================

    @Test
    @DisplayName("Take: removes and returns head item")
    void takeRemovesHead() throws InterruptedException {
        BoundedBuffer<String> buffer = new BoundedBuffer<>(3);
        
        buffer.put("first");
        buffer.put("second");
        
        // TLA+: Take returns Head(buffer), buffer' = Tail(buffer)
        assertEquals("first", buffer.take());
        assertEquals("second", buffer.take());
    }

    @Test
    @DisplayName("Take: tryTake returns null when empty")
    void tryTakeReturnsNullWhenEmpty() {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(3);
        
        // TLA+: Len(buffer) = 0 => Take NOT enabled (would need ConsumerWait)
        assertTrue(buffer.isEmpty());
        assertNull(buffer.tryTake());
    }

    @Test
    @DisplayName("Take: FIFO ordering preserved")
    void takeFifoOrdering() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(10);
        
        for (int i = 0; i < 10; i++) {
            buffer.put(i);
        }
        
        // TLA+: buffer is a Sequence, Take returns Head
        for (int i = 0; i < 10; i++) {
            assertEquals(i, buffer.take());
        }
    }

    // =========================================================================
    // TLA+ SafetyInvariant Tests - No Overflow / No Underflow
    // =========================================================================

    @Test
    @Timeout(5)
    @DisplayName("SafetyInvariant: NoOverflow under concurrent stress")
    void safetyNoOverflowConcurrent() throws InterruptedException {
        final int maxSize = 10;
        final int numProducers = 20;
        final int itemsPerProducer = 100;
        
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(maxSize);
        ExecutorService executor = Executors.newFixedThreadPool(numProducers + 5);
        AtomicBoolean overflowDetected = new AtomicBoolean(false);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(numProducers);
        
        // Spawn producers
        for (int p = 0; p < numProducers; p++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < itemsPerProducer; i++) {
                        buffer.tryPut(i);
                        
                        // TLA+ SafetyInvariant: Len(buffer) ≤ MaxSize
                        if (buffer.size() > maxSize) {
                            overflowDetected.set(true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        
        // Spawn consumers to create contention
        for (int c = 0; c < 5; c++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    while (!Thread.currentThread().isInterrupted()) {
                        buffer.tryTake();
                        if (buffer.size() > maxSize) {
                            overflowDetected.set(true);
                        }
                    }
                } catch (Exception e) {
                    // Expected when executor shuts down
                }
            });
        }
        
        startLatch.countDown(); // Start all threads
        doneLatch.await();
        executor.shutdownNow();
        executor.awaitTermination(1, TimeUnit.SECONDS);
        
        assertFalse(overflowDetected.get(), "TLA+ SafetyInvariant VIOLATED: overflow detected");
        assertTrue(buffer.size() <= maxSize);
    }

    @Test
    @Timeout(5)
    @DisplayName("SafetyInvariant: NoUnderflow under concurrent stress")
    void safetyNoUnderflowConcurrent() throws InterruptedException {
        final int maxSize = 10;
        final int numConsumers = 20;
        
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(maxSize);
        ExecutorService executor = Executors.newFixedThreadPool(numConsumers);
        AtomicBoolean underflowDetected = new AtomicBoolean(false);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(numConsumers);
        
        // Pre-fill buffer
        for (int i = 0; i < maxSize; i++) {
            buffer.put(i);
        }
        
        // Spawn consumers all trying to take
        for (int c = 0; c < numConsumers; c++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < 100; i++) {
                        buffer.tryTake();
                        
                        // TLA+ SafetyInvariant: Len(buffer) ≥ 0
                        if (buffer.size() < 0) {
                            underflowDetected.set(true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        
        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();
        
        assertFalse(underflowDetected.get(), "TLA+ SafetyInvariant VIOLATED: underflow detected");
        assertTrue(buffer.size() >= 0);
    }

    // =========================================================================
    // TLA+ Liveness Tests - NoDeadlock, Progress
    // =========================================================================

    @Test
    @Timeout(5)
    @DisplayName("Liveness: NoDeadlock - producer-consumer completes")
    void livenessNoDeadlock() throws InterruptedException {
        final int maxSize = 5;
        final int totalItems = 1000;
        
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(maxSize);
        AtomicInteger produced = new AtomicInteger(0);
        AtomicInteger consumed = new AtomicInteger(0);
        
        ExecutorService executor = Executors.newFixedThreadPool(4);
        
        // Producers
        for (int p = 0; p < 2; p++) {
            executor.submit(() -> {
                try {
                    while (produced.get() < totalItems) {
                        int item = produced.getAndIncrement();
                        if (item < totalItems) {
                            buffer.put(item);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        
        // Consumers
        for (int c = 0; c < 2; c++) {
            executor.submit(() -> {
                try {
                    while (consumed.get() < totalItems) {
                        buffer.take();
                        consumed.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        
        executor.shutdown();
        boolean completed = executor.awaitTermination(4, TimeUnit.SECONDS);
        
        // TLA+ NoDeadlock: system should complete without hanging
        assertTrue(completed, "TLA+ Liveness VIOLATED: deadlock detected");
        assertEquals(totalItems, consumed.get(), "Not all items consumed");
    }

    @Test
    @Timeout(5)
    @DisplayName("Liveness: ProducerProgress - blocked producer eventually proceeds")
    void livenessProducerProgress() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(1);
        
        // Fill buffer
        buffer.put(0);
        assertTrue(buffer.isFull());
        
        AtomicBoolean producerCompleted = new AtomicBoolean(false);
        
        // Start producer that will block
        Thread producer = new Thread(() -> {
            try {
                buffer.put(1); // Will block
                producerCompleted.set(true);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        producer.start();
        
        // Give producer time to block
        Thread.sleep(100);
        assertFalse(producerCompleted.get(), "Producer should be blocked");
        
        // Consumer unblocks producer
        buffer.take();
        
        // TLA+ ProducerProgress: p ∈ waitingProducers ~> p ∉ waitingProducers
        producer.join(1000);
        assertTrue(producerCompleted.get(), "TLA+ Liveness VIOLATED: producer did not make progress");
    }

    @Test
    @Timeout(5)
    @DisplayName("Liveness: ConsumerProgress - blocked consumer eventually proceeds")
    void livenessConsumerProgress() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(1);
        
        assertTrue(buffer.isEmpty());
        
        AtomicBoolean consumerCompleted = new AtomicBoolean(false);
        
        // Start consumer that will block
        Thread consumer = new Thread(() -> {
            try {
                buffer.take(); // Will block
                consumerCompleted.set(true);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        consumer.start();
        
        // Give consumer time to block
        Thread.sleep(100);
        assertFalse(consumerCompleted.get(), "Consumer should be blocked");
        
        // Producer unblocks consumer
        buffer.put(42);
        
        // TLA+ ConsumerProgress: c ∈ waitingConsumers ~> c ∉ waitingConsumers
        consumer.join(1000);
        assertTrue(consumerCompleted.get(), "TLA+ Liveness VIOLATED: consumer did not make progress");
    }

    // =========================================================================
    // Concurrency Stress Tests
    // =========================================================================

    @RepeatedTest(5)
    @Timeout(10)
    @DisplayName("Stress: Many producers and consumers maintain invariants")
    void stressManyProducersConsumers() throws InterruptedException {
        final int maxSize = 50;
        final int numProducers = 10;
        final int numConsumers = 10;
        final int itemsPerThread = 500;
        
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(maxSize);
        List<Integer> produced = Collections.synchronizedList(new ArrayList<>());
        List<Integer> consumed = Collections.synchronizedList(new ArrayList<>());
        
        ExecutorService executor = Executors.newFixedThreadPool(numProducers + numConsumers);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch producersDone = new CountDownLatch(numProducers);
        AtomicBoolean invariantViolation = new AtomicBoolean(false);
        
        // Producers
        for (int p = 0; p < numProducers; p++) {
            final int producerId = p;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    for (int i = 0; i < itemsPerThread; i++) {
                        int item = producerId * itemsPerThread + i;
                        buffer.put(item);
                        produced.add(item);
                        
                        // Check invariant
                        int size = buffer.size();
                        if (size < 0 || size > maxSize) {
                            invariantViolation.set(true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    producersDone.countDown();
                }
            });
        }
        
        // Consumers
        AtomicInteger totalConsumed = new AtomicInteger(0);
        int totalExpected = numProducers * itemsPerThread;
        
        for (int c = 0; c < numConsumers; c++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    while (totalConsumed.get() < totalExpected) {
                        Integer item = buffer.take(100, TimeUnit.MILLISECONDS);
                        if (item != null) {
                            consumed.add(item);
                            totalConsumed.incrementAndGet();
                        }
                        
                        // Check invariant
                        int size = buffer.size();
                        if (size < 0 || size > maxSize) {
                            invariantViolation.set(true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        
        startLatch.countDown();
        producersDone.await();
        
        // Wait for consumers
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);
        
        // Verify invariants
        assertFalse(invariantViolation.get(), "TLA+ TypeInvariant violated during test");
        
        // Verify all items transferred
        assertEquals(totalExpected, produced.size(), "Producer count mismatch");
        assertEquals(totalExpected, consumed.size(), "Consumer count mismatch");
        
        // Verify no duplicates or missing items
        Collections.sort(produced);
        Collections.sort(consumed);
        assertEquals(produced, consumed, "Produced and consumed items don't match");
    }

    // =========================================================================
    // Timeout Operation Tests
    // =========================================================================

    @Test
    @Timeout(5)
    @DisplayName("Timeout: put with timeout returns false when full")
    void timeoutPutReturnsFalse() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(1);
        buffer.put(1);
        
        long start = System.currentTimeMillis();
        boolean result = buffer.put(2, 200, TimeUnit.MILLISECONDS);
        long elapsed = System.currentTimeMillis() - start;
        
        assertFalse(result);
        assertTrue(elapsed >= 180 && elapsed < 500, "Timeout not respected: " + elapsed + "ms");
    }

    @Test
    @Timeout(5)
    @DisplayName("Timeout: take with timeout returns null when empty")
    void timeoutTakeReturnsNull() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(1);
        
        long start = System.currentTimeMillis();
        Integer result = buffer.take(200, TimeUnit.MILLISECONDS);
        long elapsed = System.currentTimeMillis() - start;
        
        assertNull(result);
        assertTrue(elapsed >= 180 && elapsed < 500, "Timeout not respected: " + elapsed + "ms");
    }

    // =========================================================================
    // Observable State Tests
    // =========================================================================

    @Test
    @DisplayName("Observable: remainingCapacity is accurate")
    void observableRemainingCapacity() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(5);
        
        assertEquals(5, buffer.remainingCapacity());
        
        buffer.put(1);
        assertEquals(4, buffer.remainingCapacity());
        
        buffer.put(2);
        buffer.put(3);
        assertEquals(2, buffer.remainingCapacity());
        
        buffer.take();
        assertEquals(3, buffer.remainingCapacity());
    }

    @Test
    @DisplayName("Observable: toString provides useful state info")
    void observableToString() throws InterruptedException {
        BoundedBuffer<Integer> buffer = new BoundedBuffer<>(10);
        buffer.put(1);
        buffer.put(2);
        
        String str = buffer.toString();
        assertTrue(str.contains("size=2"));
        assertTrue(str.contains("capacity=10"));
    }
}
