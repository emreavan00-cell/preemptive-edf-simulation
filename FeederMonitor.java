package chickenfarm;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Shared real-time monitor resource managing a feeder with capacity for at most
 * 3 chickens eating simultaneously under Preemptive Earliest Deadline First (EDF).
 *
 * <p>Uses {@link ReentrantLock} and {@link Condition} objects explicitly (no raw
 * synchronized/wait/notify) to coordinate all 10 chicken threads on exact
 * 1-second simulation ticks without {@code Thread.sleep} drift or race conditions.
 */
public class FeederMonitor {

    public static final int MAX_FEEDER_CAPACITY = 3;

    /**
     * EDF priority comparator: earliest absoluteDeadline first, tie-break by smaller chicken ID.
     */
    private static final Comparator<Chicken> EDF_COMPARATOR =
            Comparator.comparingInt(Chicken::getAbsoluteDeadline)
                      .thenComparingInt(Chicken::getChickenId);

    /**
     * Victim selection comparator: furthest (largest) absoluteDeadline first;
     * on tie, evict the higher chicken ID (preserving lower-ID tie-break priority).
     */
    private static final Comparator<Chicken> VICTIM_COMPARATOR =
            Comparator.comparingInt(Chicken::getAbsoluteDeadline)
                      .thenComparingInt(Chicken::getChickenId);

    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition tickReadyCondition = lock.newCondition();
    private final Condition phase1BarrierCondition = lock.newCondition();
    private final Condition tickFinishedCondition = lock.newCondition();

    private final Set<Chicken> activeEaters = new LinkedHashSet<>();
    private final PriorityQueue<Chicken> waitingQueue = new PriorityQueue<>(EDF_COMPARATOR);

    private final SimulationLogger logger;
    private Chicken[] chickens = new Chicken[0];

    // Tick barrier state guarded by lock
    private boolean stopped = false;
    private int currentTick = 0;
    private int tickSettledForTick = 0;
    private int aliveCount = 0;

    private int expectedPhase1Count = 0;
    private int phase1CompletedCount = 0;
    private boolean edfDispatchedForTick = false;

    private int expectedPhase2Count = 0;
    private int phase2CompletedCount = 0;

    public FeederMonitor(SimulationLogger logger) {
        this.logger = logger;
    }

