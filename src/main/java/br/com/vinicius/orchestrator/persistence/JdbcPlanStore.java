package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner.Cause;
import br.com.vinicius.orchestrator.domain.DeterministicPlanner.Change;
import br.com.vinicius.orchestrator.domain.TaskLifecycle;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.*;
import java.util.*;

import static br.com.vinicius.orchestrator.persistence.Sql.*;

/** O mesmo lock de goal serializa replanejamento, claim, cancelamento e settlement. */
public final class JdbcPlanStore {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final DataSource ds;

    public JdbcPlanStore(DataSource ds) { this.ds = Objects.requireNonNull(ds); }

    public record Revision(Plan plan, long journalSeq, Change change) {}
    public record Status(long revision, long journalSeq, List<String> stalled) {}
    public record Observation(GoalState state, List<JdbcGoalStore.TaskView> tasks, Status plan) {}
    private record Current(Goal goal, Plan plan, long seq, String mode, GoalState state) {}
    private record Work(String id, TaskState state, String digest) {}

    private static Current current(Connection c, String tenant, String id) throws SQLException {
        // READ COMMITTED exige uma nova fotografia depois de esperar outra revisão terminar.
        one(c, "select goal_id from ao_goal where tenant=? and goal_id=? for update", r -> r.getString(1), tenant, id);
        return one(c, """
            select g.goal_payload,p.plan_payload,g.event_seq,g.execution_mode,g.state
            from ao_goal g join ao_plan_revision p on g.tenant=p.tenant and g.goal_id=p.goal_id
            and g.plan_revision=p.revision and g.plan_payload=p.plan_payload
            where g.tenant=? and g.goal_id=?
            """, r -> new Current(JSON.readValue(r.getString(1), Goal.class),
                JSON.readValue(r.getString(2), Plan.class), r.getLong(3), r.getString(4),
                GoalState.valueOf(r.getString(5))), tenant, id);
    }

    /** Duas tentativas sem recibo desde o último avanço. Heartbeat e tempo ocioso não contam. */
    private static List<String> stalled(Connection c, String tenant, String id) throws SQLException {
        return List.copyOf(query(c, """
            select t.task_id from ao_task t join ao_journal j using(tenant,goal_id,task_id)
            where t.tenant=? and t.goal_id=? and t.state='READY' and t.attempts>=2
            and j.kind='TASK_RECONCILING' and j.seq>(
                select max(seq) from ao_journal where tenant=t.tenant and goal_id=t.goal_id
                and kind in ('GOAL_CREATED','PLAN_REVISED','TASK_COMPLETED'))
            group by t.task_id having count(*)>=2 order by t.task_id
            """, r -> r.getString(1), tenant, id));
    }

    public Status status(String tenant, String id) {
        return tx(ds, c -> {
            var g = current(c, tenant, id);
            return new Status(g.plan().revision(), g.seq(), stalled(c, tenant, id));
        });
    }

    /** A versão entregue ao operador identifica exatamente a fila que ele viu. */
    public Observation observeAdmission(String tenant, String id) {
        return tx(ds, c -> {
            var g = current(c, tenant, id);
            require(g.mode().equals("ADMISSION_FIXTURE"));
            return new Observation(g.state(), JdbcGoalStore.tasks(c, tenant, id),
                    new Status(g.plan().revision(), g.seq(), stalled(c, tenant, id)));
        });
    }

    public List<Revision> history(String tenant, String id) {
        return tx(ds, c -> {
            var g = current(c, tenant, id);
            var rows = query(c, """
                select plan_payload,journal_seq,request_id,cause,target_task from ao_plan_revision
                where tenant=? and goal_id=? order by revision
                """, JdbcPlanStore::revision, tenant, id);
            require(rows.size() == g.plan().revision());
            return List.copyOf(rows);
        });
    }

    private static Revision revision(ResultSet r) throws SQLException {
        var plan = JSON.readValue(r.getString(1), Plan.class);
        long seq = r.getLong(2);
        var change = plan.revision() == 1 ? null : new Change(r.getObject(3, UUID.class),
                plan.revision() - 1, seq - 1, Cause.valueOf(r.getString(4)), r.getString(5));
        return new Revision(plan, seq, change);
    }

