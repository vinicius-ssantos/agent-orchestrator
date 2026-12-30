package br.com.vinicius.orchestrator.domain;
import static br.com.vinicius.orchestrator.domain.Contracts.TaskState;
import java.util.Objects;

/** Transições puras; verificações são observações internas, nunca comandos do modelo. */
public final class TaskLifecycle {
    private TaskLifecycle() {}
    public enum Event { DEPENDENCIES_SATISFIED, ADMIT, CLAIM, RESULT, UNCERTAIN, RECONCILED_RESULT,
        RECONCILED_ABSENT, QUALIFY, INTEGRATED, BLOCK, UNBLOCK, REQUEST_CANCEL, CONFIRM_CANCEL, FAIL, RETRY, REPLAN }
    public enum Proof { NONE, DEPENDENCIES, ADMISSION, LEASE, RESULT_REFERENCE, ABSENCE, QUALIFIED_EVIDENCE, SETTLEMENT, PLAN_REVISION }
    public static TaskState next(TaskState s, Event e, Proof p) {
        Objects.requireNonNull(s); Objects.requireNonNull(e); Objects.requireNonNull(p);
        return switch(e) {
            case REPLAN -> require((s==TaskState.READY || s==TaskState.PLANNED) && p==Proof.PLAN_REVISION,TaskState.PLANNED);
            case DEPENDENCIES_SATISFIED -> require(s==TaskState.PLANNED && p==Proof.DEPENDENCIES,TaskState.READY);
            case ADMIT -> require(s==TaskState.READY && p==Proof.ADMISSION,TaskState.ADMITTED);
            case CLAIM -> require(s==TaskState.ADMITTED && p==Proof.LEASE,TaskState.RUNNING);
            case RESULT -> require(s==TaskState.RUNNING && p==Proof.RESULT_REFERENCE,TaskState.VERIFYING);
            case UNCERTAIN -> require(s==TaskState.RUNNING || s==TaskState.CANCELLING,TaskState.RECONCILING);
            case RECONCILED_RESULT -> require(s==TaskState.RECONCILING && p==Proof.RESULT_REFERENCE,TaskState.VERIFYING);
            case RECONCILED_ABSENT -> require(s==TaskState.RECONCILING && p==Proof.ABSENCE,TaskState.READY);
            case QUALIFY -> require(s==TaskState.VERIFYING && p==Proof.QUALIFIED_EVIDENCE,TaskState.QUALIFIED);
            case INTEGRATED -> require(s==TaskState.QUALIFIED && p==Proof.SETTLEMENT,TaskState.COMPLETED);
            case BLOCK -> require(s==TaskState.READY || s==TaskState.ADMITTED || s==TaskState.RECONCILING,TaskState.BLOCKED);
            case UNBLOCK -> require(s==TaskState.BLOCKED && p==Proof.ABSENCE,TaskState.READY);
            case REQUEST_CANCEL -> require(s!=TaskState.COMPLETED && s!=TaskState.CANCELLED && s!=TaskState.FAILED && s!=TaskState.CANCELLING,TaskState.CANCELLING);
            case CONFIRM_CANCEL -> require(s==TaskState.CANCELLING && p==Proof.SETTLEMENT,TaskState.CANCELLED);
            case FAIL -> require((s==TaskState.VERIFYING || s==TaskState.READY) && p==Proof.SETTLEMENT,TaskState.FAILED);
            case RETRY -> require(s==TaskState.VERIFYING && p==Proof.SETTLEMENT,TaskState.READY);
        };
    }
    private static TaskState require(boolean ok,TaskState target) {
        if(!ok) throw new IllegalStateException("transicao de tarefa negada");
        return target;
    }
}
