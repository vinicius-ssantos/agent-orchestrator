package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.*;
import br.com.vinicius.orchestrator.domain.Contracts.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import static br.com.vinicius.orchestrator.persistence.Sql.*;

/**
 * Motor durável de laboratório. Somente recibos determinísticos no banco AO.
 * Nenhuma ferramenta externa, autenticação ou execução de código. O tenant é
 * fornecido por um chamador interno confiável; AO-M2 implementará admissão real.
 */
public final class JdbcGoalStore {
    private final DataSource ds;
    private final ObjectMapper json=new ObjectMapper();
    /** AO-35: teto de tentativas em execução por tenant, valendo entre réplicas. Zero não limita. */
    private final int maxRunning;
    public JdbcGoalStore(DataSource ds){this(ds,0);}
    public JdbcGoalStore(DataSource ds,int maxRunning){
        if(maxRunning<0||maxRunning>256)throw new IllegalArgumentException("limite de execução 0..256");
        this.ds=Objects.requireNonNull(ds);this.maxRunning=maxRunning;
    }
    private static String id(String s){if(s==null||!s.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}"))throw new IllegalArgumentException("id invalido");return s;}
    public record GoalView(GoalState state,long version,long eventSeq){}
    public record TaskView(String taskId,TaskState state,long version,int attempts,UUID attemptId){}
    public record Lease(String tenant,String goalId,String taskId,UUID attemptId,String worker,long fence,long version,Instant expires){}
    public record Event(long seq,UUID eventId,String kind,String taskId){}
    public record DeadLetter(String taskId,int attempts,String reason){}
    private record G(GoalState state,long version,long seq,Instant deadline,String mode){}
    private record T(String id,TaskState state,long version,int attempts,int maxAttempts,String resource,String repo,String sha,UUID attempt){}
    private record A(UUID id,String worker,long fence,Instant until,String state){}
    private record R(UUID attempt,String digest){}

    private static G lockGoal(Connection c,String tenant,String goal) throws SQLException{
        return one(c,"select state,version,event_seq,deadline,execution_mode from ao_goal where tenant=? and goal_id=? for update",
            r->new G(GoalState.valueOf(r.getString(1)),r.getLong(2),r.getLong(3),instant(r,4),r.getString(5)),id(tenant),id(goal));
    }
    private static T taskRow(ResultSet r) throws SQLException{
        return new T(r.getString(1),TaskState.valueOf(r.getString(2)),r.getLong(3),r.getInt(4),r.getInt(5),r.getString(6),r.getString(7),r.getString(8),r.getObject(9,UUID.class));
    }
    private static final String TCOL="task_id,state,version,attempts,max_attempts,resource_key,repository,commit_sha,attempt_id";
    private static T task(Connection c,String tenant,String goal,String task) throws SQLException{
        return one(c,"select "+TCOL+" from ao_task where tenant=? and goal_id=? and task_id=? for update",JdbcGoalStore::taskRow,tenant,goal,id(task));
    }
    private static A attempt(Connection c,String tenant,String goal,T t) throws SQLException{
        if(t.attempt()==null)throw new IllegalStateException("sem tentativa");
        return one(c,"select attempt_id,worker_id,fence,lease_until,state from ao_attempt where tenant=? and goal_id=? and task_id=? and attempt_id=?",
            r->new A(r.getObject(1,UUID.class),r.getString(2),r.getLong(3),instant(r,4),r.getString(5)),tenant,goal,t.id(),t.attempt());
    }
    static void event(Connection c,String tenant,String goal,String kind,String task) throws SQLException{
        long seq=one(c,"update ao_goal set event_seq=event_seq+1 where tenant=? and goal_id=? returning event_seq",r->r.getLong(1),tenant,goal);
        UUID e=UUID.randomUUID();
        exec(c,"insert into ao_journal(tenant,goal_id,seq,event_id,kind,task_id) values(?,?,?,?,?,?)",tenant,goal,seq,e,kind,task);
        exec(c,"insert into ao_outbox(tenant,goal_id,event_id) values(?,?,?)",tenant,goal,e);
    }
    private static void cas(boolean ok){if(!ok)throw new IllegalStateException("estado, fence ou versao invalida");}
    private static void active(G g,Instant now){cas(g.state()==GoalState.ACTIVE&&now.isBefore(g.deadline()));}
    private static GoalView view(G g){return new GoalView(g.state(),g.version(),g.seq());}
    private static TaskView view(T t){return new TaskView(t.id(),t.state(),t.version(),t.attempts(),t.attempt());}
    private static void state(Connection c,String tenant,String goal,T t,TaskState s) throws SQLException{
        cas(exec(c,"update ao_task set state=?,version=version+1 where tenant=? and goal_id=? and task_id=? and version=?",s.name(),tenant,goal,t.id(),t.version())==1);
        event(c,tenant,goal,"TASK_"+s.name(),t.id());
    }
    private static void failTask(Connection c,String tenant,String goal,T t,String reason) throws SQLException{
        cas(Set.of("ATTEMPTS_EXHAUSTED","DEADLINE_EXPIRED").contains(reason));
        cas(exec(c,"update ao_task set state='FAILED',failure_code=?,version=version+1 where tenant=? and goal_id=? and task_id=? and version=?",reason,tenant,goal,t.id(),t.version())==1);
        event(c,tenant,goal,"TASK_FAILED_"+reason,t.id());
    }
    private static void goalState(Connection c,String tenant,String goal,G g,GoalState s) throws SQLException{
        cas(exec(c,"update ao_goal set state=?,version=version+1 where tenant=? and goal_id=? and version=?",s.name(),tenant,goal,g.version())==1);
        event(c,tenant,goal,"GOAL_"+s.name(),null);
    }
    static void promote(Connection c,String tenant,String goal) throws SQLException{
        var ids=query(c,"""
            select t.task_id from ao_task t where t.tenant=? and t.goal_id=? and t.state='PLANNED'
            and not exists(select 1 from ao_dependency d join ao_task p on p.tenant=d.tenant and p.goal_id=d.goal_id and p.task_id=d.predecessor
            where d.tenant=t.tenant and d.goal_id=t.goal_id and d.task_id=t.task_id and p.state<>'COMPLETED') order by t.task_id
            """,r->r.getString(1),tenant,goal);
        for(var id:ids)state(c,tenant,goal,task(c,tenant,goal,id),TaskState.READY);
    }
    /** Finaliza quando não há trabalho executável; não bloqueia tarefas independentes. */
    private static void settleActive(Connection c,String tenant,String goal) throws SQLException{
        G g=lockGoal(c,tenant,goal);
        if(g.state()!=GoalState.ACTIVE)return;
        while(true){
            var blocked=query(c,"""
                select t.task_id from ao_task t where t.tenant=? and t.goal_id=? and t.state='PLANNED'
                and exists(select 1 from ao_dependency d join ao_task p on p.tenant=d.tenant and p.goal_id=d.goal_id and p.task_id=d.predecessor
                where d.tenant=t.tenant and d.goal_id=t.goal_id and d.task_id=t.task_id and p.state in ('FAILED','BLOCKED','CANCELLED')) order by t.task_id
                """,r->r.getString(1),tenant,goal);
            if(blocked.isEmpty())break;
            for(var id:blocked)state(c,tenant,goal,task(c,tenant,goal,id),TaskState.BLOCKED);
        }
        if(count(c,"select count(*) from ao_task where tenant=? and goal_id=? and state<>'COMPLETED'",tenant,goal)==0){
            goalState(c,tenant,goal,g,GoalLifecycle.next(g.state(),GoalLifecycle.Action.COMPLETE,GoalLifecycle.Verification.ALL_TASKS_QUALIFIED));
        }else if(count(c,"select count(*) from ao_task where tenant=? and goal_id=? and state not in ('COMPLETED','FAILED','BLOCKED','CANCELLED')",tenant,goal)==0
                 &&count(c,"select count(*) from ao_resource where tenant=? and goal_id=?",tenant,goal)==0){
            goalState(c,tenant,goal,g,GoalLifecycle.next(g.state(),GoalLifecycle.Action.FAIL,GoalLifecycle.Verification.NO_ACTIVE_ATTEMPTS));
        }
    }
    public GoalView submitFixture(String tenant,Goal goal,Plan plan){
        return submit(tenant,goal,plan,"LEGACY_FIXTURE",Map.of());
    }
    /** Somente provisionador interno confiável; expectativas fixadas antes de qualquer execução. */
    public GoalView submitAdmissionFixture(String tenant,Goal goal,Plan plan,Map<String,String> expectedDigests){
        var expected=Map.copyOf(expectedDigests);
        if(!(goal.requestedCapabilities().equals(Set.of(Capability.READ))||goal.requestedCapabilities().equals(Set.of(Capability.EDIT_WORKSPACE)))
            ||!expected.keySet().equals(new HashSet<>(plan.tasks().stream().map(Task::taskId).toList()))
            ||expected.values().stream().anyMatch(s->!s.matches("[0-9a-f]{64}")))
            throw new IllegalArgumentException("expectativa de fixture invalida");
        return submit(tenant,goal,plan,"ADMISSION_FIXTURE",expected);
    }
    private GoalView submit(String tenant,Goal goal,Plan plan,String mode,Map<String,String> expected){
        id(tenant);Dag.validate(goal,plan);if(plan.revision()!=1)throw new IllegalArgumentException("submissão exige revisão inicial");
        return tx(ds,c->{
            String g=goal.goalId();
            int n=exec(c,"insert into ao_goal(tenant,goal_id,parent_goal_id,goal_payload,plan_payload,plan_revision,deadline,state,execution_mode) values(?,?,?,?,?,1,?,'PLANNED',?) on conflict(tenant,goal_id) do nothing",
                tenant,g,goal.parentGoalId(),json.writeValueAsString(goal),json.writeValueAsString(plan),goal.deadline(),mode);
            G locked=lockGoal(c,tenant,g);
            if(n==0){
                var old=one(c,"""
                    select g.goal_payload,p.plan_payload from ao_goal g join ao_plan_revision p using (tenant,goal_id)
                    where g.tenant=? and g.goal_id=? and p.revision=1
                    """,r->List.of(r.getString(1),r.getString(2)),tenant,g);
                cas(goal.equals(json.readValue(old.get(0),Goal.class))&&plan.equals(json.readValue(old.get(1),Plan.class))&&mode.equals(locked.mode()));
                if(mode.equals("ADMISSION_FIXTURE")){
                    for(var e:expected.entrySet())cas(count(c,"select count(*) from ao_task where tenant=? and goal_id=? and task_id=? and expected_fixture_digest=?",tenant,g,e.getKey(),e.getValue())==1);
                }
                return view(locked);
            }
            cas(now(c).isBefore(goal.deadline()));
            if(goal.parentGoalId()!=null){
                var parent=one(c,"""
                    select goal_payload from ao_goal where tenant=? and goal_id=? and execution_mode=?
                    and state in ('PLANNED','ACTIVE') and deadline>clock_timestamp() for share
                    """,r->json.readValue(r.getString(1),Goal.class),tenant,goal.parentGoalId(),mode);
                DeterministicPlanner.validateChild(parent,goal);
            }
            for(var t:plan.tasks()){
                insertTask(c,tenant,g,t,expected.get(t.taskId()));
            }
            for(var t:plan.tasks())for(var p:t.dependencies())exec(c,"insert into ao_dependency values(?,?,?,?)",tenant,g,t.taskId(),p);
            event(c,tenant,g,"GOAL_CREATED",null);
            exec(c,"insert into ao_plan_revision(tenant,goal_id,revision,plan_payload,journal_seq) values(?,?,1,?,1)",
                tenant,g,json.writeValueAsString(plan));
            return view(lockGoal(c,tenant,g));
        });
    }
    static void insertTask(Connection c,String tenant,String goal,Task t,String digest) throws SQLException{
        var resource=t.source().repository()+":"+t.resourceId();
        exec(c,"insert into ao_task(tenant,goal_id,task_id,repository,commit_sha,resource_key,priority,max_attempts,state,expected_fixture_digest) values(?,?,?,?,?,?,?,?,'PLANNED',?)",
            tenant,goal,t.taskId(),t.source().repository(),t.source().commitSha(),resource,t.priority(),t.maxAttempts(),digest);
    }
    public GoalView status(String tenant,String goal){return tx(ds,c->view(lockGoal(c,tenant,goal)));}
    public List<TaskView> tasks(String tenant,String goal){return tx(ds,c->{lockGoal(c,tenant,goal);return tasks(c,tenant,goal);});}
    static List<TaskView> tasks(Connection c,String tenant,String goal) throws SQLException{
        return List.copyOf(query(c,"select "+TCOL+" from ao_task where tenant=? and goal_id=? order by task_id",
            r->view(taskRow(r)),tenant,goal));
    }
    public GoalView activate(String tenant,String goal,long version){return control(tenant,goal,version,GoalLifecycle.Action.ACTIVATE);}
    public GoalView pause(String tenant,String goal,long version){return control(tenant,goal,version,GoalLifecycle.Action.PAUSE);}
    public GoalView resume(String tenant,String goal,long version){return control(tenant,goal,version,GoalLifecycle.Action.RESUME);}
    private GoalView control(String tenant,String goal,long version,GoalLifecycle.Action action){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);cas(g.version()==version);
            if(action!=GoalLifecycle.Action.PAUSE)cas(now(c).isBefore(g.deadline()));
            var n=GoalLifecycle.next(g.state(),action,GoalLifecycle.Verification.NONE);
            goalState(c,tenant,goal,g,n);
            if(n==GoalState.ACTIVE){promote(c,tenant,goal);settleActive(c,tenant,goal);}
            return view(lockGoal(c,tenant,goal));
        });
    }
    /** Não é IAM nem autorização financeira; somente habilita a fixture determinística. */
    public TaskView admitFixture(String tenant,String goal,String task,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);active(g,now(c));
            T t=task(c,tenant,goal,task);cas(t.version()==version&&t.attempts()<t.maxAttempts());
            cas(count(c,"select count(*) from ao_task where tenant=? and goal_id=? and task_id=? and available_at<=clock_timestamp()",tenant,goal,task)==1);
            state(c,tenant,goal,t,TaskLifecycle.next(t.state(),TaskLifecycle.Event.ADMIT,TaskLifecycle.Proof.ADMISSION));
            return view(task(c,tenant,goal,task));
        });
    }
    public GoalView admissionFixtureStatus(String tenant,String goal){
        return tx(ds,c->{G g=lockGoal(c,tenant,goal);cas(g.mode().equals("ADMISSION_FIXTURE"));return view(g);});
    }
    public Optional<Lease> claimAdmissionFixture(String tenant,String goal,String worker,Duration lease,Set<String> configured){
        var allowed=Set.copyOf(configured);
        if(allowed.size()>256)throw new IllegalArgumentException("limite");
        allowed.forEach(JdbcGoalStore::id);
        return claim(tenant,goal,worker,lease,allowed);
    }
    public Optional<Lease> claimFixture(String tenant,String goal,String worker,Duration lease){
        return claim(tenant,goal,worker,lease,null);
    }
    private Optional<Lease> claim(String tenant,String goal,String worker,Duration lease,Set<String> configured){
        id(worker);long ms=lease.toMillis();if(ms<100||ms>150000)throw new IllegalArgumentException("lease 100..150000ms");
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);active(g,now(c));
            if(configured!=null)cas(g.mode().equals("ADMISSION_FIXTURE"));
            if(maxRunning>0){
                // Serializa a contagem entre réplicas até o commit.
                one(c,"select 1 from (select pg_advisory_xact_lock(hashtext(?))) x",r->r.getInt(1),"ao.claim:"+tenant);
                if(count(c,"select count(*) from ao_task where tenant=? and state='RUNNING'",tenant)>=maxRunning)return Optional.empty();
            }
            String eligible=configured==null?"state='ADMITTED'":"state in ('READY','ADMITTED')";
            var ts=query(c,"select "+TCOL+" from ao_task where tenant=? and goal_id=? and "+eligible+" and attempts<max_attempts and available_at<=clock_timestamp() order by priority desc,available_at,task_id for update skip locked",JdbcGoalStore::taskRow,tenant,goal);
            for(T t:ts){
                if(configured!=null&&!configured.contains(t.id()))continue;
                UUID a=UUID.randomUUID();
                if(exec(c,"insert into ao_resource values(?,?,?,?,?) on conflict(tenant,resource_key) do nothing",tenant,t.resource(),goal,t.id(),a)==0)continue;
                if(t.state()==TaskState.READY){
                    state(c,tenant,goal,t,TaskLifecycle.next(t.state(),TaskLifecycle.Event.ADMIT,TaskLifecycle.Proof.ADMISSION));
                    t=task(c,tenant,goal,t.id());
                }
                long f=one(c,"select nextval('ao_fence_seq')",r->r.getLong(1));
                Instant expiry=now(c).plusMillis(ms);
                if(expiry.isAfter(g.deadline()))expiry=g.deadline();
                cas(now(c).isBefore(expiry));
                cas(exec(c,"""
                    insert into ao_attempt(tenant,goal_id,task_id,attempt_id,worker_id,fence,lease_until,state,plan_revision)
                    select tenant,goal_id,?,?,?,?,?,'RUNNING',plan_revision from ao_goal where tenant=? and goal_id=?
                    """,t.id(),a,worker,f,expiry,tenant,goal)==1);
                cas(exec(c,"update ao_task set state='RUNNING',attempt_id=?,attempts=attempts+1,version=version+1 where tenant=? and goal_id=? and task_id=? and version=? and state='ADMITTED'",a,tenant,goal,t.id(),t.version())==1);
                event(c,tenant,goal,"TASK_RUNNING",t.id());
                return Optional.of(new Lease(tenant,goal,t.id(),a,worker,f,t.version()+1,expiry));
            }
            return Optional.empty();
        });
    }
    private static A validLease(Connection c,G g,T t,Lease l,boolean allowPaused) throws SQLException{
        Instant now=now(c);cas(now.isBefore(g.deadline())&&(g.state()==GoalState.ACTIVE||(allowPaused&&g.state()==GoalState.PAUSED)));
        A a=attempt(c,l.tenant(),l.goalId(),t);
        cas(t.state()==TaskState.RUNNING&&t.version()==l.version()&&a.id().equals(l.attemptId())&&a.worker().equals(l.worker())&&a.fence()==l.fence()
            &&a.state().equals("RUNNING")&&now.isBefore(a.until()));
        cas(count(c,"select count(*) from ao_resource where tenant=? and resource_key=? and goal_id=? and task_id=? and attempt_id=?",l.tenant(),t.resource(),l.goalId(),t.id(),a.id())==1);
        return a;
    }
    public Lease heartbeat(Lease l,Duration extension){
        long ms=extension.toMillis();if(ms<100||ms>60000)throw new IllegalArgumentException("lease");
        return tx(ds,c->{
            G g=lockGoal(c,l.tenant(),l.goalId());T t=task(c,l.tenant(),l.goalId(),l.taskId());A a=validLease(c,g,t,l,true);
            Instant until=now(c).plusMillis(ms);if(until.isAfter(g.deadline()))until=g.deadline();
            cas(now(c).isBefore(until));
            cas(exec(c,"update ao_attempt set lease_until=? where tenant=? and goal_id=? and task_id=? and attempt_id=? and fence=? and worker_id=? and state='RUNNING' and lease_until>clock_timestamp()",until,l.tenant(),l.goalId(),l.taskId(),a.id(),a.fence(),a.worker())==1);
            cas(exec(c,"update ao_task set version=version+1 where tenant=? and goal_id=? and task_id=? and version=?",l.tenant(),l.goalId(),l.taskId(),t.version())==1);
            event(c,l.tenant(),l.goalId(),"HEARTBEAT",t.id());
            return new Lease(l.tenant(),l.goalId(),t.id(),a.id(),a.worker(),a.fence(),t.version()+1,until);
        });
    }
    private static String digest(String tenant,String goal,T t){
        return Migration.sha256(("fixture-v1\n"+tenant+"\n"+goal+"\n"+t.id()+"\n"+t.repo()+"\n"+t.sha()).getBytes(StandardCharsets.UTF_8));
    }
    private static Optional<R> receipt(Connection c,String tenant,String goal,T t) throws SQLException{
        return query(c,"select attempt_id,digest from ao_local_result where tenant=? and goal_id=? and task_id=?",r->new R(r.getObject(1,UUID.class),r.getString(2)),tenant,goal,t.id()).stream().findFirst();
    }
    private static void validateReceipt(String tenant,String goal,T t,R r){cas(r.attempt().equals(t.attempt())&&r.digest().equals(digest(tenant,goal,t)));}
    /** Destino local separado do settlement: transação real, sem Git/SDK/shell. */
    public String recordFixtureReceipt(Lease l){
        return tx(ds,c->{
            G g=lockGoal(c,l.tenant(),l.goalId());T t=task(c,l.tenant(),l.goalId(),l.taskId());
            cas(g.mode().equals("LEGACY_FIXTURE"));
            validLease(c,g,t,l,false);
            String hash=digest(l.tenant(),l.goalId(),t);
            exec(c,"""
                insert into ao_local_result(tenant,goal_id,task_id,attempt_id,digest)
                select a.tenant,a.goal_id,a.task_id,a.attempt_id,?
                from ao_attempt a join ao_goal g on g.tenant=a.tenant and g.goal_id=a.goal_id
                where a.tenant=? and a.goal_id=? and a.task_id=? and a.attempt_id=? and a.fence=? and a.worker_id=?
                and a.state='RUNNING' and a.lease_until>clock_timestamp() and g.state='ACTIVE' and g.deadline>clock_timestamp()
                on conflict(tenant,goal_id,task_id) do nothing
                """,hash,l.tenant(),l.goalId(),t.id(),l.attemptId(),l.fence(),l.worker());
            validLease(c,g,t,l,false);
            validateReceipt(l.tenant(),l.goalId(),t,receipt(c,l.tenant(),l.goalId(),t).orElseThrow());
            return hash;
        });
    }
    private static void attemptState(Connection c,String tenant,String goal,T t,String state) throws SQLException{
        cas(exec(c,"update ao_attempt set state=? where tenant=? and goal_id=? and task_id=? and attempt_id=?",state,tenant,goal,t.id(),t.attempt())==1);
    }
    private static void release(Connection c,String tenant,String goal,T t) throws SQLException{
        cas(exec(c,"delete from ao_resource where tenant=? and resource_key=? and goal_id=? and task_id=? and attempt_id=?",tenant,t.resource(),goal,t.id(),t.attempt())==1);
    }
    public TaskView finishFixture(Lease l){
        return tx(ds,c->{
            G g=lockGoal(c,l.tenant(),l.goalId());T t=task(c,l.tenant(),l.goalId(),l.taskId());cas(g.mode().equals("LEGACY_FIXTURE"));validLease(c,g,t,l,true);
            validateReceipt(l.tenant(),l.goalId(),t,receipt(c,l.tenant(),l.goalId(),t).orElseThrow());
            cas(exec(c,"update ao_attempt set state='VERIFYING' where tenant=? and goal_id=? and task_id=? and attempt_id=? and fence=? and worker_id=? and state='RUNNING' and lease_until>clock_timestamp()",l.tenant(),l.goalId(),l.taskId(),l.attemptId(),l.fence(),l.worker())==1);
            state(c,l.tenant(),l.goalId(),t,TaskState.VERIFYING);
            return view(task(c,l.tenant(),l.goalId(),t.id()));
        });
    }
    public int expire(String tenant,String goal){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);
            var expired=query(c,"select t.task_id from ao_task t join ao_attempt a on a.tenant=t.tenant and a.goal_id=t.goal_id and a.task_id=t.task_id and a.attempt_id=t.attempt_id where t.tenant=? and t.goal_id=? and t.state='RUNNING' and (a.lease_until<=clock_timestamp() or ?<=clock_timestamp()) order by t.task_id",r->r.getString(1),tenant,goal,g.deadline());
            for(var id:expired){T t=task(c,tenant,goal,id);attemptState(c,tenant,goal,t,"RECONCILING");state(c,tenant,goal,t,TaskState.RECONCILING);}
            if(!now(c).isBefore(g.deadline())&&(g.state()==GoalState.ACTIVE||g.state()==GoalState.PAUSED)){
                var pending=query(c,"select "+TCOL+" from ao_task where tenant=? and goal_id=? and state in ('PLANNED','READY','ADMITTED') order by task_id",JdbcGoalStore::taskRow,tenant,goal);
                for(var t:pending)failTask(c,tenant,goal,t,"DEADLINE_EXPIRED");
            }
            settleActive(c,tenant,goal);
            return expired.size();
        });
    }
    public TaskView reconcileFixture(String tenant,String goal,String task,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);T t=task(c,tenant,goal,task);cas(g.mode().equals("LEGACY_FIXTURE")&&t.version()==version&&t.state()==TaskState.RECONCILING);
            cas(attempt(c,tenant,goal,t).state().equals("RECONCILING"));
            var result=receipt(c,tenant,goal,t);
            if(result.isPresent())validateReceipt(tenant,goal,t,result.get());
            if(g.state()==GoalState.CANCELLING){
                attemptState(c,tenant,goal,t,"CANCELLED");release(c,tenant,goal,t);state(c,tenant,goal,t,TaskState.CANCELLED);
            }else if(result.isPresent()){
                attemptState(c,tenant,goal,t,"VERIFYING");state(c,tenant,goal,t,TaskState.VERIFYING);
            }else{
                // A ausência só é suficiente neste destino local, que verifica o mesmo fence.
                attemptState(c,tenant,goal,t,"FAILED");release(c,tenant,goal,t);
                boolean retry=t.attempts()<t.maxAttempts()&&now(c).isBefore(g.deadline());
                if(retry){
                    int backoffSeconds=1 << Math.min(t.attempts()-1,3);
                    exec(c,"update ao_task set available_at=clock_timestamp()+make_interval(secs=>?) where tenant=? and goal_id=? and task_id=?",backoffSeconds,tenant,goal,t.id());
                    state(c,tenant,goal,t,TaskState.READY);
                }else failTask(c,tenant,goal,t,now(c).isBefore(g.deadline())?"ATTEMPTS_EXHAUSTED":"DEADLINE_EXPIRED");
            }
            settleActive(c,tenant,goal);
            return view(task(c,tenant,goal,t.id()));
        });
    }
    public TaskView qualifyFixture(String tenant,String goal,String task,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);cas(g.mode().equals("LEGACY_FIXTURE")&&(g.state()==GoalState.ACTIVE||g.state()==GoalState.PAUSED));
            T t=task(c,tenant,goal,task);cas(t.state()==TaskState.VERIFYING&&t.version()==version);
            R r=receipt(c,tenant,goal,t).orElseThrow();validateReceipt(tenant,goal,t,r);
            exec(c,"insert into ao_evidence values(?,?,?,?,?,'deterministic-fixture-v1')",tenant,goal,t.id(),t.attempt(),r.digest());
            state(c,tenant,goal,t,TaskState.QUALIFIED);
            T qualified=task(c,tenant,goal,t.id());
            attemptState(c,tenant,goal,qualified,"SETTLED");release(c,tenant,goal,qualified);state(c,tenant,goal,qualified,TaskState.COMPLETED);
            if(g.state()==GoalState.ACTIVE){
                if(now(c).isBefore(g.deadline()))promote(c,tenant,goal);
                settleActive(c,tenant,goal);
            }
            return view(task(c,tenant,goal,t.id()));
        });
    }
    /** Reconciliação interna: não recebe resultado/uso do worker nem credencial do modelo. */
    public TaskView reconcileAdmissionFixture(String tenant,String goal,String task,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);T t=task(c,tenant,goal,task);
            cas(g.mode().equals("ADMISSION_FIXTURE")&&t.version()==version&&(t.state()==TaskState.RECONCILING||t.state()==TaskState.RUNNING));
            A a=attempt(c,tenant,goal,t);
            boolean reconciling=t.state()==TaskState.RECONCILING;
            cas(a.state().equals(reconciling?"RECONCILING":"RUNNING"));
            var outcome=JdbcAdmissionStore.recover(c,tenant,goal,t.id(),t.attempt(),reconciling);
            if(outcome.state().equals("UNKNOWN")||outcome.state().equals("WAIT"))return view(t);
            if(outcome.state().equals("COMPLETED")){
                // A expectativa é fixada antes da execução por fonte confiável; não aceita só FINISH do adapter.
                String expected=one(c,"select expected_fixture_digest from ao_task where tenant=? and goal_id=? and task_id=?",r->r.getString(1),tenant,goal,t.id());
                cas(expected!=null&&expected.equals(outcome.digest())&&outcome.units()==1);
                if(g.state()==GoalState.CANCELLING){
                    cas(reconciling);
                    attemptState(c,tenant,goal,t,"CANCELLED");release(c,tenant,goal,t);state(c,tenant,goal,t,TaskState.CANCELLED);
                }else{
                    cas(g.state()==GoalState.ACTIVE||g.state()==GoalState.PAUSED);
                    attemptState(c,tenant,goal,t,"VERIFYING");state(c,tenant,goal,t,TaskState.VERIFYING);
                    T verifying=task(c,tenant,goal,t.id());
                    exec(c,"insert into ao_evidence values(?,?,?,?,?,'admission-fixture-v1')",tenant,goal,t.id(),t.attempt(),expected);
                    state(c,tenant,goal,verifying,TaskState.QUALIFIED);
                    T qualified=task(c,tenant,goal,t.id());
                    attemptState(c,tenant,goal,qualified,"SETTLED");release(c,tenant,goal,qualified);state(c,tenant,goal,qualified,TaskState.COMPLETED);
                    if(g.state()==GoalState.ACTIVE&&now(c).isBefore(g.deadline()))promote(c,tenant,goal);
                }
            }else{
                cas(reconciling&&outcome.state().equals("ABSENT"));
                release(c,tenant,goal,t);
                if(g.state()==GoalState.CANCELLING){
                    attemptState(c,tenant,goal,t,"CANCELLED");state(c,tenant,goal,t,TaskState.CANCELLED);
                }else{
                    attemptState(c,tenant,goal,t,"FAILED");
                    if(t.attempts()<t.maxAttempts()&&now(c).isBefore(g.deadline())){
                        exec(c,"update ao_task set available_at=clock_timestamp()+make_interval(secs=>?) where tenant=? and goal_id=? and task_id=?",1<<Math.min(t.attempts()-1,3),tenant,goal,t.id());
                        state(c,tenant,goal,t,TaskState.READY);
                    }else failTask(c,tenant,goal,t,now(c).isBefore(g.deadline())?"ATTEMPTS_EXHAUSTED":"DEADLINE_EXPIRED");
                }
            }
            settleActive(c,tenant,goal);
            return view(task(c,tenant,goal,t.id()));
        });
    }
    public GoalView requestCancel(String tenant,String goal,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);cas(g.version()==version);
            goalState(c,tenant,goal,g,GoalLifecycle.next(g.state(),GoalLifecycle.Action.REQUEST_CANCEL,GoalLifecycle.Verification.NONE));
            var ts=query(c,"select "+TCOL+" from ao_task where tenant=? and goal_id=? order by task_id",JdbcGoalStore::taskRow,tenant,goal);
            for(var t:ts){
                if(Set.of(TaskState.COMPLETED,TaskState.CANCELLED,TaskState.FAILED).contains(t.state()))continue;
                if(t.state()==TaskState.RUNNING||t.state()==TaskState.VERIFYING){
                    attemptState(c,tenant,goal,t,"RECONCILING");state(c,tenant,goal,t,TaskState.RECONCILING);
                }else if(t.state()!=TaskState.RECONCILING)state(c,tenant,goal,t,TaskState.CANCELLED);
            }
            return view(lockGoal(c,tenant,goal));
        });
    }
    public GoalView confirmCancel(String tenant,String goal,long version){
        return tx(ds,c->{
            G g=lockGoal(c,tenant,goal);cas(g.version()==version);
            cas(count(c,"select count(*) from ao_resource where tenant=? and goal_id=?",tenant,goal)==0);
            cas(count(c,"select count(*) from ao_task where tenant=? and goal_id=? and state not in ('COMPLETED','CANCELLED','FAILED')",tenant,goal)==0);
            goalState(c,tenant,goal,g,GoalLifecycle.next(g.state(),GoalLifecycle.Action.CONFIRM_CANCEL,GoalLifecycle.Verification.NO_ACTIVE_ATTEMPTS));
            return view(lockGoal(c,tenant,goal));
        });
    }
    /** Objetivos admitidos ainda não terminais; entrada do laço do serviço. */
    public List<String> openGoals(String tenant){
        return tx(ds,c->query(c,// AO-35: atende primeiro quem está há mais tempo sem execução; o prazo só desempata.
            """
            select g.goal_id from ao_goal g where g.tenant=? and g.execution_mode='ADMISSION_FIXTURE'
              and g.state not in ('COMPLETED','CANCELLED','FAILED')
            order by (select coalesce(max(a.fence),0) from ao_attempt a where a.tenant=g.tenant and a.goal_id=g.goal_id),
                     g.deadline,g.goal_id limit 256
            """,r->r.getString(1),id(tenant)));
    }
    public record Evidence(String taskId,UUID attemptId,String digest,String verifier){}
    public List<Evidence> evidence(String tenant,String goal){
        return tx(ds,c->{lockGoal(c,tenant,goal);return query(c,"select task_id,attempt_id,digest,verifier from ao_evidence where tenant=? and goal_id=? order by task_id",r->new Evidence(r.getString(1),r.getObject(2,UUID.class),r.getString(3),r.getString(4)),tenant,goal);});
    }
    /**
     * AO-34: depois de restaurar um backup, invalida os leases restaurados e avança o fence além do que
     * o banco anterior possa ter emitido. A reconciliação segue pelo tick normal. Rodar com workers parados.
     */
    public int fenceAfterRestore(long jump){
        if(jump<1||jump>1_000_000_000_000L)throw new IllegalArgumentException("salto inválido");
        return tx(ds,c->{
            one(c,"select setval('ao_fence_seq',nextval('ao_fence_seq')+?)",r->r.getLong(1),jump);
            return exec(c,"update ao_attempt set lease_until=clock_timestamp() where state='RUNNING' and lease_until>clock_timestamp()");
        });
    }
    /** AO-37: contagens agregadas, sem identificadores, para painel e métricas. */
    public record Overview(Map<String,Long> goals,Map<String,Long> tasks,long limitUnits,long reservedUnits,long spentUnits){}
    public Overview overview(String tenant){
        return tx(ds,c->{
            var goals=new TreeMap<String,Long>();var tasks=new TreeMap<String,Long>();
            query(c,"select state,count(*) from ao_goal where tenant=? group by state",r->goals.put(r.getString(1),r.getLong(2)),id(tenant));
            query(c,"select state,count(*) from ao_task where tenant=? group by state",r->tasks.put(r.getString(1),r.getLong(2)),tenant);
            long[] units=one(c,"select coalesce(sum(limit_units),0),coalesce(sum(reserved_units),0),coalesce(sum(spent_units),0) from ao_budget where tenant=?",
                r->new long[]{r.getLong(1),r.getLong(2),r.getLong(3)},tenant);
            return new Overview(goals,tasks,units[0],units[1],units[2]);
        });
    }
    /** Journal completo, paginado por sequência; não altera a outbox. */
    public List<Event> journal(String tenant,String goal,long after){
        return tx(ds,c->{lockGoal(c,tenant,goal);return query(c,"select seq,event_id,kind,task_id from ao_journal where tenant=? and goal_id=? and seq>? order by seq limit 256",JdbcGoalStore::rowEvent,tenant,goal,after);});
    }
    private static Event rowEvent(ResultSet r) throws SQLException{return new Event(r.getLong(1),r.getObject(2,UUID.class),r.getString(3),r.getString(4));}
    public List<Event> pending(String tenant,String goal){
        return tx(ds,c->{lockGoal(c,tenant,goal);return query(c,"select j.seq,j.event_id,j.kind,j.task_id from ao_journal j join ao_outbox o using(tenant,goal_id,event_id) where j.tenant=? and j.goal_id=? and not o.delivered order by j.seq limit 256",JdbcGoalStore::rowEvent,tenant,goal);});
    }
    public List<DeadLetter> deadLetters(String tenant,String goal){
        return tx(ds,c->{lockGoal(c,tenant,goal);return query(c,"select task_id,attempts,failure_code from ao_task where tenant=? and goal_id=? and state='FAILED' order by task_id",r->new DeadLetter(r.getString(1),r.getInt(2),r.getString(3)),tenant,goal);});
    }
    public void ack(String tenant,String goal,UUID eventId){
        tx(ds,c->{lockGoal(c,tenant,goal);cas(exec(c,"update ao_outbox set delivered=true where tenant=? and goal_id=? and event_id=?",tenant,goal,eventId)==1);return null;});
    }
    /** O consumidor aplica sua própria projeção em transação futura. Aqui o inbox só deduplica/ordena o recibo. */
    public boolean consume(String tenant,String goal,String consumer,UUID eventId){
        id(consumer);
        return tx(ds,c->{
            lockGoal(c,tenant,goal);
            long seq=one(c,"select seq from ao_journal where tenant=? and goal_id=? and event_id=?",r->r.getLong(1),tenant,goal,eventId);
            if(count(c,"select count(*) from ao_inbox where tenant=? and goal_id=? and consumer=? and event_id=?",tenant,goal,consumer,eventId)==1)return false;
            long prev=count(c,"select coalesce(max(seq),0) from ao_inbox where tenant=? and goal_id=? and consumer=?",tenant,goal,consumer);
            cas(seq==prev+1);
            exec(c,"insert into ao_inbox values(?,?,?,?,?)",tenant,goal,consumer,eventId,seq);
            return true;
        });
    }
}
