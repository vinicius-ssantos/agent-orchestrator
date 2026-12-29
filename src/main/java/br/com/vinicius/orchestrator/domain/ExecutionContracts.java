package br.com.vinicius.orchestrator.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import static br.com.vinicius.orchestrator.domain.Contracts.*;

/** Porta v1 de execução. Intenção, nunca identidade/grant. Somente capacidade de laboratório nesta fase. */
public final class ExecutionContracts {
    private ExecutionContracts(){}
    public enum Capability {
        FIXTURE_HASH("fixture.hash",Contracts.Capability.READ),
        GITHUB_PR("github.pr",Contracts.Capability.EDIT_WORKSPACE),
        CLAUDE_ASK("claude.ask",Contracts.Capability.READ);
        private final String tool;
        private final Contracts.Capability action;
        Capability(String tool,Contracts.Capability action){this.tool=tool;this.action=action;}
        public Contracts.Capability action(){return action;}
        public String tool(){return tool;}
    }
    public enum Status { RESERVED, STARTED, COMPLETED, CANCELLED, UNKNOWN }
    public enum UsageStatus { KNOWN, UNKNOWN }
    public record Request(int schemaVersion,UUID operationId,String goalId,String taskId,UUID attemptId,
                          String workerId,long expectedFence,long expectedTaskVersion,Source source,
                          String workspaceRef,Capability capability,String tool,Instant deadline,
                          int maxTurns,int maxToolCalls,int maxInputBytes,String inputDigest) {
        public Request {
            if(schemaVersion!=VERSION)throw new IllegalArgumentException("versao");
            Objects.requireNonNull(operationId);Objects.requireNonNull(attemptId);
            Contracts.id(goalId);Contracts.id(taskId);Contracts.id(workerId);Contracts.id(workspaceRef);
            Objects.requireNonNull(source);Objects.requireNonNull(deadline);
            if(expectedFence<1||expectedTaskVersion<0||capability==null||!capability.tool().equals(tool)
                ||maxTurns!=1||maxToolCalls!=1||maxInputBytes<1||maxInputBytes>4096
                ||inputDigest==null||!inputDigest.matches("[0-9a-f]{64}"))
                throw new IllegalArgumentException("contrato de fixture invalido");
        }
    }
    public record Result(UUID operationId,Status status,UsageStatus usageStatus,Long observedUnits,String resultDigest,long eventCursor) {
        public Result {
            Objects.requireNonNull(operationId);Objects.requireNonNull(status);Objects.requireNonNull(usageStatus);
            if(eventCursor<1|| (usageStatus==UsageStatus.UNKNOWN)!=(observedUnits==null)
                || (observedUnits!=null&&(observedUnits<0||observedUnits>1))
                || (status==Status.COMPLETED)!=(resultDigest!=null)
                || (resultDigest!=null&&!resultDigest.matches("[0-9a-f]{64}")))
                throw new IllegalArgumentException("resultado invalido");
        }
    }
    public record Event(long seq,String type) {
        public Event {if(seq<1)throw new IllegalArgumentException("seq");Contracts.id(type);}
    }
    /** Credencial recebida por fronteira confiável; não está em Request, eventos ou resultado. */
    public interface ExecutorPort {
        Result reserve(String credential,Request request);
        Result start(String credential,Request request,byte[] input);
        Result status(String credential,UUID operationId);
        Result inspect(String credential,UUID operationId);
        java.util.List<Event> events(String credential,UUID operationId,long after);
        Result cancel(String credential,UUID operationId);
    }
}
