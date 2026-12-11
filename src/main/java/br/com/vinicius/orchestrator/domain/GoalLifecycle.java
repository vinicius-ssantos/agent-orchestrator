package br.com.vinicius.orchestrator.domain;

import java.time.Instant;
import java.util.*;
import static br.com.vinicius.orchestrator.domain.Contracts.*;

/** Máquina de estados pura: sem I/O, credenciais, SDK, inferência ou despacho. */
public final class GoalLifecycle {
    private GoalLifecycle() {}
    public enum Action { ACTIVATE, PAUSE, RESUME, REQUEST_CANCEL, CONFIRM_CANCEL, BLOCK, FAIL, COMPLETE }
    public record Command(UUID eventId,long expectedVersion,Action action) {
        public Command { Objects.requireNonNull(eventId); Objects.requireNonNull(action); if(expectedVersion<0) throw new IllegalArgumentException("versao"); }
    }
    /** Resultado emitido apenas por fronteira confiável de verificação, nunca deserializado de pedido de agente. */
    public enum Verification { NONE, NO_ACTIVE_ATTEMPTS, ALL_TASKS_QUALIFIED }
    public record Snapshot(GoalState state,long version) {
        public Snapshot { Objects.requireNonNull(state); if(version<0) throw new IllegalArgumentException("versao"); }
    }
    public static GoalState next(GoalState state, Action action, Verification verification) {
        Objects.requireNonNull(state); Objects.requireNonNull(action); Objects.requireNonNull(verification);
        if(state==GoalState.CANCELLED || state==GoalState.COMPLETED || state==GoalState.FAILED) throw invalid();
        return switch(action) {
            case ACTIVATE -> require(state==GoalState.PLANNED, GoalState.ACTIVE);
            case PAUSE -> require(state==GoalState.ACTIVE,GoalState.PAUSED);
            case RESUME -> require(state==GoalState.PAUSED || state==GoalState.BLOCKED,GoalState.ACTIVE);
            case REQUEST_CANCEL -> require(state!=GoalState.CANCELLING,GoalState.CANCELLING);
            case CONFIRM_CANCEL -> require(state==GoalState.CANCELLING && verification==Verification.NO_ACTIVE_ATTEMPTS,GoalState.CANCELLED);
            case BLOCK -> require(state==GoalState.ACTIVE,GoalState.BLOCKED);
            case FAIL -> require(state==GoalState.ACTIVE && verification==Verification.NO_ACTIVE_ATTEMPTS,GoalState.FAILED);
            case COMPLETE -> require(state==GoalState.ACTIVE && verification==Verification.ALL_TASKS_QUALIFIED,GoalState.COMPLETED);
        };
    }
    private static GoalState require(boolean ok,GoalState result) { if(!ok) throw invalid(); return result; }
    private static IllegalStateException invalid() { return new IllegalStateException("transicao negada"); }
    /** Replay determinístico de journal, com identificação de comandos conflitantes. */
    public static final class Aggregate {
        private final String goalId;
        private Snapshot snapshot = new Snapshot(GoalState.PLANNED,0);
        private final Map<UUID, Applied> applied = new LinkedHashMap<>();
        private record Applied(Command command, Verification verification, JournalEvent event) {}
        public Aggregate(String goalId) { this.goalId=Contracts.id(goalId); }
        public synchronized Snapshot snapshot() { return snapshot; }
        public synchronized List<JournalEvent> journal() { return applied.values().stream().map(Applied::event).toList(); }
        public synchronized JournalEvent apply(Command command,Verification verification,Instant now) {
            Objects.requireNonNull(command); Objects.requireNonNull(verification); Objects.requireNonNull(now);
            var old=applied.get(command.eventId());
            if(old!=null) {
                if(!old.command.equals(command) || old.verification!=verification) throw new IllegalStateException("eventId conflitante");
                return old.event;
            }
            if(command.expectedVersion()!=snapshot.version()) throw new IllegalStateException("versao desatualizada");
            var n=next(snapshot.state(),command.action(),verification);
            long v=Math.addExact(snapshot.version(),1);
            var event=new JournalEvent(VERSION,command.eventId(),goalId,v,snapshot.state(),n,now);
            applied.put(command.eventId(),new Applied(command,verification,event));
            snapshot=new Snapshot(n,v);
            return event;
        }
    }
}
