package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.GoalState;
import br.com.vinicius.orchestrator.domain.Contracts.TaskState;
import br.com.vinicius.orchestrator.persistence.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class WaveServiceTest {
    private static PGSimpleDataSource ds;
    private Wave wave;
    private JdbcGoalStore goals;
    @BeforeAll static void database(){
        String url=System.getenv("AO_TEST_DSN");
        if(!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/ao_m1_fixture"))throw new IllegalStateException("apenas fixture");
        ds=new PGSimpleDataSource();ds.setURL(url);ds.setUser(System.getenv("AO_TEST_USER"));ds.setPassword(System.getenv("AO_TEST_PASSWORD"));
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
    @Test void coordinatorAloneNeverDispatches(){
        String budget=name("b"),goal=name("g");
        wave.delegate(budget,1,Duration.ofHours(1),credential());
        wave.submit(goal,budget,Duration.ofMinutes(5),List.of("a"));
        assertNoDispatch(goal,coordinator());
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
