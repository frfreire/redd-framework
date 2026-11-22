package jabs.simulator;

import jabs.simulator.event.Event;
import jabs.simulator.event.PacketDeliveryEvent;
import java.util.PriorityQueue;



/**
 * @author habib
 * A discrete time event-based simulator with event queue
 */
public class Simulator {

    /**
     * The queue that contains all events which are going to be executed. This
     * queue is a priority queue sorted by the time in which the event should
     * be executed.
     */
    private final PriorityQueue<ScheduledEvent> eventQueue = new PriorityQueue<>();

    /**
     * The simulation execution time of the most recent event
     */
    private double simulationTime = 0L;

    /**
     * Number of events inserted in the event queue till now (whether simulated
     * or not)
     */
    private long insertedEvents = 0;

    /** Fonte de demanda (ADR-0013); {@code null} = sem demanda, blocos como sempre. */
    private jabs.demand.DemandSource<?> demandSource;

    public jabs.demand.DemandSource<?> getDemandSource() { return demandSource; }

    public void setDemandSource(jabs.demand.DemandSource<?> demandSource) { this.demandSource = demandSource; }

    /**
     * @param event  The event
     * @param time   Simulation execution time of the event
     * @param number Event ID (insertion number in event queue)
     */
    public record ScheduledEvent(Event event, double time, long number) implements Comparable<ScheduledEvent> {
        /**
         * Returns the corresponding event
         *
         * @return the corresponding event
         */
        @Override
        public Event event() {
            return this.event;
        }

        /**
         * Returns the execution time of the event.
         *
         * @return the execution time of the event
         */
        @Override
        public double time() {
            return this.time;
        }

        /**
         * This function is used by the priority queue to sort the scheduled events
         *
         * @param o The scheduled event
         * @return -1 if the execution time of the object is earlier than the provided
         * input.
         * 0 if the execution time of the object is exactly equal to the
         * execution time of the provided input event.
         * 1 if the execution time of the object is after the execution of
         * the provided input.
         */
        public int compareTo(ScheduledEvent o) {
            return (this.time < o.time) ? -1 : ((this.time > o.time) ? 1 : (Long.compare(this.number, o.number)));
        }
    }

    /**
     * Executes the next event in the event queue
     */
    public void executeNextEvent() {
        if (!eventQueue.isEmpty()) {
            ScheduledEvent currentScheduledEvent = eventQueue.poll();
            Event currentEvent = currentScheduledEvent.event();
            simulationTime = currentScheduledEvent.time();
            currentEvent.execute();
        }
    }

    /**
     * Returns what is the next event to be executed without executing
     * the event.
     *
     * @return The next event to be executed in the simulator
     */
    public Event peekEvent() {
        if (!eventQueue.isEmpty()) {
            ScheduledEvent currentEvent = eventQueue.peek();
            return currentEvent.event();
        } else {
            return null;
        }
    }

    /**
     * Execution time of the next event, without executing it and without changing the queue
     * (read-only; used by the link-load recorder to take its snapshot exactly at t0).
     *
     * @return time of the next event, or {@link Double#POSITIVE_INFINITY} if there is none
     */
    public double peekEventTime() {
        ScheduledEvent next = eventQueue.peek();
        return (next == null) ? Double.POSITIVE_INFINITY : next.time();
    }

    /**
     * Total size of the packets that already left a send queue and whose {@link PacketDeliveryEvent} is still
     * scheduled (in transit). Read-only scan of the event queue (array order, no hashing, no new event); used only
     * by the link-load recorder to measure the end-of-run residual (ADR-0012, VT-02).
     *
     * @return sum of {@code packet.getSize()} over the scheduled packet deliveries
     */
    public long pendingPacketDeliveryBytes() {
        long total = 0;
        for (ScheduledEvent se : eventQueue) {
            if (se.event() instanceof PacketDeliveryEvent) {
                total += ((PacketDeliveryEvent) se.event()).packet.getSize();
            }
        }
        return total;
    }

    /**
     * Check if more events exist in the event queue to be simulated
     * @return True if there is any event in the queue
     */
    public boolean isThereMoreEvents() {
        return !eventQueue.isEmpty();
    }

    /**
     * Inserts a new event in event queue. The event execution time will be the
     * summation of current time and remaining time to execution.
     *
     * @param event The event to be executed
     * @param remainingTimeToExecution The time remaining to execution time of
     *                                 the event.
     * @return the scheduled event
     */
    public ScheduledEvent putEvent(Event event, double remainingTimeToExecution) {
        ScheduledEvent sEvent = new ScheduledEvent(event, simulationTime + remainingTimeToExecution, insertedEvents);
        eventQueue.add(sEvent);
        insertedEvents++;
        return sEvent;
    }

    /**
     * Removes an event already available in the event queue. It is specially useful
     * for processes that are ongoing such as packet receiving process or block mining
     * process.
     *
     * @param scheduledEvent The event to be executed
     */
    public void removeEvent(ScheduledEvent scheduledEvent) {
        this.eventQueue.remove(scheduledEvent);
    }

    /**
     * Returns the simulation time that the latest event has executed
     * @return Simulation time of the latest simulated event
     */
    public double getSimulationTime() { return simulationTime; }

    /**
     * Clears the event queue from any more events. Restarts the current time of
     * simulation to zero.
     */
    public void reset() {
        eventQueue.clear();
        simulationTime = 0;
    }
}


