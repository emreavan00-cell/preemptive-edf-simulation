package chickenfarm;

/**
 * Represents one of the 10 independent chickens (ID 0..9) running on its own
 * dedicated thread and coordinating feeder access through {@link FeederMonitor}.
 */
public class Chicken extends Thread {

    /**
     * Immutable timing specification for a chicken.
     *
     * @param id                  unique chicken ID (0..9)
     * @param eatDuration         C_i: full eating time (seconds) required to reach 100% fullness
     * @param fullDuration        T_i: fullness duration (seconds) after a complete meal
     * @param starvationThreshold S_i: relative starvation deadline (seconds) once hungry
     */
    public record Spec(int id, int eatDuration, int fullDuration, int starvationThreshold) { }

    /**
     * Immutable point-in-time snapshot used for thread-safe logging and Swing EDT rendering.
     */
    public record Snapshot(
            int id,
            int eatDuration,
            int fullDuration,
            int starvationThreshold,
            ChickenState state,
            int remainingFullTime,
            int currentFullCapacity,
            int eatenDuration,
            int remainingStarvationTime,
            int absoluteDeadline,
            double saturationPercent,
            int preemptionCount,
            int mealsCompleted,
            int deathTime
    ) { }

    private final int chickenId;
    private final int eatDuration;          // C_i
    private final int fullDuration;         // T_i
    private final int starvationThreshold;  // S_i
    private final FeederMonitor monitor;

    // State variables guarded by FeederMonitor's ReentrantLock
    private ChickenState state;
    private int remainingFullTime;
    private int currentFullCapacity;
    private int eatenDuration;
    private int remainingStarvationTime;
    private int absoluteDeadline;
    private int preemptionCount;
    private int mealsCompleted;
    private int deathTime;

    public Chicken(Spec spec, FeederMonitor monitor) {
        super("Chicken-" + spec.id());
        setDaemon(true);
        this.chickenId = spec.id();
        this.eatDuration = spec.eatDuration();
        this.fullDuration = spec.fullDuration();
        this.starvationThreshold = spec.starvationThreshold();
        this.monitor = monitor;

        // Rule 1: At t = 0, all chickens start FULL with remainingFullTime = T_i (100% fullness)
        this.state = ChickenState.FULL;
        this.remainingFullTime = this.fullDuration;
        this.currentFullCapacity = this.fullDuration;
        this.eatenDuration = 0;
        this.remainingStarvationTime = this.starvationThreshold;
        this.absoluteDeadline = Integer.MAX_VALUE;
        this.preemptionCount = 0;
        this.mealsCompleted = 0;
        this.deathTime = -1;
    }

