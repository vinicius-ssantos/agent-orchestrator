package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.LocalPreflight;
import br.com.vinicius.orchestrator.domain.Contracts;
import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner;
import br.com.vinicius.orchestrator.persistence.*;
import br.com.vinicius.orchestrator.domain.AnalysisAdmission;
import br.com.vinicius.orchestrator.domain.Experience;
import br.com.vinicius.orchestrator.domain.Integration;
import br.com.vinicius.orchestrator.domain.ReviewPolicy;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.*;
import java.util.*;

/**
 * Onda 1: um tenant, uma fonte sintética, um workspace e a ferramenta fixture.hash.
 * A entrada de cada tarefa é derivada da identidade dela; nada vem de modelo ou prompt.
 */
public final class Wave {
    static final String TENANT="platform", WORKSPACE="wave1", POLICY="wave1", PRINCIPAL="operator";
    static final String REPORT_TASK="report.expiry";
    static final Source SOURCE=new Source("internal/wave1","0".repeat(40));
    private final JdbcGoalStore goals;
    private final JdbcPlanStore plans;
    private final UsageLedger ledger;
    private final JdbcAdmissionStore admission;
    private final JdbcReportStore reports;
    private final JdbcPrStore prs;
    private final JdbcClaudeStore asks;
    private final JdbcKnowledgeStore knowledge;
    private final JdbcToolStore toolStore;
    private String grantPrincipal=PRINCIPAL;
    /** AO-11: principal dos próximos grants, igual ao que a autoridade de identidade comprova. */
    public Wave grantTo(String principal){this.grantPrincipal=Objects.requireNonNull(principal);return this;}
    public Wave(DataSource ds){
        this.plans=new JdbcPlanStore(ds);
        this.ledger=new UsageLedger(ds);
        this.knowledge=new JdbcKnowledgeStore(ds);
        this.toolStore=new JdbcToolStore(ds);
        this.goals=new JdbcGoalStore(ds);this.admission=new JdbcAdmissionStore(ds);this.reports=new JdbcReportStore(ds);this.prs=new JdbcPrStore(ds);this.asks=new JdbcClaudeStore(ds);
    }
    static final String PR_TASK="github.pr", CLAUDE_TASK="claude.ask";
    static final Source CLAUDE_SOURCE=new Source("internal/claude","0".repeat(40));
    static Source repository(String name){return new Source(name,"0".repeat(40));}

    static byte[] input(String goal,String task){
        return FixtureCoordinator.input(goal,task);
    }
    static String sha256(byte[] bytes){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }

    /** Delegação explícita do operador: orçamento imutável e grant com validade curta. */
    public UUID delegate(String budget,long units,Duration ttl,String credential){
        return delegate(budget,units,ttl,credential,SOURCE,"fixture.hash");
    }
    /** Autoriza abrir PRs em um único repositório. Dê folga de unidades: tentativa incerta retém uma. */
    public UUID delegatePr(String budget,long units,Duration ttl,String credential,String repository){
        return delegate(budget,units,ttl,credential,repository(repository.toLowerCase(Locale.ROOT)),PR_TASK);
    }
    private UUID delegate(String budget,long units,Duration ttl,String credential,Source source,String tool){
        if(ttl.isNegative()||ttl.isZero()||ttl.compareTo(Duration.ofDays(7))>0)throw new IllegalArgumentException("ttl ate 7 dias");
        admission.createBudget(TENANT,budget,units);
        UUID grant=UUID.randomUUID();
        admission.provisionGrant(new JdbcAdmissionStore.Grant(TENANT,grant,grantPrincipal,source,WORKSPACE,POLICY,budget,Instant.now().plus(ttl)),credential,tool);
        return grant;
    }
    /** Autoriza perguntas ao Claude pela assinatura; cada pergunta consome uma unidade. */
    public UUID delegateClaude(String budget,long units,Duration ttl,String credential){
        return delegate(budget,units,ttl,credential,CLAUDE_SOURCE,CLAUDE_TASK);
    }
    public void ask(String goal,String budget,Duration deadline,String prompt,String resume){
        var request=new ClaudeRequest(goal,prompt,resume);
        PrPolicy.refuseSecrets(prompt);
        var body=request.body();
        asks.save(TENANT,goal,body);
        var task=new Task(1,CLAUDE_TASK,CLAUDE_SOURCE,WORKSPACE,Set.of(),50,1);
        var g=new Goal(1,goal,null,"claude.ask",List.of(CLAUDE_SOURCE),Set.of(Contracts.Capability.READ),
            List.of("resposta guardada"),POLICY,budget,Instant.now().plus(deadline));
        goals.submitAdmissionFixture(TENANT,g,new Plan(1,goal,1,List.of(task)),
            Map.of(CLAUDE_TASK,sha256(body.getBytes(StandardCharsets.UTF_8))));
    }
    public void revoke(UUID grant){admission.revoke(TENANT,grant);}

