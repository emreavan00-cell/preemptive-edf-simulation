package chickenfarm;

/**
 * Represents the four lifecycle states of a chicken in the
 * Preemptive EDF Chicken Farm Simulation.
 */
public enum ChickenState {
    /** Chicken is full and counting down its fullness timer (T_i or T_new). */
    FULL("TOK"),

    /** Chicken is hungry, waiting for feeder access before its starvation deadline expires. */
    HUNGRY("ACIKTI"),

    /** Chicken currently holds one of the 3 feeder slots and is actively eating. */
    EATING("YİYOR"),

    /** Chicken missed its starvation deadline while hungry and has stopped executing. */
    DEAD("ÖLÜ");

    private final String turkishLabel;

    ChickenState(String turkishLabel) {
        this.turkishLabel = turkishLabel;
    }

    /**
     * Returns the Turkish display label required by the GUI.
     */
    public String getTurkishLabel() {
        return turkishLabel;
    }
}
