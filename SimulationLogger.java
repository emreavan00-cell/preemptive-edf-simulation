package chickenfarm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe recorder that captures each chicken's saturation percentage
 * (-100% to +100%) at every 1-second simulation tick from t = 0 to t = 90,
 * along with timestamped real-time EDF scheduling events.
 */
public class SimulationLogger {

    public static final int CHICKEN_COUNT = 10;
    public static final int SIMULATION_DURATION_SECONDS = 90;

    private final ReentrantLock lock = new ReentrantLock();
    private final double[][] saturationHistory =
            new double[CHICKEN_COUNT][SIMULATION_DURATION_SECONDS + 1];
    private final List<String> eventLog = new ArrayList<>();
    private final int[] deathTimes = new int[CHICKEN_COUNT];

    private int maxRecordedTick = -1;
    private int totalPreemptions = 0;
    private int totalMealsCompleted = 0;

    public SimulationLogger() {
        reset();
    }

    /**
     * Resets all recorded history and statistics before a new simulation run.
     */
    public void reset() {
        lock.lock();
        try {
            for (int i = 0; i < CHICKEN_COUNT; i++) {
                deathTimes[i] = -1;
                for (int t = 0; t <= SIMULATION_DURATION_SECONDS; t++) {
                    saturationHistory[i][t] = 0.0;
                }
            }
            eventLog.clear();
            maxRecordedTick = -1;
            totalPreemptions = 0;
            totalMealsCompleted = 0;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Records the saturation percentages of all 10 chickens at a specific second tick.
     *
     * @param tick      simulation second (0..90)
     * @param snapshots immutable snapshots of all 10 chickens at that tick
     */
    public void recordTick(int tick, Chicken.Snapshot[] snapshots) {
        if (tick < 0 || tick > SIMULATION_DURATION_SECONDS) {
            return;
        }
        lock.lock();
        try {
            for (Chicken.Snapshot s : snapshots) {
                int id = s.id();
                if (id >= 0 && id < CHICKEN_COUNT) {
                    saturationHistory[id][tick] = s.saturationPercent();
                    if (s.state() == ChickenState.DEAD && deathTimes[id] == -1) {
                        deathTimes[id] = s.deathTime() >= 0 ? s.deathTime() : tick;
                    }
                }
            }
            if (tick > maxRecordedTick) {
                maxRecordedTick = tick;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Appends a timestamped simulation event (e.g., preemption, meal completion, death).
     */
    public void logEvent(int tick, String message) {
        lock.lock();
        try {
            eventLog.add(String.format("[t=%02ds] %s", tick, message));
        } finally {
            lock.unlock();
        }
    }

    public void incrementPreemptions() {
        lock.lock();
        try {
            totalPreemptions++;
        } finally {
            lock.unlock();
        }
    }

    public void incrementMealsCompleted() {
        lock.lock();
        try {
            totalMealsCompleted++;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns a defensive deep copy of the 10 x 91 saturation matrix.
     */
    public double[][] getSaturationHistoryCopy() {
        lock.lock();
        try {
            double[][] copy = new double[CHICKEN_COUNT][SIMULATION_DURATION_SECONDS + 1];
            for (int i = 0; i < CHICKEN_COUNT; i++) {
                System.arraycopy(saturationHistory[i], 0, copy[i], 0, SIMULATION_DURATION_SECONDS + 1);
            }
            return copy;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Returns a defensive copy of death timestamps (-1 if alive at end of run).
     */
    public int[] getDeathTimesCopy() {
        lock.lock();
        try {
            int[] copy = new int[CHICKEN_COUNT];
            System.arraycopy(deathTimes, 0, copy, 0, CHICKEN_COUNT);
            return copy;
        } finally {
            lock.unlock();
        }
    }

    public int getMaxRecordedTick() {
        lock.lock();
        try {
            return maxRecordedTick;
        } finally {
            lock.unlock();
        }
    }

    public int getTotalPreemptions() {
        lock.lock();
        try {
            return totalPreemptions;
        } finally {
            lock.unlock();
        }
    }

    public int getTotalMealsCompleted() {
        lock.lock();
        try {
            return totalMealsCompleted;
        } finally {
            lock.unlock();
        }
    }

    public List<String> getEventLogCopy() {
        lock.lock();
        try {
            return Collections.unmodifiableList(new ArrayList<>(eventLog));
        } finally {
            lock.unlock();
        }
    }
}
