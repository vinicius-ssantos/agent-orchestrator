package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.GoalState;
import br.com.vinicius.orchestrator.domain.Contracts.TaskState;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner.*;
import br.com.vinicius.orchestrator.persistence.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import br.com.vinicius.orchestrator.PostgresFixture;
import com.zaxxer.hikari.HikariDataSource;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class WaveServiceTest {
    private static HikariDataSource ds;
    @AfterAll static void closeFixture(){ if(ds!=null) ds.close(); }
    private Wave wave;
    private JdbcGoalStore goals;
    @BeforeAll static void database(){
        ds=PostgresFixture.open();
        Migration.apply(ds);
    }
    @BeforeEach void init(){
        wave=new Wave(ds);goals=new JdbcGoalStore(ds);
        // O serviço usa um único tenant: encerrar o que testes anteriores deixaram aberto.
        for(var g:goals.openGoals(Wave.TENANT)){
            var s=goals.status(Wave.TENANT,g);
            if(s.state()!=GoalState.CANCELLING)wave.cancel(g);
        }
    }
    private static String credential(){
        var b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
    private static String name(String p){return p+"-"+UUID.randomUUID();}
    private Loop coordinator(){return new Loop(ds,"coordinator",null,Duration.ZERO);}
    private Loop worker(String credential){return new Loop(ds,"worker",credential,Duration.ZERO);}
    private GoalState state(String goal){return goals.status(Wave.TENANT,goal).state();}
    private void drive(String goal,Loop... loops){
        for(int i=0;i<200&&state(goal)!=GoalState.COMPLETED;i++)for(var l:loops)l.once();
    }
    private void assertNoDispatch(String goal,Loop w){
        coordinator().once();
        for(int i=0;i<3;i++)w.once();
        assertTrue(goals.tasks(Wave.TENANT,goal).stream().allMatch(t->t.attempts()==0));
    }

    @Test void revokedToolStaysRevokedForEveryReplica(){
        String tool=name("t"),never=name("n"),digest="b".repeat(64);
        assertTrue(wave.admitTool(tool,digest));
        assertFalse(wave.admitTool(tool,"c".repeat(64)),"a versão admitida não é trocada");
        assertTrue(wave.checkTool(tool,digest).isEmpty());
        wave.revokeTool(tool);wave.revokeTool(never);
        var other=new Wave(ds);
        assertEquals("REVOKED",other.checkTool(tool,digest).orElseThrow().name());
        assertFalse(other.admitTool(never,digest));
        assertEquals("REVOKED",other.checkTool(never,digest).orElseThrow().name());
    }
    @Test void coordinatorAndWorkerCompleteDagWithEvidence(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,3,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a","b:a","c:a+b"));
        drive(goal,coordinator(),worker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        assertEquals(3,goals.evidence(Wave.TENANT,goal).size());
        var ledger=(UsageLedger.Snapshot)wave.export(goal).get("ledger");
        assertEquals(3,ledger.spentUnits());
        assertEquals(3,ledger.attempts().stream().map(UsageLedger.Entry::operationId).distinct().count());
        assertEquals(ledger,new UsageLedger(ds).read(Wave.TENANT,goal));
        assertEquals(new JdbcAdmissionStore.Budget(3,0,3),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
        assertFalse(wave.export(goal).toString().contains(cred));
    }
    @Test void pauseStopsDispatchAndResumeCompletesWithinTheSameBudget(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        coordinator().once();
        assertEquals(GoalState.PAUSED,wave.pause(goal));
        assertNoDispatch(goal,worker(cred));
        assertEquals(new JdbcAdmissionStore.Budget(1,0,0),wave.budget(budget));
        assertEquals(GoalState.ACTIVE,wave.resume(goal));
        drive(goal,coordinator(),worker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        assertEquals(new JdbcAdmissionStore.Budget(1,0,1),wave.budget(budget));
        assertThrows(IllegalStateException.class,()->wave.resume(goal));
    }

    @Test void overviewAndSuggestionReadStateWithoutDispatching(){
        String budget=name("b"),goal=name("g");
        wave.delegate(budget,2,Duration.ofHours(1),credential());
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        var before=wave.overview();
        assertTrue(before.goals().get("PLANNED")>=1);
        assertEquals(Optional.of("fixture.hash"),wave.route(budget).chosen());
        assertEquals(before,wave.overview());
    }

    @Test void aProposedPlanRunsReviewsAndLeavesInvalidatableExperience(){
        String budget=name("b"),goal=name("g"),cred=credential(),reviewer="reviewer";
        wave.delegate(budget,2,Duration.ofHours(1),cred);
        var proposal="{\"tasks\":[{\"id\":\"a\",\"dependencies\":[]},{\"id\":\"b\",\"dependencies\":[\"a\"]}]}";
        assertThrows(IllegalArgumentException.class,()->wave.propose(goal,budget,Duration.ofMinutes(5),proposal.replace("\"b\"","\"github.pr\"")));
        wave.propose(goal,budget,Duration.ofMinutes(5),proposal);
        var high=br.com.vinicius.orchestrator.domain.ReviewPolicy.Risk.HIGH;
        assertEquals("TESTS_MISSING",wave.review(goal,high,reviewer,0,0).reason().name());
        assertTrue(wave.experience(goal).isEmpty());
        drive(goal,coordinator(),worker(cred));
        assertEquals("ACCEPT",wave.review(goal,high,reviewer,0,0).next().name());
        assertEquals("SAME_AUTHOR",wave.review(goal,high,Wave.PRINCIPAL,0,0).reason().name());
        assertEquals(2,wave.experience(goal).size());
        assertEquals(0,wave.invalidateExperience(Wave.SOURCE.repository(),Wave.SOURCE.commitSha(),false));
        assertTrue(wave.invalidateExperience(Wave.SOURCE.repository(),"1".repeat(40),false)>=2);
        assertTrue(wave.experience(goal).stream().allMatch(e->e.state().name().equals("INVALIDATED")));
    }

    @Test void analysisIsRefusedOnReplayAcrossInstancesAndIntegrationNeverGrantsAuthority(){
        String budget=name("b");
        wave.delegate(budget,2,Duration.ofHours(1),credential());
        var json="{\"requestId\":\""+UUID.randomUUID()+"\",\"chain\":[\"ke\"],\"repository\":\"fixture/repo\",\"commitSha\":\""+"a".repeat(40)
            +"\",\"capabilities\":[\"READ\"],\"deadline\":\""+java.time.Instant.now().plusSeconds(60)+"\",\"units\":1}";
        assertEquals(Optional.empty(),wave.analyze(budget,Wave.analysisRequest(json)));
        assertEquals("DUPLICATE",new Wave(ds).analyze(budget,Wave.analysisRequest(json)).orElseThrow().name());
        assertThrows(IllegalArgumentException.class,()->Wave.analysisRequest(json.replace("\"units\":1","\"units\":1,\"extra\":1")));
        var sha="a".repeat(40);
        var state="{\"expectedHead\":\""+sha+"\",\"actualHead\":\""+sha+"\",\"baseCurrent\":true,\"requiredChecks\":[\"java\"],"
            +"\"checks\":[{\"name\":\"java\",\"sha\":\""+sha+"\",\"success\":true}],\"reviewed\":true}";
        assertEquals("[AUTHORITY_DENIED]",Wave.integrationBlockers(state).toString());
        assertThrows(IllegalArgumentException.class,()->Wave.integrationBlockers(state.replace("\"reviewed\":true","\"reviewed\":true,\"authorityGranted\":true")));
    }

    @Test void externalIdentityGatesTheWorkerBeforeAnyClaim(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.grantTo("agent-a").delegate(budget,1,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        assertNoDispatch(goal,worker(cred).identity(()->"agent-b"));
        assertNoDispatch(goal,worker(cred).identity(()->{throw new IllegalStateException("indisponível");}));
        drive(goal,coordinator(),worker(cred).identity(()->"agent-a"));
        assertEquals(GoalState.COMPLETED,state(goal));
    }
    @Test void partialCapConfigurationNeverFallsBackToLaboratoryMode(){
        assertTrue(CapIdentity.fromEnv(Map.of()).isEmpty());
        assertThrows(IllegalStateException.class,()->CapIdentity.fromEnv(Map.of("AO_CAP_URL","https://cap")));
    }

    @Test void coordinatorAloneNeverDispatches(){
        String budget=name("b"),goal=name("g");
        wave.delegate(budget,1,Duration.ofHours(1),credential());
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        assertNoDispatch(goal,coordinator());
    }
    private Change observed(String goal,Cause cause,String task){
        var status=(JdbcPlanStore.Status)wave.status(goal).get("plan");
        return new Change(UUID.randomUUID(),status.revision(),status.journalSeq(),cause,task);
    }
    @Test void templateAndRecheckUseTheSameGrantedWorkerAndBudget(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,5,Duration.ofHours(1),cred);
        wave.plan(goal,budget,Duration.ofMinutes(5),Template.OPENSPEC,null);
        var loop=worker(cred);
        coordinator().once();
        assertTrue(loop.once());
        assertEquals("openspec.proposal",goals.evidence(Wave.TENANT,goal).getFirst().taskId());
        var event=observed(goal,Cause.EVIDENCE_REJECTED,"openspec.proposal");
        var revised=wave.replan(goal,event);
        assertEquals(2,revised.plan().revision());
        assertEquals(revised,new Wave(ds).replan(goal,event));
        assertEquals(new JdbcAdmissionStore.Budget(5,0,1),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
        assertTrue(loop.once());
        assertTrue(goals.evidence(Wave.TENANT,goal).stream().anyMatch(e->e.taskId().equals("recheck.r2.1")));
        drive(goal,coordinator(),loop);
        assertEquals(GoalState.COMPLETED,state(goal));
        var out=wave.export(goal);
        assertEquals(2,((List<?>)out.get("plans")).size());
        var ledger=(UsageLedger.Snapshot)out.get("ledger");
        assertEquals(5,ledger.spentUnits());
        assertEquals(List.of(1L,2L,2L,2L,2L),ledger.attempts().stream().map(UsageLedger.Entry::planRevision).toList());
        assertEquals(5,goals.evidence(Wave.TENANT,goal).size());
        assertFalse(out.toString().contains(cred));
    }
    @Test void insufficientRemainingUnitsRejectRevisionWithoutChangingTheQueue(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.plan(goal,budget,Duration.ofMinutes(5),Template.SIMPLE,null);
        coordinator().once();
        var before=wave.status(goal);
        var event=observed(goal,Cause.CONTRACT_CHANGED,"verify");
        assertThrows(IllegalStateException.class,()->wave.replan(goal,event));
        assertEquals(before,wave.status(goal));
        assertEquals(1,((List<?>)wave.export(goal).get("plans")).size());
        drive(goal,worker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
    }
    @Test void statusNeverCombinesTheNewRevisionWithAnOldQueue() throws Exception {
        String budget=name("b"),goal=name("g");
        wave.delegate(budget,4,Duration.ofHours(1),credential());
        wave.plan(goal,budget,Duration.ofMinutes(5),Template.SIMPLE,null);
        coordinator().once();
        var plans=new JdbcPlanStore(ds);
        try(var pool=Executors.newFixedThreadPool(2)){
            for(int i=0;i<3;i++){
                var change=observed(goal,Cause.CONTRACT_CHANGED,"verify");
                var start=new CyclicBarrier(2);
                var reader=pool.submit(()->{start.await(5,TimeUnit.SECONDS);return plans.observeAdmission(Wave.TENANT,goal);});
                var writer=pool.submit(()->{start.await(5,TimeUnit.SECONDS);return wave.replan(goal,change);});
                var observation=reader.get(10,TimeUnit.SECONDS);
                var result=writer.get(10,TimeUnit.SECONDS);
                assertEquals(observation.plan().revision(),observation.tasks().size());
                assertEquals(observation.plan().journalSeq()>=result.journalSeq(),
                        observation.plan().revision()==result.plan().revision());
            }
        }
        assertEquals(4,plans.observeAdmission(Wave.TENANT,goal).tasks().size());
    }
    @Test void revocationAfterReplanDoesNotAuthorizeANewTask(){
        String budget=name("b"),goal=name("g"),cred=credential();
        var grant=wave.delegate(budget,2,Duration.ofHours(1),cred);
        wave.plan(goal,budget,Duration.ofMinutes(5),Template.SIMPLE,null);
        coordinator().once();
        wave.replan(goal,observed(goal,Cause.CONTRACT_CHANGED,"verify"));
        wave.revoke(grant);
        assertNoDispatch(goal,worker(cred));
        assertEquals(new JdbcAdmissionStore.Budget(2,0,0),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
    }
    @Test void plannerCannotAddCallsToAnExternalExecutorOrChangeAReport(){
        String budget=name("b"),ask=name("ask"),report=name("report"),pr=name("pr");
        wave.delegate(budget,10,Duration.ofHours(1),credential());
        wave.ask(ask,budget,Duration.ofMinutes(5),"pergunta","");
        wave.report(report,budget,Duration.ofMinutes(5),LocalDate.of(2026,12,24),List.of("foo;2027-01-01"));
        wave.pr(pr,budget,Duration.ofMinutes(5),"owner/repo","docs/example.md","Título da alteração","conteúdo");
        coordinator().once();
        for(var id:List.of(ask,report,pr)){
            var before=wave.status(id);
            var event=observed(id,Cause.CONTRACT_CHANGED,goals.tasks(Wave.TENANT,id).getFirst().taskId());
            assertThrows(IllegalStateException.class,()->wave.replan(id,event));
            assertEquals(before,wave.status(id));
        }
    }
    @Test void missingOrRevokedGrantMeansZeroDispatch(){
        String budget=name("b"),goal=name("g"),cred=credential();
        var grant=wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        assertNoDispatch(goal,worker(credential()));
        wave.revoke(grant);
        assertNoDispatch(goal,worker(cred));
    }
    @Test void goalFromAnotherBudgetIsNotClaimed(){
        String mine=name("b"),other=name("b"),goal=name("g"),cred=credential(),owner=credential();
        wave.delegate(mine,3,Duration.ofHours(1),cred);
        wave.delegate(other,3,Duration.ofHours(1),owner);
        wave.submit(goal,other,Duration.ofMinutes(5),List.of("a"));
        assertNoDispatch(goal,worker(cred));
        // Sem tentativa gasta, o worker do orçamento certo ainda conclui o objetivo.
        drive(goal,coordinator(),worker(owner));
        assertEquals(GoalState.COMPLETED,state(goal));
    }
    @Test void expiredGrantMeansZeroDispatch() throws Exception {
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofMillis(200),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        Thread.sleep(400);
        assertNoDispatch(goal,worker(cred));
    }
    @Test void concurrentWorkersNeverExceedBudget() throws Exception {
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a","b"));
        coordinator().once();
        try(var pool=Executors.newFixedThreadPool(2)){
            var calls=new ArrayList<Callable<Boolean>>();
            for(int i=0;i<8;i++)calls.add(()->worker(cred).once());
            for(var f:pool.invokeAll(calls))f.get(30,TimeUnit.SECONDS);
        }
        assertEquals(new JdbcAdmissionStore.Budget(1,0,1),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
        assertEquals(1,goals.tasks(Wave.TENANT,goal).stream().filter(t->t.state()==TaskState.COMPLETED).count());
    }
    @Test void expiryReportIsSealedWithAlert(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.report(goal,budget,Duration.ofMinutes(5),LocalDate.of(2026,12,24),List.of("# comentario","longe;2027-03-01","pat;2026-12-31"));
        assertEquals(false,wave.export(goal).get("reportSealed"));
        drive(goal,coordinator(),worker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        var out=wave.export(goal);
        assertEquals(true,out.get("reportSealed"));
        assertEquals("validades em 2026-12-24\nALERTA 2026-12-31 7d pat\nOK 2027-03-01 67d longe\n",out.get("report"));
    }
    @Test void revokedGrantNeverSealsReport(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.revoke(wave.delegate(budget,1,Duration.ofHours(1),cred));
        wave.report(goal,budget,Duration.ofMinutes(5),LocalDate.of(2026,12,24),List.of("pat;2026-12-31"));
        assertNoDispatch(goal,worker(cred));
        assertEquals(false,wave.export(goal).get("reportSealed"));
    }
    @Test void reportRejectsBadLinesAndReservedTask(){
        var error=assertThrows(IllegalArgumentException.class,
            ()->wave.report(name("g"),"b",Duration.ofMinutes(5),LocalDate.of(2026,12,24),List.of("token=abc123")));
        assertFalse(error.getMessage().contains("abc123"));
        assertThrows(IllegalArgumentException.class,()->wave.submit(name("g"),"b",Duration.ofMinutes(5),List.of("report.expiry")));
    }
    @Test void cancelledGoalSettles(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegate(budget,1,Duration.ofHours(1),cred);
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        coordinator().once();
        wave.cancel(goal);
        worker(cred).once();
        assertEquals(GoalState.CANCELLED,state(goal));
        assertEquals(new JdbcAdmissionStore.Budget(1,0,0),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
    }
}