    @Override
    public void run() {
        int lastProcessedTick = 0;
        try {
            while (!isInterrupted()) {
                int tick = monitor.awaitNextTick(this, lastProcessedTick);
                if (tick < 0) {
                    // Simulation completed or reset
                    break;
                }
                lastProcessedTick = tick;

                // Phase 1: Advance this chicken's timer by 1 second
                boolean aliveAfterPhase1 = monitor.advanceOneSecond(this, tick);
                if (!aliveAfterPhase1) {
                    // Fault isolation: dead chicken exits cleanly without affecting other chickens
                    break;
                }

                // Phase 2: Wait for EDF dispatch/preemption decision and settle the tick
                monitor.completeTickScheduling(this, tick);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // -------------------------------------------------------------------------
    // Package-private state transitions (invoked exclusively under monitor lock)
    // -------------------------------------------------------------------------

    void decrementRemainingFullTime() {
        if (remainingFullTime > 0) {
            remainingFullTime--;
        }
    }

    void incrementEatenDuration() {
        eatenDuration++;
    }

    void decrementRemainingStarvationTime() {
        if (remainingStarvationTime > 0) {
            remainingStarvationTime--;
        }
    }

    /**
     * Rule 2: Transition from FULL to HUNGRY with absoluteDeadline = currentSimTime + S_i.
     */
    void transitionToHungry(int currentSimTime) {
        this.state = ChickenState.HUNGRY;
        this.remainingFullTime = 0;
        this.eatenDuration = 0;
        this.remainingStarvationTime = this.starvationThreshold;
        this.absoluteDeadline = currentSimTime + this.starvationThreshold;
    }

    /**
     * Transition from HUNGRY to EATING upon acquiring a feeder slot.
     * Keeps absoluteDeadline so EDF preemption compares against its original deadline.
     */
    void transitionToEating() {
        this.state = ChickenState.EATING;
        this.eatenDuration = 0;
    }

    /**
     * Rule 6: Completed full eating duration C_i -> FULL with T_i seconds.
     */
    void transitionToFullAfterMeal() {
        this.state = ChickenState.FULL;
        this.remainingFullTime = this.fullDuration;
        this.currentFullCapacity = this.fullDuration;
        this.eatenDuration = 0;
        this.remainingStarvationTime = this.starvationThreshold;
        this.absoluteDeadline = Integer.MAX_VALUE;
        this.mealsCompleted++;
    }

    /**
     * Rule 5: Proportional fullness after preemption.
     * Calculates ratio = eatenDuration / C_i and T_new = max(1, round(T_i * ratio)).
     *
     * @return the newly assigned fullness duration T_new
     */
    int transitionToFullAfterPreemption() {
        if (this.eatenDuration >= this.eatDuration) {
            transitionToFullAfterMeal();
            return this.fullDuration;
        }
        double ratio = (double) this.eatenDuration / (double) this.eatDuration;
        int tNew = Math.max(1, (int) Math.round(this.fullDuration * ratio));

        this.state = ChickenState.FULL;
        this.remainingFullTime = tNew;
        this.currentFullCapacity = tNew;
        this.eatenDuration = 0;
        this.remainingStarvationTime = this.starvationThreshold;
        this.absoluteDeadline = Integer.MAX_VALUE;
        this.preemptionCount++;
        return tNew;
    }

    /**
     * Rule 7: Deadline miss while HUNGRY -> DEAD.
     */
    void transitionToDead(int currentSimTime) {
        this.state = ChickenState.DEAD;
        this.remainingFullTime = 0;
        this.eatenDuration = 0;
        this.remainingStarvationTime = 0;
        this.absoluteDeadline = Integer.MAX_VALUE;
        this.deathTime = currentSimTime;
    }

    /**
     * Computes saturation percentage on the [-100%, +100%] scale per specification:
     * - FULL:   +(remainingFullTime / T_i) * 100
     * - EATING: +(eatenDuration / C_i) * 100
     * - HUNGRY: -((S_i - remainingStarvationTime) / S_i) * 100
     * - DEAD:   -100.0
     */
    double calculateSaturationPercent() {
        return switch (state) {
            case FULL -> (remainingFullTime / (double) fullDuration) * 100.0;
            case EATING -> (eatenDuration / (double) eatDuration) * 100.0;
            case HUNGRY -> -((starvationThreshold - remainingStarvationTime) / (double) starvationThreshold) * 100.0;
            case DEAD -> -100.0;
        };
    }

    Snapshot createSnapshot() {
        return new Snapshot(
                chickenId,
                eatDuration,
                fullDuration,
                starvationThreshold,
                state,
                remainingFullTime,
                currentFullCapacity,
                eatenDuration,
                remainingStarvationTime,
                absoluteDeadline,
                calculateSaturationPercent(),
                preemptionCount,
                mealsCompleted,
                deathTime
        );
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public int getChickenId() {
        return chickenId;
    }

    public int getEatDuration() {
        return eatDuration;
    }

    public int getFullDuration() {
        return fullDuration;
    }

    public int getStarvationThreshold() {
        return starvationThreshold;
    }

    ChickenState getStateInternal() {
        return state;
    }

    int getRemainingFullTime() {
        return remainingFullTime;
    }

    int getEatenDuration() {
        return eatenDuration;
    }

    int getRemainingStarvationTime() {
        return remainingStarvationTime;
    }

    int getAbsoluteDeadline() {
        return absoluteDeadline;
    }
}