    /** Cada item é "tarefa" ou "tarefa:dep1+dep2". */
    public void submit(String goal,String budget,Duration deadline,List<String> specs){
        if(specs.stream().map(s->s.split(":",2)[0]).anyMatch(s->s.equals(REPORT_TASK)||s.equals(PR_TASK)||s.equals(CLAUDE_TASK)))throw new IllegalArgumentException("tarefa reservada");
        submit(goal,budget,deadline,specs,task->input(goal,task));
    }
    /** O template descreve etapas locais. Cada execução continua exigindo grant de fixture.hash. */
    public void plan(String goal,String budget,Duration deadline,DeterministicPlanner.Template template,String parent){
        var g=new Goal(1,goal,parent,"wave1",List.of(SOURCE),Set.of(Contracts.Capability.READ),
            List.of("digest deterministico"),POLICY,budget,Instant.now().plus(deadline));
        var plan=DeterministicPlanner.initial(g,template,WORKSPACE);
        var expected=new HashMap<String,String>();
        for(var task:plan.tasks())expected.put(task.taskId(),sha256(input(goal,task.taskId())));
        goals.submitAdmissionFixture(TENANT,g,plan,expected);
    }
    /**
     * AO-23: submete um plano proposto por um modelo externo. O serviço não chama modelo; a proposta
     * passa pela validação estrita e só então vira objetivo de fixture.hash, que ainda exige grant.
     */
    public void propose(String goal,String budget,Duration deadline,String json){
        var g=new Goal(1,goal,null,"wave1",List.of(SOURCE),Set.of(Contracts.Capability.READ),
            List.of("digest deterministico"),POLICY,budget,Instant.now().plus(deadline));
        var b=admission.budget(TENANT,budget);
        var plan=PlanProposal.parse(json,g,WORKSPACE,b.limit()-b.reserved()-b.spent());
        var expected=new HashMap<String,String>();
        for(var task:plan.tasks()){
            if(Set.of(REPORT_TASK,PR_TASK,CLAUDE_TASK).contains(task.taskId()))throw new IllegalArgumentException("tarefa reservada");
            expected.put(task.taskId(),sha256(input(goal,task.taskId())));
        }
        goals.submitAdmissionFixture(TENANT,g,plan,expected);
    }
    /** AO-27: próximo passo de uma revisão. Testes só contam como aprovados com objetivo concluído e evidenciado. */
    public ReviewPolicy.Verdict review(String goal,ReviewPolicy.Risk risk,String reviewer,int findings,int corrections){
        var state=goals.admissionFixtureStatus(TENANT,goal).state();
        boolean passed=state==GoalState.COMPLETED&&goals.evidence(TENANT,goal).size()==goals.tasks(TENANT,goal).size();
        return ReviewPolicy.decide(risk,PRINCIPAL,reviewer,passed,findings,corrections);
    }
    /**
     * AO-29: admite ou recusa uma investigação somente leitura. Não executa análise e não reserva
     * orçamento; só confere o saldo. Vazio significa admitida.
     */
    public Optional<AnalysisAdmission.Refusal> analyze(String budget,AnalysisAdmission.Request request){
        var b=admission.budget(TENANT,budget);
        var refused=new AnalysisAdmission().admit(request,Instant.now(),b.limit()-b.reserved()-b.spent());
        if(refused.isPresent())return refused;
        return knowledge.remember(TENANT,request.requestId(),request.source(),request.units())
            ?Optional.empty():Optional.of(AnalysisAdmission.Refusal.DUPLICATE);
    }
    /** AO-31: catálogo de ferramentas. Admitir não concede grant nem executa a ferramenta. */
    public boolean admitTool(String name,String schemaDigest){return toolStore.admit(TENANT,name,schemaDigest);}
    public void revokeTool(String name){toolStore.revoke(TENANT,name);}
    public Optional<br.com.vinicius.orchestrator.domain.ToolCatalog.Refusal> checkTool(String name,String schemaDigest){
        return toolStore.check(TENANT,name,schemaDigest);
    }
    /** AO-30: candidatas a partir das evidências. A promoção é do KE. */
    public List<Experience> experience(String goal){
        goals.admissionFixtureStatus(TENANT,goal);
        return knowledge.propose(TENANT,goal);
    }
    public int invalidateExperience(String repository,String currentSha,boolean accessRevoked){
        var source=new Source(repository,currentSha);
        return knowledge.invalidate(TENANT,source.repository(),source.commitSha(),accessRevoked);
    }
    /**
     * AO-32: conferência antes de integrar. O serviço não tem Git Authority, então a autorização é
     * sempre negada aqui e o pedido não pode declará-la.
     */
    public static Set<Integration.Blocker> integrationBlockers(String json){
        var n=strict(json,Set.of("expectedHead","actualHead","baseCurrent","requiredChecks","checks","reviewed"));
        var required=new HashSet<String>();
        for(var name:n.get("requiredChecks"))required.add(text(name));
        var checks=new ArrayList<Integration.Check>();
        for(var c:n.get("checks")){
            fields(c,Set.of("name","sha","success"));
            checks.add(new Integration.Check(text(c.get("name")),text(c.get("sha")),bool(c.get("success"))));
        }
        return Integration.blockers(new Integration.Request(text(n.get("expectedHead")),text(n.get("actualHead")),
            bool(n.get("baseCurrent")),required,checks,bool(n.get("reviewed")),false));
    }
    /** AO-19: pedido de preflight de modelo local. Só compara os números informados; não mede nem executa. */
    public static Set<LocalPreflight.Refusal> localPreflight(String json){
        var n=strict(json,Set.of("model","host","requiredLevel"));
        var model=n.get("model");fields(model,Set.of("digest","ramBytes","vramBytes","qualifiedLevel"));
        var host=n.get("host");fields(host,Set.of("installedDigest","freeRamBytes","freeVramBytes"));
        return LocalPreflight.check(
            new LocalPreflight.Model(text(model.get("digest")),count(model.get("ramBytes")),count(model.get("vramBytes")),
                Math.toIntExact(count(model.get("qualifiedLevel")))),
            new LocalPreflight.Host(text(host.get("installedDigest")),count(host.get("freeRamBytes")),count(host.get("freeVramBytes"))),
            Math.toIntExact(count(n.get("requiredLevel"))));
    }
    private static long count(JsonNode n){
        if(!n.isIntegralNumber()||!n.canConvertToLong()||n.asLong()<0)throw new IllegalArgumentException("pedido inválido");
        return n.asLong();
    }
    /** AO-29: formato do pedido vindo do KE. */
    public static AnalysisAdmission.Request analysisRequest(String json){
        var n=strict(json,Set.of("requestId","chain","repository","commitSha","capabilities","deadline","units"));
        var chain=new ArrayList<String>();
        for(var c:n.get("chain"))chain.add(text(c));
        var capabilities=new HashSet<Contracts.Capability>();
        for(var c:n.get("capabilities"))capabilities.add(Contracts.Capability.valueOf(text(c)));
        if(!n.get("units").isIntegralNumber())throw new IllegalArgumentException("pedido inválido");
        return new AnalysisAdmission.Request(UUID.fromString(text(n.get("requestId"))),chain,
            new Source(text(n.get("repository")),text(n.get("commitSha"))),capabilities,
            Instant.parse(text(n.get("deadline"))),n.get("units").asLong());
    }
    private static JsonNode strict(String json,Set<String> expected){
        if(json==null||json.length()>16_384)throw new IllegalArgumentException("pedido inválido");
        try{
            var root=new ObjectMapper().reader().with(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .with(tools.jackson.core.StreamReadFeature.STRICT_DUPLICATE_DETECTION).readTree(json);
            fields(root,expected);
            return root;
        }catch(tools.jackson.core.JacksonException e){throw new IllegalArgumentException("pedido inválido");}
    }
    private static void fields(JsonNode n,Set<String> expected){
        if(n==null||!n.isObject()||!new HashSet<>(n.propertyNames()).equals(expected))throw new IllegalArgumentException("pedido inválido");
    }
    private static String text(JsonNode n){
        if(!n.isString())throw new IllegalArgumentException("pedido inválido");
        return n.asString();
    }
    private static boolean bool(JsonNode n){
        if(!n.isBoolean())throw new IllegalArgumentException("pedido inválido");
        return n.asBoolean();
    }
    public JdbcPlanStore.Revision replan(String goal,DeterministicPlanner.Change change){
        goals.admissionFixtureStatus(TENANT,goal);
        return plans.replan(TENANT,goal,change);
    }
    /**
     * Relatório de validades: o texto é montado aqui, guardado e vira a entrada da tarefa.
     * O worker só o sela sob grant e orçamento; não há ferramenta, rede nem leitura externa nova.
     */
    public void report(String goal,String budget,Duration deadline,java.time.LocalDate today,List<String> lines){
        var body=ExpiryReport.render(today,lines);
        var bytes=body.getBytes(StandardCharsets.UTF_8);
        if(bytes.length>4096)throw new IllegalArgumentException("relatorio acima de 4096 bytes");
        // Antes do objetivo: o worker nunca vê a tarefa sem o texto.
        reports.save(TENANT,goal,body);
        submit(goal,budget,deadline,List.of(REPORT_TASK),task->bytes);
    }
    /** Pede um PR. O texto vem de quem pede; o worker só o publica, sob grant e orçamento. */
    public void pr(String goal,String budget,Duration deadline,String repository,String path,String title,String content){
        var request=new PrRequest(goal,repository.toLowerCase(Locale.ROOT),path,title,content);
        PrPolicy.check(request);
        var body=request.body();
        // Antes do objetivo: o worker nunca vê a tarefa sem o pedido.
        prs.save(TENANT,goal,body);
        var source=repository(request.repository());
        var task=new Task(1,PR_TASK,source,WORKSPACE,Set.of(),50,3);
        var g=new Goal(1,goal,null,"github.pr",List.of(source),Set.of(Contracts.Capability.EDIT_WORKSPACE),
            List.of("PR aberto para revisao"),POLICY,budget,Instant.now().plus(deadline));
        goals.submitAdmissionFixture(TENANT,g,new Plan(1,goal,1,List.of(task)),
            Map.of(PR_TASK,sha256(body.getBytes(StandardCharsets.UTF_8))));
    }
    private void submit(String goal,String budget,Duration deadline,List<String> specs,
                        java.util.function.Function<String,byte[]> input){
        var tasks=new ArrayList<Task>();
        var expected=new HashMap<String,String>();
        for(var spec:specs){
            var parts=spec.split(":",2);
            Set<String> deps=parts.length==1?Set.of():Set.of(parts[1].split("\\+"));
            tasks.add(new Task(1,parts[0],SOURCE,WORKSPACE,deps,50,3));
            expected.put(parts[0],sha256(input.apply(parts[0])));
        }
        var g=new Goal(1,goal,null,"wave1",List.of(SOURCE),Set.of(Contracts.Capability.READ),
            List.of("digest deterministico"),POLICY,budget,Instant.now().plus(deadline));
        goals.submitAdmissionFixture(TENANT,g,new Plan(1,goal,1,tasks),expected);
    }
    public void cancel(String goal){
        var g=goals.admissionFixtureStatus(TENANT,goal);
        goals.requestCancel(TENANT,goal,g.version());
    }
    /** Suspende novos despachos; o que já foi despachado segue até o fim do lease. Não usa modelo. */
    public GoalState pause(String goal){
        var g=goals.admissionFixtureStatus(TENANT,goal);
        return goals.pause(TENANT,goal,g.version()).state();
    }
    /** Retoma um objetivo pausado dentro do prazo. Não cria grant nem orçamento. */
    public GoalState resume(String goal){
        var g=goals.admissionFixtureStatus(TENANT,goal);
        return goals.resume(TENANT,goal,g.version()).state();
    }
    public JdbcAdmissionStore.Budget budget(String budget){
        return admission.budget(TENANT,budget);
    }
    public JdbcGoalStore.Overview overview(){return goals.overview(TENANT);}
    public int recover(long fenceJump){return goals.fenceAfterRestore(fenceJump);}
    /** AO-21: só sugere. Hoje há um executor; a sugestão não admite nem despacha nada. */
    public br.com.vinicius.orchestrator.domain.EconomicRouter.Decision route(String budget){
        var b=admission.budget(TENANT,budget);
        var candidate=new br.com.vinicius.orchestrator.domain.EconomicRouter.Candidate("fixture.hash",
            br.com.vinicius.orchestrator.domain.EconomicRouter.Tier.DETERMINISTIC,"fixture.hash",1,true,1,
            ledger.history(TENANT,"fixture.hash"));
        return br.com.vinicius.orchestrator.domain.EconomicRouter.route(
            new br.com.vinicius.orchestrator.domain.EconomicRouter.Task(1,Set.of("fixture.hash"),
                b.limit()-b.reserved()-b.spent(),Set.of(),1,false),List.of(candidate));
    }
    public Map<String,Object> status(String goal){
        var snapshot=plans.observeAdmission(TENANT,goal);
        return Map.of("goal",goal,"state",snapshot.state(),"tasks",snapshot.tasks(),"plan",snapshot.plan());
    }
    /** Evidência sem segredos: journal completo e digests qualificados. */
    public Map<String,Object> export(String goal){
        var journal=new ArrayList<JdbcGoalStore.Event>();
        long after=0;
        while(true){
            var page=goals.journal(TENANT,goal,after);
            if(page.isEmpty())break;
            journal.addAll(page);after=page.getLast().seq();
        }
        var evidence=goals.evidence(TENANT,goal);
        var out=new LinkedHashMap<String,Object>(Map.of("goal",goal,"state",goals.admissionFixtureStatus(TENANT,goal).state(),
            "journal",journal,"evidence",evidence));
        out.put("ledger",ledger.read(TENANT,goal));
        out.put("plans",plans.history(TENANT,goal));
        out.put("usageEvents",ledger.goalCalls(TENANT,goal));
        prs.find(TENANT,goal).map(JdbcPrStore.Pr::url).ifPresent(url->out.put("pullRequest",url));
        asks.find(TENANT,goal).ifPresent(run->{
            var claude=new LinkedHashMap<String,Object>();
            claude.put("outcome",run.outcome());claude.put("answer",run.answer());
            claude.put("sessionId",run.sessionId());claude.put("usage",run.usage());
            out.put("claude",claude);
        });
        reports.find(TENANT,goal).ifPresent(body->{
            var digest=sha256(body.getBytes(StandardCharsets.UTF_8));
            out.put("report",body);
            out.put("reportSealed",evidence.stream().anyMatch(e->e.taskId().equals(REPORT_TASK)&&e.digest().equals(digest)));
        });
        return out;
    }
}
