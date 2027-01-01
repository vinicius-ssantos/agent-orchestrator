package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import br.com.vinicius.orchestrator.PostgresFixture;
import com.zaxxer.hikari.HikariDataSource;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class JdbcGoalStoreTest {
    private static HikariDataSource ds;
    @AfterAll static void closeFixture(){ if(ds!=null) ds.close(); }
    private static final Source SOURCE=new Source("fixture/repo","a".repeat(40));
    private static final Duration LONG=Duration.ofSeconds(10);
    private final String tenant="tenant-"+UUID.randomUUID();
    @BeforeAll static void setup(){
        ds=PostgresFixture.open();
        Migration.apply(ds);Migration.apply(ds);
    }
    static Task t(String id,String resource,int attempts,String... deps){return new Task(1,id,SOURCE,resource,Set.of(deps),50,attempts);}
    Goal goal(String id){return new Goal(1,id,null,"fixture sem efeito externo",List.of(SOURCE),Set.of(Capability.READ),List.of("recibo deterministico"),"fixture-policy","fixture-budget",Instant.now().plusSeconds(180));}
    JdbcGoalStore store(){return new JdbcGoalStore(ds);}
    JdbcGoalStore.GoalView init(JdbcGoalStore s,String id,Task... tasks){
        var g=goal(id);s.submitFixture(tenant,g,new Plan(1,id,1,List.of(tasks)));
        return s.activate(tenant,id,0);
    }
    JdbcGoalStore.TaskView task(JdbcGoalStore s,String goal,String id){return s.tasks(tenant,goal).stream().filter(t->t.taskId().equals(id)).findFirst().orElseThrow();}
    void admit(JdbcGoalStore s,String goal,String id){s.admitFixture(tenant,goal,id,task(s,goal,id).version());}
    JdbcGoalStore.Lease claim(JdbcGoalStore s,String goal,Duration d){return s.claimFixture(tenant,goal,"worker",d).orElseThrow();}
    void expire(JdbcGoalStore s,String goal)throws Exception{
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(10);
        while(s.expire(tenant,goal)==0){if(System.nanoTime()>deadline)fail("lease nao expirou");Thread.sleep(50);}
    }
    @Test void runningLimitHoldsAcrossGoalsAndReplicas(){
        var s=new JdbcGoalStore(ds,1);init(s,"g1",t("a","r1",2));init(s,"g2",t("a","r2",2));
        admit(s,"g1","a");admit(s,"g2","a");
        claim(s,"g1",LONG);
        assertTrue(new JdbcGoalStore(ds,1).claimFixture(tenant,"g2","other",LONG).isEmpty());
        assertTrue(store().claimFixture(tenant,"g2","other",LONG).isPresent());
        assertThrows(IllegalArgumentException.class,()->new JdbcGoalStore(ds,-1));
    }
    @Test void restoreFencingInvalidatesOldLeasesAndMovesTheFenceForward() throws Exception{
        var s=store();init(s,"g",t("a","r",2));admit(s,"g","a");
        var old=claim(s,"g",LONG);
        assertTrue(s.fenceAfterRestore(1000)>=1);
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(old));
        assertThrows(IllegalStateException.class,()->s.heartbeat(old,LONG));
        init(s,"g2",t("a","r2",1));admit(s,"g2","a");
        assertTrue(claim(s,"g2",LONG).fence()>old.fence()+1000);
    }
    @Test void goalsWithoutRecentExecutionComeFirst(){
        var s=store();var g1=goal("g1");var g2=goal("g2");
        for(var g:List.of(g1,g2)){
            s.submitAdmissionFixture(tenant,g,new Plan(1,g.goalId(),1,List.of(t("a","r-"+g.goalId(),2))),Map.of("a","a".repeat(64)));
            s.activate(tenant,g.goalId(),0);admit(s,g.goalId(),"a");
        }
        assertEquals(List.of("g1","g2"),s.openGoals(tenant));
        claim(s,"g1",LONG);
        assertEquals(List.of("g2","g1"),s.openGoals(tenant));
    }
    @Test void restartScopeDagAndReplay(){
        var s=store();var g=goal("g");var p=new Plan(1,"g",1,List.of(t("a","r1",2),t("b","r2",2,"a")));
        var submitted=s.submitFixture(tenant,g,p);
        assertEquals(submitted,store().submitFixture(tenant,g,p));
        assertThrows(IllegalStateException.class,()->s.submitFixture(tenant,g,new Plan(1,"g",1,List.of(t("x","r",1)))));
        s.activate(tenant,"g",0);
        var restarted=store();
        assertEquals(TaskState.READY,task(restarted,"g","a").state());
        assertEquals(TaskState.PLANNED,task(restarted,"g","b").state());
        assertThrows(IllegalStateException.class,()->admit(restarted,"g","b"));
        var otherTenant="other-"+UUID.randomUUID();
        assertThrows(IllegalStateException.class,()->restarted.status(otherTenant,"g"));
        s.submitFixture(otherTenant,g,p);
        assertEquals(GoalState.PLANNED,s.status(otherTenant,"g").state());
        admit(s,"g","a");var l=claim(s,"g",LONG);s.recordFixtureReceipt(l);var v=s.finishFixture(l);
        s.qualifyFixture(tenant,"g","a",v.version());
        assertEquals(TaskState.READY,task(store(),"g","b").state());
        admit(s,"g","b");var b=claim(s,"g",LONG);s.recordFixtureReceipt(b);var q=s.finishFixture(b);
        s.qualifyFixture(tenant,"g","b",q.version());
        assertEquals(GoalState.COMPLETED,store().status(tenant,"g").state());
    }
    @Test void concurrentClaimAndResourceIsolation() throws Exception {
        var s=store();init(s,"g",t("a","shared",2));admit(s,"g","a");
        init(s,"other",t("b","shared",2));admit(s,"other","b");
        try(var pool=Executors.newFixedThreadPool(2)){
            var barrier=new CyclicBarrier(2);
            var a=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store().claimFixture(tenant,"g","w1",LONG);});
            var b=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store().claimFixture(tenant,"g","w2",LONG);});
            assertEquals(1,(a.get(15,TimeUnit.SECONDS).isPresent()?1:0)+(b.get(15,TimeUnit.SECONDS).isPresent()?1:0));
        }
        assertTrue(s.claimFixture(tenant,"other","w3",LONG).isEmpty());
    }
    @Test void fenceHeartbeatAndExpiredAttemptCannotWrite() throws Exception {
        var s=store();init(s,"g",t("a","r",2));admit(s,"g","a");var l=claim(s,"g",LONG);
        var renewed=s.heartbeat(l,Duration.ofMillis(800));
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(l));
        expire(s,"g");
        assertEquals(TaskState.RECONCILING,task(s,"g","a").state());
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(renewed));
        assertTrue(s.claimFixture(tenant,"g","w",LONG).isEmpty());
        var v=s.reconcileFixture(tenant,"g","a",task(s,"g","a").version());
        assertEquals(TaskState.READY,v.state());
        assertThrows(IllegalStateException.class,()->admit(s,"g","a"));
        Thread.sleep(1100);
        admit(s,"g","a");var next=claim(s,"g",LONG);
        assertTrue(next.fence()>renewed.fence());
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(renewed));
        assertNotNull(s.recordFixtureReceipt(next));
    }
    @Test void crashAfterReceiptBeforeJournalRecoversWithoutDuplicate() throws Exception{
        var s=store();init(s,"g",t("a","r",2));admit(s,"g","a");var l=claim(s,"g",Duration.ofMillis(5000));
        var cp=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));
        var javaExe=java.nio.file.Path.of(System.getProperty("java.home"),"bin","java").toString();
        var process=new ProcessBuilder(javaExe,"-cp",cp,FixtureCrashWorker.class.getName(),l.tenant(),l.goalId(),l.taskId(),
            l.attemptId().toString(),l.worker(),Long.toString(l.fence()),Long.toString(l.version()),l.expires().toString())
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try{
            assertTrue(process.waitFor(15,TimeUnit.SECONDS),"processo de fixture nao encerrou");
            assertEquals(72,process.exitValue(),"crash antes do settlement");
        }finally{if(process.isAlive())process.destroyForcibly();}
        var restarted=store();expire(restarted,"g");
        var q=restarted.reconcileFixture(tenant,"g","a",task(restarted,"g","a").version());
        assertEquals(TaskState.VERIFYING,q.state());
        restarted.qualifyFixture(tenant,"g","a",q.version());
        assertEquals(GoalState.COMPLETED,store().status(tenant,"g").state());
        assertEquals(1L,Sql.<Long>tx(ds,c->Sql.count(c,"select count(*) from ao_local_result where tenant=? and goal_id=?",tenant,"g")));
        assertEquals(1L,Sql.<Long>tx(ds,c->Sql.count(c,"select count(*) from ao_evidence where tenant=? and goal_id=?",tenant,"g")));
        assertEquals(1,task(s,"g","a").attempts());
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(l));
    }
    @Test void replayOutboxInboxOrderedAndScoped(){
        var s=store();init(s,"g",t("a","r",1));
        var events=store().pending(tenant,"g");assertTrue(events.size()>=3);
        assertThrows(IllegalStateException.class,()->s.consume(tenant,"g","consumer",events.get(1).eventId()));
        for(var e:events){
            assertTrue(s.consume(tenant,"g","consumer",e.eventId()));
            assertFalse(store().consume(tenant,"g","consumer",e.eventId()));
            s.ack(tenant,"g",e.eventId());s.ack(tenant,"g",e.eventId());
        }
        assertTrue(store().pending(tenant,"g").isEmpty());
        assertThrows(IllegalStateException.class,()->s.consume("other","g","consumer",events.getFirst().eventId()));
    }
    @Test void pauseResumeCancelRequiresReconciliation(){
        var s=store();var v=init(s,"g",t("a","r",2));admit(s,"g","a");var l=claim(s,"g",LONG);
        var p=s.pause(tenant,"g",v.version());
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(l));
        var resumed=s.resume(tenant,"g",p.version());
        s.recordFixtureReceipt(l);
        var cancel=s.requestCancel(tenant,"g",resumed.version());
        assertEquals(GoalState.CANCELLING,cancel.state());
        assertThrows(IllegalStateException.class,()->s.confirmCancel(tenant,"g",cancel.version()));
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(l));
        s.reconcileFixture(tenant,"g","a",task(s,"g","a").version());
        assertEquals(GoalState.CANCELLED,s.confirmCancel(tenant,"g",cancel.version()).state());
        assertEquals(1L,Sql.<Long>tx(ds,c->Sql.count(c,"select count(*) from ao_local_result where tenant=? and goal_id=?",tenant,"g")));
    }
    @Test void pausedSettlementCompletesOnResume(){
        var s=store();var active=init(s,"g",t("a","r",1));admit(s,"g","a");var l=claim(s,"g",LONG);
        s.recordFixtureReceipt(l);
        var paused=s.pause(tenant,"g",active.version());
        var v=s.finishFixture(l);s.qualifyFixture(tenant,"g","a",v.version());
        assertEquals(GoalState.PAUSED,s.status(tenant,"g").state());
        assertEquals(GoalState.COMPLETED,s.resume(tenant,"g",paused.version()).state());
    }
    @Test void failedPredecessorDoesNotBlockIndependentTask() throws Exception{
        var s=store();init(s,"g",t("a","r1",1),t("b","r2",1,"a"),t("c","r3",1));admit(s,"g","a");
        claim(s,"g",Duration.ofMillis(400));expire(s,"g");
        s.reconcileFixture(tenant,"g","a",task(s,"g","a").version());
        assertEquals(TaskState.BLOCKED,task(s,"g","b").state());
        assertEquals(GoalState.ACTIVE,s.status(tenant,"g").state());
        admit(s,"g","c");var l=claim(s,"g",LONG);s.recordFixtureReceipt(l);
        var v=s.finishFixture(l);s.qualifyFixture(tenant,"g","c",v.version());
        assertEquals(GoalState.FAILED,s.status(tenant,"g").state());
    }
    @Test void distinctGoalsRaceForSameResource() throws Exception{
        var s=store();init(s,"g1",t("a","same",1));init(s,"g2",t("b","same",1));
        admit(s,"g1","a");admit(s,"g2","b");
        try(var pool=Executors.newFixedThreadPool(2)){
            var barrier=new CyclicBarrier(2);
            var a=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store().claimFixture(tenant,"g1","w1",LONG);});
            var b=pool.submit(()->{barrier.await(5,TimeUnit.SECONDS);return store().claimFixture(tenant,"g2","w2",LONG);});
            assertEquals(1,(a.get(15,TimeUnit.SECONDS).isPresent()?1:0)+(b.get(15,TimeUnit.SECONDS).isPresent()?1:0));
        }
    }
    @Test void deadlineStopsAdmissionAndRetainsDeadLetter() throws Exception{
        var s=store();var g=new Goal(1,"g",null,"fixture",List.of(SOURCE),Set.of(Capability.READ),List.of("fixture"),"p","b",Instant.now().plusSeconds(2));
        s.submitFixture(tenant,g,new Plan(1,"g",1,List.of(t("a","r",1))));
        s.activate(tenant,"g",0);
        Thread.sleep(2200);
        assertThrows(IllegalStateException.class,()->admit(s,"g","a"));
        s.expire(tenant,"g");
        assertEquals(GoalState.FAILED,s.status(tenant,"g").state());
        assertEquals(List.of(new JdbcGoalStore.DeadLetter("a",0,"DEADLINE_EXPIRED")),s.deadLetters(tenant,"g"));
    }
    @Test void rejectsTamperedReceiptAndCrossTenantLease() {
        var s=store();init(s,"g",t("a","r",2));admit(s,"g","a");var l=claim(s,"g",LONG);
        var forged=new JdbcGoalStore.Lease("other",l.goalId(),l.taskId(),l.attemptId(),l.worker(),l.fence(),l.version(),l.expires());
        assertThrows(IllegalStateException.class,()->s.recordFixtureReceipt(forged));
        s.recordFixtureReceipt(l);
        Sql.tx(ds,c->{Sql.exec(c,"update ao_local_result set digest=? where tenant=? and goal_id=?","0".repeat(64),tenant,"g");return null;});
        assertThrows(IllegalStateException.class,()->s.finishFixture(l));
        assertEquals(TaskState.RUNNING,task(s,"g","a").state());
    }
    @Test void retriesBoundedAndFailedTransactionAtomic() throws Exception{
        var s=store();init(s,"g",t("a","r",1));admit(s,"g","a");claim(s,"g",Duration.ofMillis(300));expire(s,"g");
        assertEquals(TaskState.FAILED,s.reconcileFixture(tenant,"g","a",task(s,"g","a").version()).state());
        assertEquals(List.of(new JdbcGoalStore.DeadLetter("a",1,"ATTEMPTS_EXHAUSTED")),s.deadLetters(tenant,"g"));
        assertThrows(IllegalStateException.class,()->admit(s,"g","a"));
        assertEquals(1,task(s,"g","a").attempts());
        var before=s.pending(tenant,"g").size();
        assertThrows(IllegalStateException.class,()->s.activate(tenant,"g",0));
        assertEquals(before,s.pending(tenant,"g").size());
    }
}