    /**
     * Registers all 10 chicken instances before starting their threads.
     */
    public void registerChickens(Chicken[] chickens) {
        lock.lock();
        try {
            this.chickens = chickens;
            this.aliveCount = chickens.length;
            this.activeEaters.clear();
            this.waitingQueue.clear();
            this.stopped = false;
            this.currentTick = 0;
            this.tickSettledForTick = 0;
            this.expectedPhase1Count = 0;
            this.phase1CompletedCount = 0;
            this.edfDispatchedForTick = false;
            this.expectedPhase2Count = 0;
            this.phase2CompletedCount = 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Captures and logs the initial t = 0 state of all 10 chickens.
     */
    public Chicken.Snapshot[] captureInitialSnapshots() {
        lock.lock();
        try {
            Chicken.Snapshot[] snapshots = captureSnapshotsLocked();
            logger.recordTick(0, snapshots);
            logger.logEvent(0, "Simülasyon başladı (10 tavuk TOK durumunda, yemlik kapasitesi: 3).");
            return snapshots;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Advances the entire simulation by exactly 1 second (called by the fixed-rate pacemaker).
     * Wakes all living chicken threads, waits for Phase 1 + EDF dispatch/preemption + Phase 2
     * to settle cleanly, records metrics into {@link SimulationLogger}, and returns immutable UI snapshots.
     *
     * @param tick target simulation second (1..90)
     * @return immutable snapshots for all 10 chickens, or {@code null} if stopped
     */
    public Chicken.Snapshot[] runSimulationTick(int tick) throws InterruptedException {
        lock.lock();
        try {
            if (stopped) {
                return null;
            }

            if (aliveCount == 0) {
                // Fault isolation: even if all chickens are dead, continue recording until t = 90
                currentTick = tick;
                tickSettledForTick = tick;
                Chicken.Snapshot[] snapshots = captureSnapshotsLocked();
                logger.recordTick(tick, snapshots);
                return snapshots;
            }

            expectedPhase1Count = aliveCount;
            phase1CompletedCount = 0;
            edfDispatchedForTick = false;
            expectedPhase2Count = 0;
            phase2CompletedCount = 0;
            currentTick = tick;

            // Release all living chicken threads for this 1-second tick
            tickReadyCondition.signalAll();

            // Wait for every living thread to complete Phase 1, EDF dispatch, and Phase 2
            while (!stopped && tickSettledForTick < tick) {
                tickFinishedCondition.await();
            }

            if (stopped) {
                return null;
            }

            Chicken.Snapshot[] snapshots = captureSnapshotsLocked();
            logger.recordTick(tick, snapshots);
            return snapshots;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Blocks a chicken thread until the pacemaker initiates the next simulation tick.
     *
     * @return the new tick number, or -1 if the simulation has been stopped
     */
    public int awaitNextTick(Chicken chicken, int lastProcessedTick) throws InterruptedException {
        lock.lock();
        try {
            while (!stopped && currentTick <= lastProcessedTick) {
                tickReadyCondition.await();
            }
            return stopped ? -1 : currentTick;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Phase 1: Advances an individual chicken's state by 1 second.
     *
     * @return {@code true} if the chicken remains alive; {@code false} if it died this tick
     */
    public boolean advanceOneSecond(Chicken chicken, int tick) {
        lock.lock();
        try {
            if (stopped) {
                return false;
            }

            boolean stillAlive = true;

            switch (chicken.getStateInternal()) {
                case FULL -> {
                    chicken.decrementRemainingFullTime();
                    if (chicken.getRemainingFullTime() == 0) {
                        chicken.transitionToHungry(tick);
                        if (!waitingQueue.contains(chicken)) {
                            waitingQueue.add(chicken);
                        }
                        logger.logEvent(tick, String.format(
                                "ACIKTI: Tavuk %d yemlik talep ediyor (D=%ds, S=%ds).",
                                chicken.getChickenId(), chicken.getAbsoluteDeadline(),
                                chicken.getStarvationThreshold()));
                    }
                }
                case EATING -> {
                    chicken.incrementEatenDuration();
                    if (chicken.getEatenDuration() >= chicken.getEatDuration()) {
                        activeEaters.remove(chicken);
                        chicken.transitionToFullAfterMeal();
                        logger.incrementMealsCompleted();
                        logger.logEvent(tick, String.format(
                                "DOYDU: Tavuk %d yemeğini tamamladı (%ds) -> TOK (%ds).",
                                chicken.getChickenId(), chicken.getEatDuration(),
                                chicken.getFullDuration()));
                    }
                }
                case HUNGRY -> {
                    chicken.decrementRemainingStarvationTime();
                    if (chicken.getRemainingStarvationTime() <= 0) {
                        waitingQueue.remove(chicken);
                        chicken.transitionToDead(tick);
                        aliveCount--;
                        stillAlive = false;
                        logger.logEvent(tick, String.format(
                                "ÖLÜM (Deadline Miss): Tavuk %d açlıktan öldü!",
                                chicken.getChickenId()));
                    }
                }
                case DEAD -> stillAlive = false;
            }

            phase1CompletedCount++;
            if (phase1CompletedCount == expectedPhase1Count) {
                onPhase1BarrierReached(tick);
            }

            return stillAlive;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Phase 2: Waits until EDF scheduling & preemption for the tick are finalized,
     * then notifies the pacemaker once all living chickens have acknowledged the tick.
     */
    public void completeTickScheduling(Chicken chicken, int tick) throws InterruptedException {
        lock.lock();
        try {
            while (!stopped && !edfDispatchedForTick) {
                phase1BarrierCondition.await();
            }
            if (stopped) {
                return;
            }

            phase2CompletedCount++;
            if (phase2CompletedCount == expectedPhase2Count) {
                tickSettledForTick = tick;
                tickFinishedCondition.signalAll();
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Invoked once per tick when all living chickens have completed Phase 1.
     * Runs the Preemptive EDF scheduler on the feeder and wakes threads for Phase 2.
     */
    private void onPhase1BarrierReached(int tick) {
        dispatchEDF(tick);
        edfDispatchedForTick = true;

        if (aliveCount == 0) {
            // Last living chicken(s) died during Phase 1 of this tick
            tickSettledForTick = tick;
            tickFinishedCondition.signalAll();
        } else {
            expectedPhase2Count = aliveCount;
            phase1BarrierCondition.signalAll();
        }
    }

    /**
     * Core Preemptive EDF scheduling algorithm:
     * <ol>
     *   <li>Fill any vacant feeder slots (up to 3) with the earliest-deadline waiting chickens.</li>
     *   <li>If all 3 slots are occupied and a waiting chicken has strictly smaller
     *       {@code absoluteDeadline} than the active eater with the furthest deadline,
     *       immediately preempt the victim (granting proportional fullness T_new)
     *       and admit the urgent waiting chicken.</li>
     * </ol>
     */
    private void dispatchEDF(int tick) {
        // Step 1: Fill free feeder slots in EDF order
        while (activeEaters.size() < MAX_FEEDER_CAPACITY && !waitingQueue.isEmpty()) {
            Chicken next = waitingQueue.poll();
            if (next == null || next.getStateInternal() != ChickenState.HUNGRY) {
                continue;
            }
            next.transitionToEating();
            activeEaters.add(next);
            logger.logEvent(tick, String.format(
                    "YEMLİĞE GİRDİ: Tavuk %d yemeye başladı (D=%ds, C=%ds) [%d/%d dolu].",
                    next.getChickenId(), next.getAbsoluteDeadline(),
                    next.getEatDuration(), activeEaters.size(), MAX_FEEDER_CAPACITY));
        }

        // Step 2: Check for EDF preemption while feeder is full and hungry chickens wait
        while (activeEaters.size() == MAX_FEEDER_CAPACITY && !waitingQueue.isEmpty()) {
            Chicken incoming = waitingQueue.peek();
            if (incoming == null || incoming.getStateInternal() != ChickenState.HUNGRY) {
                waitingQueue.poll();
                continue;
            }

            Chicken victim = findEvictionVictim();
            if (victim == null) {
                break;
            }

            if (incoming.getAbsoluteDeadline() < victim.getAbsoluteDeadline()) {
                // Preempt victim immediately
                activeEaters.remove(victim);
                int eatenSoFar = victim.getEatenDuration();
                int victimDeadline = victim.getAbsoluteDeadline();
                int tNew = victim.transitionToFullAfterPreemption();

                // Admit urgent incoming chicken
                waitingQueue.poll();
                incoming.transitionToEating();
                activeEaters.add(incoming);

                logger.incrementPreemptions();
                logger.logEvent(tick, String.format(
                        "PREEMPTION: Tavuk %d (D=%ds) -> Tavuk %d çıkarıldı (D=%ds, yedi=%d/%ds -> T_new=%ds TOK).",
                        incoming.getChickenId(), incoming.getAbsoluteDeadline(),
                        victim.getChickenId(), victimDeadline,
                        eatenSoFar, victim.getEatDuration(), tNew));
            } else {
                // Since waitingQueue is sorted by earliest deadline, no remaining waiter can preempt
                break;
            }
        }
    }

    /**
     * Finds the currently eating chicken with the largest (furthest) absoluteDeadline.
     */
    private Chicken findEvictionVictim() {
        Chicken victim = null;
        for (Chicken eater : activeEaters) {
            if (victim == null || VICTIM_COMPARATOR.compare(eater, victim) > 0) {
                victim = eater;
            }
        }
        return victim;
    }

    /**
     * Returns the IDs of chickens currently occupying the feeder (sorted by ID).
     */
    public List<Integer> getActiveEaterIds() {
        lock.lock();
        try {
            List<Integer> ids = new ArrayList<>(activeEaters.size());
            for (Chicken c : activeEaters) {
                ids.add(c.getChickenId());
            }
            ids.sort(Integer::compareTo);
            return ids;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Cleanly stops the monitor and unblocks all waiting threads.
     */
    public void stop() {
        lock.lock();
        try {
            stopped = true;
            tickReadyCondition.signalAll();
            phase1BarrierCondition.signalAll();
            tickFinishedCondition.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private Chicken.Snapshot[] captureSnapshotsLocked() {
        Chicken.Snapshot[] snapshots = new Chicken.Snapshot[chickens.length];
        for (int i = 0; i < chickens.length; i++) {
            snapshots[i] = chickens[i].createSnapshot();
        }
        return snapshots;
    }
}
