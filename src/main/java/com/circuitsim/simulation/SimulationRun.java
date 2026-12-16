package com.circuitsim.simulation;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * One player's simulation in progress: who started it, what they may run, and
 * the ngspice processes it has started, so it can be cancelled.
 *
 * <p>A player has at most one run at a time; {@link #begin} refuses a second.
 * The worker thread runs the simulation inside {@link #execute}, which makes
 * the run {@link #current()} on that thread: {@link NgSpiceRunner} checks the
 * deck against {@link DeckPolicy} when the run is {@link #restricted}, stops
 * when the run is cancelled, and {@link ParametricResultCache} records the
 * owner of every result stored.
 */
public final class SimulationRun {

    private static final Map<UUID, SimulationRun> ACTIVE = new ConcurrentHashMap<>();
    private static final ThreadLocal<SimulationRun> CURRENT = new ThreadLocal<>();
    private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "CircuitSim-RunTimer");
        t.setDaemon(true);
        return t;
    });

    /** The player who started the run; null for runs without one (tests). */
    public final UUID owner;
    /** True when the deck must pass {@link DeckPolicy}. */
    public final boolean restricted;

    private final Set<Process> processes = ConcurrentHashMap.newKeySet();
    private volatile boolean cancelled;
    private volatile boolean finished;

    private SimulationRun(UUID owner, boolean restricted) {
        this.owner = owner;
        this.restricted = restricted;
    }

    /** Starts a run for {@code owner}, or returns null when they already have one. */
    public static SimulationRun begin(UUID owner, boolean restricted) {
        SimulationRun run = new SimulationRun(owner, restricted);
        return ACTIVE.putIfAbsent(owner, run) == null ? run : null;
    }

    /** A run that isn't registered to anyone, for code that runs ngspice outside a player's request. */
    public static SimulationRun detached(boolean restricted) {
        return new SimulationRun(null, restricted);
    }

    /** {@code owner}'s run in progress, or null. */
    public static SimulationRun active(UUID owner) {
        return owner == null ? null : ACTIVE.get(owner);
    }

    /** The run the calling thread is working for, or null. */
    public static SimulationRun current() {
        return CURRENT.get();
    }

    /** Runs {@code body} on this thread as this run, and ends the run afterwards. */
    public void execute(Runnable body) {
        CURRENT.set(this);
        try {
            body.run();
        } finally {
            CURRENT.remove();
            finish();
        }
    }

    /** Ends the run: frees the player's slot. */
    public void finish() {
        finished = true;
        if (owner != null) ACTIVE.remove(owner, this);
    }

    /**
     * Cancels the run: stops its ngspice processes, and makes the next
     * {@link #checkCancelled} throw.
     *
     * @return false when the run had already finished
     */
    public boolean cancel() {
        if (finished) return false;
        cancelled = true;
        for (Process p : processes) NgSpiceRunner.kill(p);
        return true;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public boolean isFinished() {
        return finished;
    }

    /** Throws {@link Cancelled} when the run has been cancelled. */
    public void checkCancelled() {
        if (cancelled) throw new Cancelled();
    }

    /** Runs {@code action} after {@code millis}, unless the run has finished by then. */
    public void ifStillRunningAfter(long millis, Runnable action) {
        TIMER.schedule(() -> {
            if (!finished) action.run();
        }, millis, TimeUnit.MILLISECONDS);
    }

    void attach(Process p) {
        processes.add(p);
        if (cancelled) NgSpiceRunner.kill(p);
    }

    void detach(Process p) {
        processes.remove(p);
    }

    /** Thrown out of the simulation when its run is cancelled. */
    public static final class Cancelled extends RuntimeException {
        public Cancelled() {
            super("Simulation cancelled", null, false, false);
        }
    }
}
