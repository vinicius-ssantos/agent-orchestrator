package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.TaskState;
import br.com.vinicius.orchestrator.domain.ExecutionContracts.Capability;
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
    private final JdbcPrStore prs;
    private final String tool;
    private final KeContext ke;
    private final ClaudeClient claude;
    private final JdbcClaudeStore asks;
    private final String worker,credential;
    final Map<Outcome,LongAdder> ticks=new ConcurrentHashMap<>();
    final LongAdder errors=new LongAdder();

    Loop(DataSource ds,String worker,String credential,Duration stepDelay){
        this(ds,worker,credential,stepDelay,null);
    }
    /** Com github, o processo executa só github.pr; sem ele, só fixture.hash. */
    Loop(DataSource ds,String worker,String credential,Duration stepDelay,GitHubPr github){
        this(ds,worker,credential,stepDelay,github,null);
    }
    /** ke é opcional: só acrescenta referências ao corpo do PR. */
    Loop(DataSource ds,String worker,String credential,Duration stepDelay,GitHubPr github,KeContext ke){
        this(ds,worker,credential,stepDelay,github,ke,null);
    }
    /** Com claude, o processo executa só claude.ask. */
    static Loop forClaude(DataSource ds,String worker,String credential,Duration stepDelay,ClaudeClient claude){
        return new Loop(ds,worker,credential,stepDelay,null,null,Objects.requireNonNull(claude));
    }
    private Loop(DataSource ds,String worker,String credential,Duration stepDelay,GitHubPr github,KeContext ke,ClaudeClient claude){
        this.ke=ke;
        this.claude=claude;
        this.asks=new JdbcClaudeStore(ds);
        this.prs=new JdbcPrStore(ds);
        this.tool=(claude!=null?Capability.CLAUDE_ASK:github==null?Capability.FIXTURE_HASH:Capability.GITHUB_PR).tool();
        this.goals=new JdbcGoalStore(ds);
        this.admission=new JdbcAdmissionStore(ds);
        this.reports=new JdbcReportStore(ds);
        var executor=claude!=null?new LocalHashExecutor(admission,this::answer)
            :github==null?new LocalHashExecutor(admission):new LocalHashExecutor(admission,bytes->open(github,bytes));
        this.coordinator=new FixtureCoordinator(goals,executor,()->pause(stepDelay));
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
    /** Grant ausente, revogado, expirado, sem saldo ou de outro orçamento: mapa vazio, zero claim. */
    private Map<String,Work> work(String goal){
        if(credential==null)return Map.of();
        var scope=admission.scope(credential).orElse(null);
        if(scope==null||!scope.tool().equals(tool))return Map.of();
        if(!admission.funds(Wave.TENANT,goal,credential))return Map.of();
        var ask=asks.find(Wave.TENANT,goal).orElse(null);
        if(ask!=null||claude!=null)return claudeWork(goal,scope,ask);
        var pr=prs.find(Wave.TENANT,goal).orElse(null);
        if(pr!=null&&!(tool.equals(Capability.GITHUB_PR.tool())&&PrRequest.parse(pr.body()).repository().equals(scope.repository())))return Map.of();
        if(pr==null&&!tool.equals(Capability.FIXTURE_HASH.tool()))return Map.of();
        var map=new HashMap<String,Work>();
        for(var t:goals.tasks(Wave.TENANT,goal)){
            if(t.state()==TaskState.READY||t.state()==TaskState.ADMITTED)
                map.put(t.taskId(),pr==null?new Work(Wave.SOURCE,Wave.WORKSPACE,credential,input(goal,t.taskId()))
                    :new Work(Wave.repository(scope.repository()),Wave.WORKSPACE,credential,
                        pr.body().getBytes(java.nio.charset.StandardCharsets.UTF_8),Capability.GITHUB_PR));
        }
        return map;
    }
    private Map<String,Work> claudeWork(String goal,JdbcAdmissionStore.Scope scope,JdbcClaudeStore.Run ask){
        if(ask==null||claude==null||!claude.ready())return Map.of();
        var map=new HashMap<String,Work>();
        for(var t:goals.tasks(Wave.TENANT,goal))
            if(t.state()==TaskState.READY||t.state()==TaskState.ADMITTED)
                map.put(t.taskId(),new Work(Wave.repository(scope.repository()),Wave.WORKSPACE,credential,
                    ask.body().getBytes(java.nio.charset.StandardCharsets.UTF_8),Capability.CLAUDE_ASK));
        return map;
    }
    /** Só devolve o hash com a resposta guardada. Falha fica registrada e não é repetida sozinha. */
    private String answer(byte[] bytes){
        var request=ClaudeRequest.parse(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
        var session=request.resume().isEmpty()?null:asks.find(Wave.TENANT,request.resume()).map(JdbcClaudeStore.Run::sessionId).orElse(null);
        var a=claude.ask(request.prompt(),session);
        asks.finish(Wave.TENANT,request.goal(),a.sessionId(),a.text(),a.outcome(),a.usage());
        if(!a.outcome().equals("ok"))throw new IllegalStateException("claude: "+a.outcome());
        return Wave.sha256(bytes);
    }
    /** Só devolve o hash depois que o PR existe e a URL foi guardada. */
    private String open(GitHubPr github,byte[] bytes){
        var body=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
        var request=PrRequest.parse(body);
        PrPolicy.check(request); // regra endurecida depois do envio também vale
        prs.url(Wave.TENANT,request.goal(),github.open(request,Wave.sha256(bytes),()->ke==null?"":ke.note(request)));
        return Wave.sha256(bytes);
    }
    private byte[] input(String goal,String task){
        if(!task.equals(Wave.REPORT_TASK))return Wave.input(goal,task);
        return reports.find(Wave.TENANT,goal).orElseThrow(()->new IllegalStateException("relatorio ausente"))
            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
