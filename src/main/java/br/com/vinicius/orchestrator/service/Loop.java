package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.TaskState;
import br.com.vinicius.orchestrator.persistence.*;
import br.com.vinicius.orchestrator.persistence.FixtureCoordinator.Outcome;
import br.com.vinicius.orchestrator.persistence.FixtureCoordinator.Work;
import javax.sql.DataSource;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Uma passada sobre os objetivos abertos. Sem credencial é o coordenador (ativa,
 * expira e reconcilia); com credencial é o worker, que também reivindica tarefas.
 */
final class Loop {
    private final JdbcGoalStore goals;
    private final JdbcAdmissionStore admission;
    private final FixtureCoordinator coordinator;
    private final JdbcReportStore reports;
    private final String worker,credential;
    final Map<Outcome,LongAdder> ticks=new ConcurrentHashMap<>();
    final LongAdder errors=new LongAdder();

    Loop(DataSource ds,String worker,String credential,Duration stepDelay){
        this.goals=new JdbcGoalStore(ds);
        this.admission=new JdbcAdmissionStore(ds);
        this.reports=new JdbcReportStore(ds);
        this.coordinator=new FixtureCoordinator(goals,new LocalHashExecutor(admission),()->pause(stepDelay));
        this.worker=worker;this.credential=credential;
    }
    private static void pause(Duration d){
        try{Thread.sleep(d);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("interrompido",e);}
    }
    /** Retorna true se alguma coisa avançou. Falha de um objetivo não bloqueia os demais. */
    boolean once(){
        boolean progressed=false;
        for(var goal:goals.openGoals(Wave.TENANT)){
            try{
                var tick=coordinator.tick(Wave.TENANT,goal,worker,work(goal));
                ticks.computeIfAbsent(tick.outcome(),k->new LongAdder()).increment();
                progressed|=tick.outcome()==Outcome.PROGRESSED;
            }catch(IllegalStateException|JdbcAdmissionStore.Denied e){
                // CAS perdido para outra réplica é esperado; a próxima passada relê o estado.
                errors.increment();
                System.err.println("tick goal="+goal+" erro="+e.getMessage());
            }
        }
        return progressed;
    }
    /** Grant ausente, revogado, expirado ou sem orçamento: mapa vazio, zero claim. */
    private Map<String,Work> work(String goal){
        if(credential==null||!admission.admissible(credential))return Map.of();
        var map=new HashMap<String,Work>();
        for(var t:goals.tasks(Wave.TENANT,goal)){
            if(t.state()==TaskState.READY||t.state()==TaskState.ADMITTED)
                map.put(t.taskId(),new Work(Wave.SOURCE,Wave.WORKSPACE,credential,input(goal,t.taskId())));
        }
        return map;
    }
    private byte[] input(String goal,String task){
        if(!task.equals(Wave.REPORT_TASK))return Wave.input(goal,task);
        return reports.find(Wave.TENANT,goal).orElseThrow(()->new IllegalStateException("relatorio ausente"))
            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
