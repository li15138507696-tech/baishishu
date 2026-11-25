package net.baishishu.settle;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * WAL 里的一条记录（一条记录 = 一次阶段落盘）。
 *
 * <p>不可变；{@code payload} 在构造和读取时都复制，避免调用方改到已落盘内容的"影子"。
 * 本类不引用任何 Minecraft 类型。
 */
public final class SettlementRecord {

    private final int seq;
    private final UUID transactionId;
    private final UUID playerId;
    private final SettlementPhase phase;
    private final int flags;
    private final byte[] payload;

    public SettlementRecord(int seq, UUID transactionId, UUID playerId, SettlementPhase phase,
                            int flags, byte[] payload) {
        this.seq = seq;
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.phase = Objects.requireNonNull(phase, "phase");
        this.flags = flags;
        this.payload = payload == null ? new byte[0] : Arrays.copyOf(payload, payload.length);
    }

    public int seq() {
        return seq;
    }

    public UUID transactionId() {
        return transactionId;
    }

    public UUID playerId() {
        return playerId;
    }

    public SettlementPhase phase() {
        return phase;
    }

    public int flags() {
        return flags;
    }

    public byte[] payload() {
        return Arrays.copyOf(payload, payload.length);
    }

    public int payloadLength() {
        return payload.length;
    }

    public boolean hasPayload() {
        return payload.length > 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SettlementRecord other)) {
            return false;
        }
        return seq == other.seq
                && flags == other.flags
                && phase == other.phase
                && transactionId.equals(other.transactionId)
                && playerId.equals(other.playerId)
                && Arrays.equals(payload, other.payload);
    }

    @Override
    public int hashCode() {
        return Objects.hash(seq, transactionId, playerId, phase, flags) * 31 + Arrays.hashCode(payload);
    }

    @Override
    public String toString() {
        return "Rec[seq=" + seq + " " + phase + " tx=" + transactionId + " payload=" + payload.length + "B]";
    }
}
