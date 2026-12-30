package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.ExecutionContracts;
import br.com.vinicius.orchestrator.domain.ExecutionContracts.Request;
import br.com.vinicius.orchestrator.domain.ExecutionContracts.Status;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Um tick explícito e limitado, exclusivamente para a fixture de hash.
 * Não é scheduler de background, issuer de grants, SDK ou executor externo.
 * O mapa de trabalho vem de bootstrap confiável, jamais do modelo.
 */
public final class FixtureCoordinator {
    public enum Outcome { PROGRESSED, WAITING, TERMINAL, DENIED, UNKNOWN }
    /** Corpo determinístico de fixture.hash na onda 1, inclusive para verificações de novas revisões. */
    public static byte[] input(String goal,String task){
        return ("wave1\n"+goal+"\n"+task).getBytes(StandardCharsets.UTF_8);
    }
    public record Tick(Outcome outcome,String taskId) {}
    public static final class Work {
        private final Source source;
        private final String workspace,credential;
        private final byte[] input;
        private final ExecutionContracts.Capability capability;
        public Work(Source source,String workspace,String credential,byte[] input){
            this(source,workspace,credential,input,ExecutionContracts.Capability.FIXTURE_HASH);
        }
        public Work(Source source,String workspace,String credential,byte[] input,ExecutionContracts.Capability capability){
            this.capability=Objects.requireNonNull(capability);
            this.source=Objects.requireNonNull(source);
            if(workspace==null||!workspace.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}")
                ||credential==null||!credential.matches("[A-Za-z0-9_-]{43,128}")
                ||input==null||input.length>4096)throw new IllegalArgumentException("fixture invalida");
            this.workspace=workspace;this.credential=credential;this.input=input.clone();
        }
        @Override public String toString(){return "Work[REDACTED]";}
    }
    private final JdbcGoalStore goals;
    private final LocalHashExecutor executor;
    private final Runnable beforeStart;
    public FixtureCoordinator(JdbcGoalStore goals,LocalHashExecutor executor){this(goals,executor,()->{});}
    /** beforeStart roda entre a reserva e o start; usado só para ensaios de retomada. */
    public FixtureCoordinator(JdbcGoalStore goals,LocalHashExecutor executor,Runnable beforeStart){
        this.goals=Objects.requireNonNull(goals);this.executor=Objects.requireNonNull(executor);
        this.beforeStart=Objects.requireNonNull(beforeStart);
    }
    public Tick tick(String tenant,String goal,String worker,Map<String,Work> configured){
        var work=Map.copyOf(configured);
        if(work.size()>256||work.keySet().stream().anyMatch(s->!s.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}")))
            throw new IllegalArgumentException("mapa de fixture invalido");
        var g=goals.admissionFixtureStatus(tenant,goal);
        if(Set.of(GoalState.COMPLETED,GoalState.CANCELLED,GoalState.FAILED).contains(g.state()))
            return new Tick(Outcome.TERMINAL,null);
        if(g.state()==GoalState.PLANNED){
            goals.activate(tenant,goal,g.version());return new Tick(Outcome.PROGRESSED,null);
        }
        goals.expire(tenant,goal);
        for(var t:goals.tasks(tenant,goal)){
            if(t.state()!=TaskState.RUNNING&&t.state()!=TaskState.RECONCILING)continue;
            var next=goals.reconcileAdmissionFixture(tenant,goal,t.taskId(),t.version());
            if(next.version()!=t.version())return new Tick(Outcome.PROGRESSED,t.taskId());
        }
        g=goals.admissionFixtureStatus(tenant,goal);
        if(Set.of(GoalState.COMPLETED,GoalState.CANCELLED,GoalState.FAILED).contains(g.state()))
            return new Tick(Outcome.TERMINAL,null);
        if(g.state()==GoalState.CANCELLING){
            if(goals.tasks(tenant,goal).stream().allMatch(t->Set.of(TaskState.COMPLETED,TaskState.CANCELLED,TaskState.FAILED).contains(t.state()))){
                goals.confirmCancel(tenant,goal,g.version());return new Tick(Outcome.PROGRESSED,null);
            }
            return new Tick(Outcome.WAITING,null);
        }
        if(g.state()!=GoalState.ACTIVE||work.isEmpty())return new Tick(Outcome.WAITING,null);
        // Uma chamada a modelo passa de 30 s; o lease fica abaixo dos 150 s do healthz.
        var lease=Duration.ofSeconds(work.values().stream().anyMatch(x->x.capability==ExecutionContracts.Capability.CLAUDE_ASK)?130:30);
        var claimed=goals.claimAdmissionFixture(tenant,goal,worker,lease,work.keySet());
        if(claimed.isEmpty())return new Tick(Outcome.WAITING,null);
        var l=claimed.orElseThrow();
        var w=work.get(l.taskId());
        // Identidade de operação por tentativa, não pelo texto ou resultado do modelo.
        var operation=UUID.nameUUIDFromBytes(("ao-fixture-v1:"+tenant+":"+goal+":"+l.attemptId()).getBytes(StandardCharsets.UTF_8));
        var r=new Request(1,operation,goal,l.taskId(),l.attemptId(),l.worker(),l.fence(),l.version(),
            w.source,w.workspace,w.capability,w.capability.tool(),l.expires().minusMillis(100),
            1,1,4096,Migration.sha256(w.input));
        try{
            if(executor.reserve(w.credential,r).status()!=Status.RESERVED)return new Tick(Outcome.UNKNOWN,l.taskId());
            beforeStart.run();
            var result=executor.start(w.credential,r,w.input);
            if(result.status()!=Status.COMPLETED)return new Tick(Outcome.UNKNOWN,l.taskId());
            var settled=goals.reconcileAdmissionFixture(tenant,goal,l.taskId(),l.version());
            return new Tick(settled.state()==TaskState.COMPLETED?Outcome.PROGRESSED:Outcome.WAITING,l.taskId());
        }catch(JdbcAdmissionStore.Denied denied){
            // Não força nova tentativa nem transforma incerteza em falha definitiva.
            return new Tick(Outcome.DENIED,l.taskId());
        }
    }
}
