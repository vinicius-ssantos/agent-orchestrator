package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.Source;
import br.com.vinicius.orchestrator.domain.ExecutionContracts.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import tools.jackson.databind.ObjectMapper;
import static br.com.vinicius.orchestrator.persistence.Sql.*;

/**
 * Autoridade local de laboratório. Não é Gateway/IAM externo nem FinancialGrant.
 * Unidades inteiras de fixture, sem equivalência monetária e sem provedor remoto.
 * Provisionamento só por código confiável; nenhuma rota pública.
 */
public final class JdbcAdmissionStore {
    private final DataSource ds;
    private final ObjectMapper json=new ObjectMapper();
    private final WorkerIdentity identity;
    /** Modo de laboratório: sem identidade externa (ADR 0007). */
    public JdbcAdmissionStore(DataSource ds){this.ds=Objects.requireNonNull(ds);this.identity=null;}
    /** Reserva, início e conclusão exigem que o principal verificado seja o do grant. */
    public JdbcAdmissionStore(DataSource ds,WorkerIdentity identity){
        this.ds=Objects.requireNonNull(ds);this.identity=Objects.requireNonNull(identity);
    }
    /** Consultado fora da transação para não segurar locks durante a rede. Vazio só no modo de laboratório. */
    private Optional<String> verifiedPrincipal(){
        if(identity==null)return Optional.empty();
        String principal;
        try{principal=identity.verify();}catch(RuntimeException e){
            // O chamador recebe a mesma negação; o motivo fica só no log do processo.
            System.getLogger(JdbcAdmissionStore.class.getName()).log(System.Logger.Level.WARNING,
                "identidade não verificada: {0}",e.getMessage());
            throw new Denied();
        }
        require(principal!=null);
        return Optional.of(principal);
    }
    private static void samePrincipal(Optional<String> verified,Auth a){
        require(verified.isEmpty()||verified.get().equals(a.principal()));
    }
    public static final class Denied extends RuntimeException {public Denied(){super("admissao negada");}}
    private static void require(boolean ok){if(!ok)throw new Denied();}
    private static String id(String s){if(s==null||!s.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}"))throw new Denied();return s;}
    private static String tokenHash(String credential){
        require(credential!=null&&credential.matches("[A-Za-z0-9_-]{43,128}"));
        return Migration.sha256(credential.getBytes(StandardCharsets.UTF_8));
    }
    public record Grant(String tenant,UUID grantId,String principal,Source source,String workspaceRef,String policyRef,String budgetId,Instant expires) {
        public Grant {
            id(tenant);id(principal);id(workspaceRef);id(policyRef);id(budgetId);
            Objects.requireNonNull(grantId);Objects.requireNonNull(source);Objects.requireNonNull(expires);
        }
    }
    public record Budget(long limit,long reserved,long spent){}
    private record Auth(String tenant,UUID grant,String principal,String repository,String sha,String workspace,String policy,String budget,Instant expires){}
    private record Row(UUID operation,UUID grant,String budget,String requestDigest,Status state,Long units,String digest,long seq){}
    record Ticket(String tenant,UUID operation,UUID grant,String requestDigest){}
    private static Result result(Row r){return new Result(r.operation(),r.state(),r.units()==null?UsageStatus.UNKNOWN:UsageStatus.KNOWN,r.units(),r.digest(),r.seq());}

    /** Provisionamento explícito do laboratório; não aceitar estes métodos de um prompt. */
    public void createBudget(String tenant,String budget,long limit){
        id(tenant);id(budget);require(limit>0&&limit<=1_000_000_000L);
        tx(ds,c->{
            exec(c,"insert into ao_budget(tenant,budget_id,limit_units) values(?,?,?) on conflict do nothing",tenant,budget,limit);
            require(count(c,"select limit_units from ao_budget where tenant=? and budget_id=?",tenant,budget)==limit);return null;
        });
    }
    public void provisionGrant(Grant g,String credential){provisionGrant(g,credential,"fixture.hash");}
    /** Um grant vale para uma única ferramenta e um único repositório. */
    public void provisionGrant(Grant g,String credential,String tool){
        require(Arrays.stream(Capability.values()).anyMatch(cap->cap.tool().equals(tool)));
        String hash=tokenHash(credential);
        tx(ds,c->{exec(c,"insert into ao_grant(tenant,grant_id,token_hash,principal,repository,commit_sha,workspace_ref,policy_ref,budget_id,tool,expires) values(?,?,?,?,?,?,?,?,?,?,?)",
            g.tenant(),g.grantId(),hash,g.principal(),g.source().repository(),g.source().commitSha(),g.workspaceRef(),g.policyRef(),g.budgetId(),tool,g.expires());return null;});
    }
    /** Revogar não libera uso incerto nem cria novo grant. */
    public void revoke(String tenant,UUID grant){
        id(tenant);tx(ds,c->{require(exec(c,"update ao_grant set revoked=true where tenant=? and grant_id=?",tenant,grant)==1);return null;});
    }
    public Budget budget(String tenant,String budget){
        id(tenant);id(budget);
        return tx(ds,c->one(c,"select limit_units,reserved_units,spent_units from ao_budget where tenant=? and budget_id=?",r->new Budget(r.getLong(1),r.getLong(2),r.getLong(3)),tenant,budget));
    }
    /** Escopo do objetivo em uma única leitura. A autorização transacional continua obrigatória. */
    public Optional<String> eligibleRepository(String tenant,String goal,String credential,Capability capability){
        if(credential==null||!credential.matches("[A-Za-z0-9_-]{43,128}"))return Optional.empty();
        var eligible=tx(ds,c->query(c,"""
            select gr.repository,gr.principal from ao_grant gr
            join ao_budget b using(tenant,budget_id)
            join ao_goal g on g.tenant=gr.tenant and g.goal_id=?
            where gr.tenant=? and gr.token_hash=? and gr.tool=? and not gr.revoked
            and gr.expires>clock_timestamp() and b.reserved_units<b.limit_units-b.spent_units
            and g.goal_payload::jsonb->>'budgetRef'=gr.budget_id
            and g.goal_payload::jsonb->>'policyRef'=gr.policy_ref
            and jsonb_exists(g.goal_payload::jsonb->'requestedCapabilities',?)
            and exists(select 1 from ao_task t where t.tenant=g.tenant and t.goal_id=g.goal_id
                and t.repository=gr.repository and t.commit_sha=gr.commit_sha
                and t.resource_key=gr.repository||':'||gr.workspace_ref)
            """,r->new String[]{r.getString(1),r.getString(2)},id(goal),id(tenant),tokenHash(credential),capability.tool(),
            capability.action().name()).stream().findFirst());
        if(eligible.isEmpty())return Optional.empty();
        // Identidade errada ou indisponível: zero claim, para não gastar tentativas da tarefa.
        var who=verifiedPrincipal();
        return who.isEmpty()||who.get().equals(eligible.get()[1])?Optional.of(eligible.get()[0]):Optional.empty();
    }

    /** Só o grant original pode continuar uma sessão concluída. Não retorna o texto anterior. */
    public Optional<String> resumableSession(String tenant,String previous,String credential){
        return tx(ds,c->query(c,"""
            select q.session_id from ao_claude q
            join ao_goal g using(tenant,goal_id)
            join ao_admission a using(tenant,goal_id)
            join ao_grant gr on gr.tenant=a.tenant and gr.grant_id=a.grant_id and gr.budget_id=a.budget_id
            where q.tenant=? and q.goal_id=? and q.outcome='ok' and g.state='COMPLETED'
            and a.state='COMPLETED' and gr.token_hash=? and gr.tool=?
            and not gr.revoked and gr.expires>clock_timestamp() and q.session_id is not null
            """,r->r.getString(1),id(tenant),id(previous),tokenHash(credential),Capability.CLAUDE_ASK.tool())
            .stream().filter(s->!s.isBlank()).findFirst());
    }
    /** Pré-verificação antes do claim; reserve/begin/complete continuam sendo a barreira. */
    public boolean admissible(String credential){
        if(credential==null||!credential.matches("[A-Za-z0-9_-]{43,128}"))return false;
        return tx(ds,c->count(c,"select count(*) from ao_grant g join ao_budget b using(tenant,budget_id) where g.token_hash=? and not g.revoked and g.expires>clock_timestamp() and b.reserved_units<b.limit_units-b.spent_units",tokenHash(credential))==1);
    }
    private static Auth auth(Connection c,String credential)throws SQLException{
        var a=query(c,"select tenant,grant_id,principal,repository,commit_sha,workspace_ref,policy_ref,budget_id,expires from ao_grant where token_hash=? and not revoked and expires>clock_timestamp() for update",
            r->new Auth(r.getString(1),r.getObject(2,UUID.class),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8),instant(r,9)),tokenHash(credential));
        require(a.size()==1);return a.getFirst();
    }
    private static void authorizeRequest(Connection c,Auth a,Request r)throws SQLException{
        require(a.repository().equals(r.source().repository())&&a.sha().equals(r.source().commitSha())&&a.workspace().equals(r.workspaceRef()));
        require(now(c).isBefore(r.deadline())&&!r.deadline().isAfter(a.expires()));
        // Mesma ordem de exclusão do motor: lock do goal antes de observar tarefa/lease.
        require(query(c,"select goal_id from ao_goal where tenant=? and goal_id=? for update",x->x.getString(1),a.tenant(),r.goalId()).size()==1);
        require(count(c,"""
            select count(*) from ao_goal g join ao_task t on t.tenant=g.tenant and t.goal_id=g.goal_id
            join ao_attempt a on a.tenant=t.tenant and a.goal_id=t.goal_id and a.task_id=t.task_id and a.attempt_id=t.attempt_id
            join ao_resource l on l.tenant=t.tenant and l.goal_id=t.goal_id and l.task_id=t.task_id and l.attempt_id=a.attempt_id
            where g.tenant=? and g.goal_id=? and t.task_id=? and t.repository=? and t.commit_sha=? and t.resource_key=?
            and g.execution_mode='ADMISSION_FIXTURE' and t.expected_fixture_digest=?
            and g.state='ACTIVE' and t.state='RUNNING' and a.state='RUNNING' and a.attempt_id=?
            and a.worker_id=? and a.fence=? and t.version=? and a.lease_until>clock_timestamp()
            and g.deadline>clock_timestamp() and a.lease_until>=? and g.deadline>=?
            and exists(select 1 from ao_grant gr where gr.tenant=g.tenant and gr.grant_id=? and gr.tool=? and not gr.revoked and gr.expires>clock_timestamp())
            and (g.goal_payload::jsonb->>'policyRef')=? and (g.goal_payload::jsonb->>'budgetRef')=?
            and jsonb_exists(g.goal_payload::jsonb->'requestedCapabilities',?)
            """,a.tenant(),r.goalId(),r.taskId(),a.repository(),a.sha(),a.repository()+":"+a.workspace(),r.inputDigest(),r.attemptId(),
            r.workerId(),r.expectedFence(),r.expectedTaskVersion(),r.deadline(),r.deadline(),a.grant(),r.tool(),a.policy(),a.budget(),
            r.capability().action().name())==1);
    }
    private String fingerprint(Request r){return Migration.sha256(json.writeValueAsString(r).getBytes(StandardCharsets.UTF_8));}
    private static Optional<Row> row(Connection c,Auth a,UUID operation)throws SQLException{
        return query(c,"select operation_id,grant_id,budget_id,request_digest,state,observed_units,result_digest,event_seq from ao_admission where tenant=? and operation_id=? and grant_id=? for update",
            r->new Row(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getString(3),r.getString(4),Status.valueOf(r.getString(5)),r.getObject(6,Long.class),r.getString(7),r.getLong(8)),a.tenant(),operation,a.grant()).stream().findFirst();
    }
    private static Row requiredRow(Connection c,Auth a,UUID operation)throws SQLException{
        return row(c,a,operation).orElseThrow(Denied::new);
    }
    private static void event(Connection c,String tenant,UUID operation,String kind)throws SQLException{
        long seq=one(c,"update ao_admission set event_seq=event_seq+1 where tenant=? and operation_id=? returning event_seq",r->r.getLong(1),tenant,operation);
        exec(c,"insert into ao_execution_event(tenant,operation_id,seq,kind) values(?,?,?,?)",tenant,operation,seq,kind);
    }
    public Result reserve(String credential,Request r){
        Objects.requireNonNull(r);
        var who=verifiedPrincipal();
        return tx(ds,c->{
            Auth a=auth(c,credential);samePrincipal(who,a);authorizeRequest(c,a,r);String hash=fingerprint(r);
            var old=row(c,a,r.operationId());
            if(old.isPresent()){require(old.get().requestDigest().equals(hash));return result(old.get());}
            require(count(c,"select count(*) from ao_admission where tenant=? and (operation_id=? or (goal_id=? and task_id=? and attempt_id=?))",a.tenant(),r.operationId(),r.goalId(),r.taskId(),r.attemptId())==0);
            require(exec(c,"update ao_budget set reserved_units=reserved_units+1 where tenant=? and budget_id=? and reserved_units<limit_units-spent_units",a.tenant(),a.budget())==1);
            exec(c,"insert into ao_admission(tenant,operation_id,grant_id,budget_id,goal_id,task_id,attempt_id,request_digest,deadline,state) values(?,?,?,?,?,?,?,?,?,'RESERVED')",
                a.tenant(),r.operationId(),a.grant(),a.budget(),r.goalId(),r.taskId(),r.attemptId(),hash,r.deadline());
            event(c,a.tenant(),r.operationId(),"RESERVED");return result(requiredRow(c,a,r.operationId()));
        });
    }
    Ticket begin(String credential,Request r){
        var who=verifiedPrincipal();
        return tx(ds,c->{
            Auth a=auth(c,credential);samePrincipal(who,a);authorizeRequest(c,a,r);Row row=requiredRow(c,a,r.operationId());
            require(row.state()==Status.RESERVED&&row.requestDigest().equals(fingerprint(r)));
            require(exec(c,"update ao_admission set state='STARTED' where tenant=? and operation_id=? and state='RESERVED' and deadline>clock_timestamp()",a.tenant(),r.operationId())==1);
            event(c,a.tenant(),r.operationId(),"START_ACK");
            return new Ticket(a.tenant(),r.operationId(),a.grant(),row.requestDigest());
        });
    }
    Result complete(String credential,Request r,Ticket ticket,String digest){
        var who=verifiedPrincipal();
        return tx(ds,c->{
            Auth a=auth(c,credential);samePrincipal(who,a);authorizeRequest(c,a,r);Row row=requiredRow(c,a,r.operationId());
            require(a.tenant().equals(ticket.tenant())&&a.grant().equals(ticket.grant())&&r.operationId().equals(ticket.operation())
                &&row.requestDigest().equals(ticket.requestDigest())&&row.requestDigest().equals(fingerprint(r))&&row.state()==Status.STARTED
                &&r.inputDigest().equals(digest));
            require(exec(c,"update ao_budget set reserved_units=reserved_units-1,spent_units=spent_units+1 where tenant=? and budget_id=? and reserved_units>=1",a.tenant(),row.budget())==1);
            require(exec(c,"update ao_admission set state='COMPLETED',observed_units=1,result_digest=? where tenant=? and operation_id=? and state='STARTED' and deadline>clock_timestamp()",digest,a.tenant(),row.operation())==1);
            // Mesmo lock do grant: revogação só pode linearizar antes ou após esta transação.
            require(count(c,"select count(*) from ao_grant where tenant=? and grant_id=? and not revoked and expires>clock_timestamp()",a.tenant(),a.grant())==1);
            event(c,a.tenant(),row.operation(),"FINISH");return result(requiredRow(c,a,row.operation()));
        });
    }
    void unknown(Ticket t){
        tx(ds,c->{
            if(exec(c,"update ao_admission set state='UNKNOWN' where tenant=? and operation_id=? and grant_id=? and request_digest=? and state='STARTED'",t.tenant(),t.operation(),t.grant(),t.requestDigest())==1)
                event(c,t.tenant(),t.operation(),"UNKNOWN_OUTCOME");
            return null;
        });
    }
    /** Chamado só sob lock do goal, sem adquirir lock de grant (evita inversão de locks). */
    record Recovery(String state,String digest,long units){}
    static Recovery recover(Connection c,String tenant,String goal,String task,UUID attempt,boolean stopped)throws SQLException{
        var rows=query(c,"select operation_id,grant_id,budget_id,request_digest,state,observed_units,result_digest,event_seq from ao_admission where tenant=? and goal_id=? and task_id=? and attempt_id=? for update",
            r->new Row(r.getObject(1,UUID.class),r.getObject(2,UUID.class),r.getString(3),r.getString(4),Status.valueOf(r.getString(5)),r.getObject(6,Long.class),r.getString(7),r.getLong(8)),tenant,goal,task,attempt);
        if(rows.isEmpty())return new Recovery(stopped?"ABSENT":"WAIT",null,0);
        Row r=rows.getFirst();
        if(r.state()==Status.COMPLETED){
            require(r.units()!=null&&r.units()==1&&r.digest()!=null);
            require(count(c,"select count(*) from ao_execution_event where tenant=? and operation_id=? and seq=? and kind='FINISH'",tenant,r.operation(),r.seq())==1);
            return new Recovery("COMPLETED",r.digest(),r.units());
        }
        if(!stopped)return new Recovery("WAIT",null,0);
        if(r.state()==Status.STARTED){
            require(exec(c,"update ao_admission set state='UNKNOWN' where tenant=? and operation_id=? and state='STARTED'",tenant,r.operation())==1);
            event(c,tenant,r.operation(),"RECOVERY_UNKNOWN");
            return new Recovery("UNKNOWN",null,0);
        }
        if(r.state()==Status.UNKNOWN){
            // github.pr procura o PR pelo nome antes de criar, então repetir é seguro.
            // Claude: só uma recusa terminal explícita encerra a tentativa única.
            // Timeout, desconexão e cancelamento local não provam parada do executor.
            // O consumo incerto continua reservado mesmo após recusa.
            boolean canRelease=count(c,"""
                select count(*) from ao_grant gr where gr.tenant=? and gr.grant_id=?
                and (gr.tool='github.pr' or (gr.tool='claude.ask' and exists(
                    select 1 from ao_claude q where q.tenant=gr.tenant and q.goal_id=?
                    and q.outcome in ('auth','billing','limit'))))
                """,tenant,r.grant(),goal)==1;
            return new Recovery(canRelease?"ABSENT":"UNKNOWN",null,0);
        }
        if(r.state()==Status.RESERVED){
            // O goal/task já está RECONCILING: nenhum begin pode passar pelo lock do goal.
            require(exec(c,"update ao_budget set reserved_units=reserved_units-1 where tenant=? and budget_id=? and reserved_units>=1",tenant,r.budget())==1);
            require(exec(c,"update ao_admission set state='CANCELLED',observed_units=0 where tenant=? and operation_id=? and state='RESERVED'",tenant,r.operation())==1);
            event(c,tenant,r.operation(),"RECOVERY_CANCELLED_BEFORE_START");
        }
        return new Recovery("ABSENT",null,0);
    }
    public Result inspect(String credential,UUID operation){
        Objects.requireNonNull(operation);
        var who=verifiedPrincipal();
        return tx(ds,c->{Auth a=auth(c,credential);samePrincipal(who,a);return result(requiredRow(c,a,operation));});
    }
    public List<Event> events(String credential,UUID operation,long after){
        require(after>=0);
        var who=verifiedPrincipal();
        return tx(ds,c->{Auth a=auth(c,credential);samePrincipal(who,a);requiredRow(c,a,operation);
            return query(c,"select seq,kind from ao_execution_event where tenant=? and operation_id=? and seq>? order by seq limit 256",r->new Event(r.getLong(1),r.getString(2)),a.tenant(),operation,after);
        });
    }
    /** Cancelar só reduz o efeito e não exige identidade; ler um resultado concluído exige. */
    public Result cancel(String credential,UUID operation){
        Result cancelled=tx(ds,c->{
            Auth a=auth(c,credential);Row r=requiredRow(c,a,operation);
            if(r.state()==Status.RESERVED){
                require(exec(c,"update ao_budget set reserved_units=reserved_units-1 where tenant=? and budget_id=? and reserved_units>=1",a.tenant(),r.budget())==1);
                require(exec(c,"update ao_admission set state='CANCELLED',observed_units=0 where tenant=? and operation_id=? and state='RESERVED'",a.tenant(),operation)==1);
                event(c,a.tenant(),operation,"CANCELLED_BEFORE_START");
            }else if(r.state()==Status.STARTED){
                require(exec(c,"update ao_admission set state='UNKNOWN' where tenant=? and operation_id=? and state='STARTED'",a.tenant(),operation)==1);
                event(c,a.tenant(),operation,"CANCEL_REQUESTED");
            }
            return result(requiredRow(c,a,operation));
        });
        return cancelled.status()==Status.COMPLETED?inspect(credential,operation):cancelled;
    }
}
