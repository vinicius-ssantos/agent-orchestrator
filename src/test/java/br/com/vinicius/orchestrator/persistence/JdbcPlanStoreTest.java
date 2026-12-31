package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import br.com.vinicius.orchestrator.PostgresFixture;
import com.zaxxer.hikari.HikariDataSource;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static br.com.vinicius.orchestrator.persistence.Sql.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class JdbcPlanStoreTest {
    private static final Source SOURCE = new Source("example/api","a".repeat(40));
    private static final Source WEB = new Source("example/web","b".repeat(40));
    private static HikariDataSource ds;
    @AfterAll static void closeFixture(){ if(ds!=null) ds.close(); }
    private final String tenant = "plans-" + UUID.randomUUID();
    private final JdbcGoalStore goals = new JdbcGoalStore(ds);
    private final JdbcPlanStore plans = new JdbcPlanStore(ds);
    private final Goal goal = new Goal(1,"g",null,"fixture", List.of(SOURCE, WEB),
            Set.of(Capability.READ),List.of("digest"),"policy","budget",Instant.now().plusSeconds(300));
    private final Plan initial = new Plan(1,"g",1,List.of(
            new Task(1,"api",SOURCE,"a",Set.of(),100,3),
            new Task(1,"web",WEB,"w",Set.of("api"),50,3)));

    @BeforeAll static void database() {
        ds=PostgresFixture.open();
        Migration.apply(ds);
    }

    @BeforeEach void activate() {
        goals.submitFixture(tenant,goal,initial);
        goals.activate(tenant,"g",0);
    }

    private JdbcGoalStore.TaskView task(String id) {
        return goals.tasks(tenant,"g").stream().filter(t -> t.taskId().equals(id)).findFirst().orElseThrow();
    }
    private Change change(Cause cause,String id) {
        var s=plans.status(tenant,"g");
        return new Change(UUID.randomUUID(),s.revision(),s.journalSeq(),cause,id);
    }
    private JdbcGoalStore.Lease claim(String id) {
        goals.admitFixture(tenant,"g",id,task(id).version());
        var lease=goals.claimFixture(tenant,"g","worker",Duration.ofSeconds(30)).orElseThrow();
        assertEquals(id,lease.taskId());
        return lease;
    }
    private void complete(String id) {
        var lease=claim(id);
        goals.recordFixtureReceipt(lease);
        var done=goals.finishFixture(lease);
        goals.qualifyFixture(tenant,"g",id,done.version());
    }
    private void expireAttempt(JdbcGoalStore.Lease lease) {
        tx(ds,c -> exec(c,"update ao_attempt set lease_until=clock_timestamp()-interval '1 second' where tenant=? and attempt_id=?",
                tenant,lease.attemptId()));
        assertEquals(1,goals.expire(tenant,"g"));
    }

    @Test void recheckUsesNewRevisionAndKeepsReceiptsAndSubmissionAfterRestart() {
        complete("api");
        var oldEvidence=goals.evidence(tenant,"g");
        var oldVersion=task("web").version();
        var change=change(Cause.CONTRACT_CHANGED,"api");
        var result=plans.replan(tenant,"g",change);
        var restarted=new JdbcPlanStore(ds);
        assertEquals(2,result.plan().revision());
        assertEquals(result,restarted.replan(tenant,"g",change));
        assertEquals(initial,restarted.history(tenant,"g").getFirst().plan());
        assertEquals(result,restarted.history(tenant,"g").getLast());
        assertEquals(oldEvidence,goals.evidence(tenant,"g"));
        assertEquals(TaskState.PLANNED,task("web").state());
        assertThrows(IllegalStateException.class,() -> goals.admitFixture(tenant,"g","web",oldVersion));
        assertEquals(goals.status(tenant,"g"),goals.submitFixture(tenant,goal,initial));
        assertEquals(2,plans.status(tenant,"g").revision());
        assertThrows(IllegalStateException.class,() -> restarted.history("other","g"));
        var journal=goals.journal(tenant,"g",0);
        assertEquals(1,journal.stream().filter(e -> e.kind().equals("PLAN_REVISED")).count());
        assertEquals("PLAN_REVISED",journal.get(Math.toIntExact(result.journalSeq()-1)).kind());
        assertEquals(journal,goals.pending(tenant,"g"));
        complete("recheck.r2.1");
        assertEquals(TaskState.READY,task("web").state());
        complete("web");
        assertEquals(GoalState.COMPLETED,goals.status(tenant,"g").state());
        assertEquals(3,goals.evidence(tenant,"g").size());
        assertEquals(List.of(1L,2L,2L),tx(ds,c -> query(c,
                "select plan_revision from ao_attempt where tenant=? order by fence",r->r.getLong(1),tenant)));
        assertEquals(result,plans.replan(tenant,"g",change));
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web")));
    }

    @Test void recheckRetriesAfterProvenAbsence() {
        complete("api");
        plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"api"));
        expireAttempt(claim("recheck.r2.1"));
        goals.reconcileFixture(tenant,"g","recheck.r2.1",task("recheck.r2.1").version());
        assertEquals(TaskState.READY,task("recheck.r2.1").state());
        assertEquals(GoalState.ACTIVE,goals.status(tenant,"g").state());
    }

    @Test void simultaneousDistinctEventsHaveOnlyOneWinnerAndNoPartialWrites() throws Exception {
        var first=change(Cause.CONTRACT_CHANGED,"api");
        var second=change(Cause.CONTRACT_CHANGED,"web");
        try (var pool=Executors.newFixedThreadPool(2)) {
            var barrier=new CyclicBarrier(2);
            var results=List.of(first,second).stream().map(event -> pool.submit(() -> {
                barrier.await(5,TimeUnit.SECONDS);
                try { return new JdbcPlanStore(ds).replan(tenant,"g",event); }
                catch (IllegalStateException stale) {
                    assertNull(stale.getCause(), "conflito lógico esperado, não falha SQL");
                    return null;
                }
            })).toList();
            int wins=0;
            for (var result:results) if (result.get(12,TimeUnit.SECONDS)!=null) wins++;
            assertEquals(1,wins);
        }
        assertEquals(2,plans.history(tenant,"g").size());
        assertEquals(3,goals.tasks(tenant,"g").size());
        assertEquals(1,goals.journal(tenant,"g",0).stream().filter(e -> e.kind().equals("PLAN_REVISED")).count());
    }

    @Test void independentWorkKeepsItsLeaseWhenFutureDependenciesChange() {
        var live=claim("api");
        var before=task("api");
        plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web"));
        assertEquals(before,task("api"));
        goals.recordFixtureReceipt(live);
        var verifying=goals.finishFixture(live);
        goals.qualifyFixture(tenant,"g","api",verifying.version());
        assertEquals(TaskState.READY,task("recheck.r2.1").state());
        assertEquals(TaskState.PLANNED,task("web").state());
        complete("recheck.r2.1");
        complete("web");
        assertEquals(GoalState.COMPLETED,goals.status(tenant,"g").state());
    }

    @Test void simultaneousReplayReturnsOneRevisionAndConflictingReuseFails() throws Exception {
        var event=change(Cause.CONTRACT_CHANGED,"api");
        try (var pool=Executors.newFixedThreadPool(2)) {
            var barrier=new CyclicBarrier(2);
            Callable<JdbcPlanStore.Revision> action=() -> {
                barrier.await(5,TimeUnit.SECONDS);
                return new JdbcPlanStore(ds).replan(tenant,"g",event);
            };
            var left=pool.submit(action);
            var right=pool.submit(action);
            assertEquals(left.get(12,TimeUnit.SECONDS),right.get(12,TimeUnit.SECONDS));
        }
        var conflict=new Change(event.eventId(),event.revision(),event.journalSeq(),event.cause(),"web");
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",conflict));
        assertEquals(2,plans.history(tenant,"g").size());
    }

    @Test void staleObservationRunningReconciliationAndCancelFenceThePlan() {
        var before=change(Cause.CONTRACT_CHANGED,"api");
        var lease=claim("api");
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",before));
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"api")));
        expireAttempt(lease);
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"api")));
        var cancel=goals.requestCancel(tenant,"g",goals.status(tenant,"g").version());
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web")));
        goals.reconcileFixture(tenant,"g","api",task("api").version());
        assertEquals(GoalState.CANCELLED,goals.confirmCancel(tenant,"g",cancel.version()).state());
        assertEquals(1,plans.history(tenant,"g").size());
    }

    @Test void noProgressNeedsTwoReconciledFailuresAndDoesNotResetRetryBudget() {
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.NO_PROGRESS,"api")));
        for(int i=1;i<=2;i++) {
            var lease=claim("api");
            expireAttempt(lease);
            goals.reconcileFixture(tenant,"g","api",task("api").version());
            assertEquals(i==2?List.of("api"):List.of(),plans.status(tenant,"g").stalled());
            if(i==1) tx(ds,c->exec(c,"update ao_task set available_at=clock_timestamp() where tenant=? and task_id='api'",tenant));
        }
        var last=task("api").attemptId();
        plans.replan(tenant,"g",change(Cause.NO_PROGRESS,"api"));
        assertEquals(last,task("api").attemptId());
        assertEquals(2,task("api").attempts());
        assertEquals(TaskState.PLANNED,task("api").state());
        assertTrue(plans.status(tenant,"g").stalled().isEmpty());
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.NO_PROGRESS,"api")));
        complete("recheck.r2.1");
        assertEquals(2,task("api").attempts());
        assertTrue(plans.status(tenant,"g").stalled().isEmpty());
    }

    @Test void limitPersistsAndNoActionIsAllowedOnPause() {
        var paused=goals.pause(tenant,"g",1);
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web")));
        goals.resume(tenant,"g",paused.version());
        for(int i=0;i<3;i++)
            new JdbcPlanStore(ds).replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web"));
        var before=goals.status(tenant,"g");
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"g",change(Cause.CONTRACT_CHANGED,"web")));
        assertEquals(before,goals.status(tenant,"g"));
        assertEquals(4,plans.history(tenant,"g").size());
        assertEquals(5,goals.tasks(tenant,"g").size());
    }

    @Test void expiredDeadlineRollsBackJournalOutboxAndHistoryTogether() {
        var event=change(Cause.CONTRACT_CHANGED,"api");
        var before=goals.pending(tenant,"g");
        tx(ds,c -> exec(c,"update ao_goal set deadline=clock_timestamp()-interval '1 second' where tenant=?",tenant));
        assertThrows(IllegalStateException.class,()->plans.replan(tenant,"g",event));
        assertEquals(before,goals.pending(tenant,"g"));
        assertEquals(before,goals.journal(tenant,"g",0));
        assertEquals(1,plans.history(tenant,"g").size());
        assertEquals(2,goals.tasks(tenant,"g").size());
    }

    @Test void childrenMustBelongToTheSameTenantPolicyAndBudget() {
        var children=new Plan(1,"child",1,initial.tasks());
        var child=new Goal(1,"child","g","fixture",goal.sources(),goal.requestedCapabilities(),
                goal.acceptanceCriteria(),"policy","budget",goal.deadline().minusSeconds(1));
        var wrong=new Goal(1,"child","g","fixture",goal.sources(),goal.requestedCapabilities(),
                goal.acceptanceCriteria(),"policy","different",child.deadline());
        assertThrows(IllegalArgumentException.class,() -> goals.submitFixture(tenant,wrong,children));
        assertThrows(IllegalStateException.class,() -> goals.submitFixture("other",child,children));
        assertEquals(GoalState.PLANNED,goals.submitFixture(tenant,child,children).state());
        assertThrows(IllegalStateException.class,() -> plans.replan(tenant,"child",change(Cause.CONTRACT_CHANGED,"web")));
    }

    @Test void migratingV6PreservesThePlanAndExistingAttempt() {
        // Esquema próprio da fixture descartável. Reproduz os seis scripts publicados sem tocar no schema principal.
        var schema="prior_"+UUID.randomUUID().toString().replace("-","");
        tx(ds,c -> exec(c,"create schema "+schema));
        var old=PostgresFixture.direct();
        old.setCurrentSchema(schema);
        var json=new ObjectMapper();
        var attempt=UUID.randomUUID();
        tx(old,c -> {
            exec(c,"create table ao_schema_version(version integer primary key,digest char(64) not null)");
            int version=0;
            for(String file:List.of("V1__durable_goal.sql","V2__fixture_admission.sql","V3__admission_reconciliation.sql",
                    "V4__report.sql","V5__github_pr.sql","V6__claude.sql")){
                try(var input=Migration.class.getResourceAsStream("/db/"+file)){
                    byte[] bytes=Objects.requireNonNull(input).readAllBytes();
                    for(String statement:new String(bytes, StandardCharsets.UTF_8).split(";"))
                        if(!statement.isBlank())exec(c,statement);
                    exec(c,"insert into ao_schema_version values(?,?)",++version,Migration.sha256(bytes));
                }catch(java.io.IOException e){throw new IllegalStateException(e);}
            }
            exec(c,"""
                insert into ao_goal(tenant,goal_id,goal_payload,plan_payload,plan_revision,deadline,state,event_seq)
                values(?,'g',?,?,1,?,'ACTIVE',1)
                """,tenant,json.writeValueAsString(goal),json.writeValueAsString(initial),goal.deadline());
            exec(c,"insert into ao_journal(tenant,goal_id,seq,event_id,kind) values(?,'g',1,?,'GOAL_CREATED')",tenant,UUID.randomUUID());
            for(var t:initial.tasks())JdbcGoalStore.insertTask(c,tenant,"g",t,null);
            exec(c,"insert into ao_dependency values(?,'g','web','api')",tenant);
            exec(c,"insert into ao_attempt values(?,'g','api',?,'w',1,clock_timestamp(),'FAILED')",tenant,attempt);
            exec(c,"update ao_task set attempts=1,attempt_id=?,state='READY' where tenant=? and task_id='api'",attempt,tenant);
            return null;
        });
        Migration.apply(old);
        Migration.apply(old);
        assertEquals(initial,new JdbcPlanStore(old).history(tenant,"g").getFirst().plan());
        assertEquals(1L,Sql.<Long>tx(old,c -> count(c,"select plan_revision from ao_attempt where attempt_id=?",attempt)));
        assertEquals(1L,Sql.<Long>tx(old,c -> count(c,"select count(*) from ao_journal")));
    }
}