    /** Somente fixtures locais. O evento não fornece plano, ferramenta, grant, digest ou preço. */
    public Revision replan(String tenant, String id, Change change) {
        Objects.requireNonNull(change);
        return tx(ds, c -> {
            var g = current(c, tenant, id);
            var seen = query(c, """
                select plan_payload,journal_seq,request_id,cause,target_task from ao_plan_revision
                where tenant=? and goal_id=? and request_id=?
                """, JdbcPlanStore::revision, tenant, id, change.eventId());
            if (!seen.isEmpty()) {
                require(change.equals(seen.getFirst().change()));
                return seen.getFirst();
            }
            require(g.state() == GoalState.ACTIVE && g.seq() == change.journalSeq()
                    && g.goal().goalId().equals(id) && now(c).isBefore(g.goal().deadline())
                    && g.goal().requestedCapabilities().equals(Set.of(Capability.READ)));
            boolean admitted = g.mode().equals("ADMISSION_FIXTURE");
            var rows = query(c, """
                select task_id,state,expected_fixture_digest from ao_task where tenant=? and goal_id=?
                """, r -> new Work(r.getString(1), TaskState.valueOf(r.getString(2)), r.getString(3)), tenant, id);
            var states = new HashMap<String, TaskState>();
            for (var row : rows) {
                states.put(row.id(), row.state());
                if (admitted) require(digest(id, row.id()).equals(row.digest()));
            }
            var next = DeterministicPlanner.revise(g.goal(), g.plan(), change, states,
                    Set.copyOf(stalled(c, tenant, id)));
            if (admitted) {
                require(g.goal().objective().equals("wave1"));
                require(count(c, """
                    select count(*) from (
                        select goal_id from ao_pr where tenant=? and goal_id=?
                        union all select goal_id from ao_claude where tenant=? and goal_id=?
                        union all select goal_id from ao_report where tenant=? and goal_id=?
                    ) special
                    """, tenant, id, tenant, id, tenant, id) == 0);
                long pending = next.tasks().stream().filter(t -> !states.containsKey(t.taskId())
                        || states.get(t.taskId()) == TaskState.READY || states.get(t.taskId()) == TaskState.PLANNED).count();
                // Viabilidade mínima sob lock. Só reserve() debita e autoriza a tentativa.
                long balance = count(c, """
                    select limit_units-spent_units-reserved_units from ao_budget
                    where tenant=? and budget_id=? for update
                    """, tenant, g.goal().budgetRef());
                require(pending <= balance);
            }
            JdbcGoalStore.event(c, tenant, id, "PLAN_REVISED", change.taskId());
            long seq = g.seq() + 1;
            String payload = JSON.writeValueAsString(next);
            exec(c, """
                insert into ao_plan_revision(tenant,goal_id,revision,plan_payload,journal_seq,request_id,cause,target_task)
                values(?,?,?,?,?,?,?,?)
                """, tenant, id, next.revision(), payload, seq, change.eventId(), change.cause().name(), change.taskId());
            require(exec(c, """
                update ao_goal set plan_revision=?,plan_payload=?,version=version+1
                where tenant=? and goal_id=? and plan_revision=? and event_seq=?
                and state='ACTIVE' and deadline>clock_timestamp()
                """, next.revision(), payload, tenant, id, change.revision(), seq) == 1);
            apply(c, tenant, id, g.plan(), next, states, admitted);
            JdbcGoalStore.promote(c, tenant, id);
            return new Revision(next, seq, change);
        });
    }

    private static void apply(Connection c, String tenant, String id, Plan old, Plan next,
                              Map<String, TaskState> states, boolean admitted)
            throws SQLException {
        var previous = new HashMap<String, Task>();
        for (var task : old.tasks()) previous.put(task.taskId(), task);
        for (var task : next.tasks()) {
            if (!previous.containsKey(task.taskId())) {
                JdbcGoalStore.insertTask(c, tenant, id, task, admitted ? digest(id, task.taskId()) : null);
            } else if (!previous.get(task.taskId()).equals(task)) {
                // Conserva backoff, tentativas, resultados e fencing. Invalida o CAS da fila antiga.
                var state = states.get(task.taskId());
                var pending = TaskLifecycle.next(state, TaskLifecycle.Event.REPLAN, TaskLifecycle.Proof.PLAN_REVISION);
                require(exec(c, """
                    update ao_task set state=?,version=version+1
                    where tenant=? and goal_id=? and task_id=? and state=?
                    """, pending.name(), tenant, id, task.taskId(), state.name()) == 1);
                JdbcGoalStore.event(c, tenant, id, "TASK_REPLANNED", task.taskId());
            }
        }
        for (var task : next.tasks()) {
            var before = previous.get(task.taskId());
            for (var dep : new TreeSet<>(task.dependencies())) {
                if (before == null || !before.dependencies().contains(dep))
                    exec(c, "insert into ao_dependency values(?,?,?,?)", tenant, id, task.taskId(), dep);
            }
        }
    }

    private static String digest(String goal, String task) {
        return Migration.sha256(FixtureCoordinator.input(goal, task));
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalStateException("replanejamento incompatível com a versão, o escopo ou o saldo");
    }
}
