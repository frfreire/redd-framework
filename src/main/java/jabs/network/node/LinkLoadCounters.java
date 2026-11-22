package jabs.network.node;

/**
 * Cumulative per-node link counters for the Theta/U/C_node record (ADR-0012, RM-01, RM-03, RM-08).
 *
 * <p>One instance per {@link NetworkInterface}, created only when recording is enabled
 * ({@link NetworkInterface#enableLoadRecording()}); when it is {@code null} the simulator does exactly what it did
 * before. Plain primitive fields: no collections, no {@code hashCode}/{@code identityHashCode}, no randomness, no
 * events (RM-08).
 *
 * <p>What is counted, and where:
 * <ul>
 *   <li>{@code sentBytes}: when a packet LEAVES the send queue ({@code AbstractPacketProcessor.execute} of the
 *       sending process), i.e. when its transmission on the uplink ends (RM-01).</li>
 *   <li>{@code recvBytes}: when the receiving process hands the packet to the node (RM-01 / VT-02).</li>
 *   <li>{@code arrivedBytes}: every packet that reaches this node's downlink entry point
 *       ({@code addToDownLinkQueue}), whether or not the interface is down.</li>
 *   <li>{@code droppedAtDestBytes}: the part of {@code arrivedBytes} discarded because the interface was down.</li>
 *   <li>{@code droppedSenderDownBytes}: packets the node tried to send while its interface was down (never part of
 *       {@code sentBytes}; informational).</li>
 *   <li>busy time of the SEND queue: an interval opens when a packet enters an empty send queue and closes when the
 *       queue empties in {@code execute}; an interval still open is cut by the caller at the window end (RM-03).</li>
 * </ul>
 * Direct deliveries that bypass the queues ({@code processIncomingPacket} called by the protocol on itself) never
 * reach these methods and therefore are not counted.
 */
public final class LinkLoadCounters {
    private long sentBytes;
    private long recvBytes;
    private long arrivedBytes;
    private long droppedAtDestBytes;
    private long droppedSenderDownBytes;

    // ADR-0012 RM-02 (tarefa registro-theta-u-cnode): atribuicao dos bytes ENVIADOS a bloco, por ALTURA (chave int, indice de
    // array: sem colecao de hash). Contados no mesmo instante de sentBytes (o pacote sai da fila de envio).
    private long selfSentBytes;
    private long unattributedSentBytes;
    private long[] namedSentByHeight = new long[0];

    private double busyClosed;
    private boolean busyOpen;
    private double busyOpenSince;

    public LinkLoadCounters() { }

    /** The send queue went from empty to non-empty at {@code now}. */
    public void upLinkBecameBusy(double now) {
        if (busyOpen) {
            throw new IllegalStateException("busy interval already open (queue was empty): inconsistent link record");
        }
        busyOpen = true;
        busyOpenSince = now;
    }

    /** A packet left the send queue; {@code queueEmptied} tells whether the queue is empty afterwards. */
    public void packetSent(int size, boolean queueEmptied, double now) {
        sentBytes += size;
        if (queueEmptied) {
            if (!busyOpen) {
                throw new IllegalStateException("send queue emptied without an open busy interval: inconsistent link record");
            }
            busyClosed += now - busyOpenSince;
            busyOpen = false;
        }
    }

    /**
     * Atribui os bytes de um pacote que acabou de sair da fila de envio (RM-02). Chamado logo apos
     * {@link #packetSent}: {@code size} ja esta em {@code sentBytes}; aqui so se decide A QUEM pertence.
     *
     * @param size        {@code packet.getSize()}
     * @param toSelf      o destino e o proprio no (o pacote passou pela fila, conta em sentBytes; coluna propria, Q23-C)
     * @param namedHeight altura do bloco que a mensagem nomeia, ou {@code -1} se a mensagem nao nomeia bloco
     */
    public void attributeSent(int size, boolean toSelf, int namedHeight) {
        if (size < 0) {
            throw new IllegalArgumentException("size deve ser >= 0: " + size);
        }
        if (toSelf) {
            selfSentBytes += size;
        }
        if (namedHeight < 0) {
            unattributedSentBytes += size;
            return;
        }
        if (namedHeight >= namedSentByHeight.length) {
            namedSentByHeight = java.util.Arrays.copyOf(namedSentByHeight,
                    Math.max(namedHeight + 1, namedSentByHeight.length * 2));
        }
        namedSentByHeight[namedHeight] += size;
    }

    /** Bytes enviados por este no em pacotes cuja mensagem nomeia um bloco desta altura (0 se nenhum). */
    public long getNamedSentForHeight(int height) {
        return (height < 0 || height >= namedSentByHeight.length) ? 0L : namedSentByHeight[height];
    }

    /** Soma dos bytes enviados atribuidos a algum bloco (todas as alturas). Com {@link #getUnattributedSentBytes()} fecha {@code sentBytes}. */
    public long getNamedSentTotal() {
        long total = 0;
        for (long v : namedSentByHeight) {
            total += v;
        }
        return total;
    }

    /** Bytes enviados em pacotes cuja mensagem nao nomeia bloco (gossip de tx, NEW_VIEW sem QC, voto nil...). */
    public long getUnattributedSentBytes() { return unattributedSentBytes; }

    /** Parte de {@code sentBytes} em pacotes cujo destino e o proprio no (passaram pela fila de envio). */
    public long getSelfSentBytes() { return selfSentBytes; }

    /** The receiving process delivered a packet to the node. */
    public void packetDelivered(int size) {
        recvBytes += size;
    }

    /** A packet reached the downlink entry point of the node. */
    public void packetArrived(int size, boolean interfaceDown) {
        arrivedBytes += size;
        if (interfaceDown) {
            droppedAtDestBytes += size;
        }
    }

    /** The node tried to send while its interface was down. */
    public void senderDownDropped(int size) {
        droppedSenderDownBytes += size;
    }

    public long getSentBytes() { return sentBytes; }
    public long getRecvBytes() { return recvBytes; }
    public long getArrivedBytes() { return arrivedBytes; }
    public long getDroppedAtDestBytes() { return droppedAtDestBytes; }
    public long getDroppedSenderDownBytes() { return droppedSenderDownBytes; }

    /** True if the send queue is currently non-empty (an interval is open). */
    public boolean isBusyOpen() { return busyOpen; }

    /**
     * Busy time of the send queue accumulated up to {@code t}, cutting an open interval at {@code t}.
     * {@code t} must not precede the start of the open interval.
     */
    public double busyTimeAt(double t) {
        if (!busyOpen) {
            return busyClosed;
        }
        if (t < busyOpenSince) {
            throw new IllegalArgumentException("t=" + t + " precedes the start of the open busy interval ("
                    + busyOpenSince + ")");
        }
        return busyClosed + (t - busyOpenSince);
    }
}
