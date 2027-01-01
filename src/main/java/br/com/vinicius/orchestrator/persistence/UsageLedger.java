package br.com.vinicius.orchestrator.persistence;

import java.util.*;
import javax.sql.DataSource;
import tools.jackson.databind.ObjectMapper;

/** Projeção de uma única fotografia SQL. Não liquida nem reabre operações. */
public final class UsageLedger {
    private final DataSource ds;
    private static final ObjectMapper JSON = new ObjectMapper();
    public UsageLedger(DataSource ds){this.ds=Objects.requireNonNull(ds);}

    public enum Channel { SUBSCRIPTION, LOCAL, GITHUB, UNADMITTED }
    public record Entry(String taskId, UUID attemptId, UUID operationId, String budgetId,
                        Channel channel, String state, Long observedUnits,
                        Long inputTokens, Long outputTokens, long planRevision) {}
    public record Snapshot(String goalId, List<Entry> attempts, long spentUnits, long reservedUnits,
                           Long subscriptionInputTokens, Long subscriptionOutputTokens) {}

    public Snapshot read(String tenant,String goal){
        var rows=Sql.tx(ds,c->Sql.query(c,"""
            select t.task_id,t.attempt_id,a.operation_id,a.budget_id,g.tool,a.state,a.observed_units,
                   case when g.tool='claude.ask' and a.state in ('COMPLETED','UNKNOWN','STARTED')
                        and count(*) filter(where g.tool='claude.ask' and a.state not in ('CANCELLED','RESERVED')) over ()=1
                        and q.outcome='ok' then q.usage end,t.plan_revision
            from ao_attempt t
            left join ao_admission a using(tenant,goal_id,task_id,attempt_id)
            left join ao_grant g on g.tenant=a.tenant and g.grant_id=a.grant_id
            left join ao_claude q on q.tenant=t.tenant and q.goal_id=t.goal_id
            where t.tenant=? and t.goal_id=? order by t.fence
            """,r->{
                Channel channel=switch(r.getString(5)){
                    case null -> Channel.UNADMITTED;
                    case "fixture.hash" -> Channel.LOCAL;
                    case "github.pr" -> Channel.GITHUB;
                    case "claude.ask" -> Channel.SUBSCRIPTION;
                    default -> throw new IllegalStateException("canal desconhecido");
                };
                String usage=r.getString(8);
                return new Entry(r.getString(1),r.getObject(2,UUID.class),r.getObject(3,UUID.class),
                    r.getString(4),channel,r.getString(6),r.getObject(7,Long.class),
                    token(usage,"input_tokens"),token(usage,"output_tokens"),r.getLong(9));
            },tenant,goal));
        long spent=0, reserved=0;
        Long input=0L, output=0L;
        boolean subscription=false;
        for(var row:rows){
            if(row.operationId()==null)continue;
            if(row.observedUnits()==null)reserved++;
            else spent=Math.addExact(spent,row.observedUnits());
            if(row.channel()==Channel.SUBSCRIPTION && !"CANCELLED".equals(row.state())){
                subscription=true;
                input=add(input,row.inputTokens());
                output=add(output,row.outputTokens());
            }
        }
        return new Snapshot(goal,List.copyOf(rows),spent,reserved,subscription?input:null,subscription?output:null);
    }

    public enum Kind { CALL, REVIEW, ADVISOR }
    /** Totais por operação. Um contador ausente em qualquer evento torna o total desconhecido. */
    public record Calls(long events,Long inputTokens,Long outputTokens){}
    /** Evento de uso, inclusive tardio. Repetir o mesmo evento não soma; repetir com outro valor é conflito. */
    public boolean record(String tenant,UUID operation,UUID event,Kind kind,Long inputTokens,Long outputTokens){
        return Sql.tx(ds,c->{
            if(Sql.exec(c,"insert into ao_usage_event values(?,?,?,?,?,?) on conflict do nothing",
                    tenant,operation,event,kind.name(),inputTokens,outputTokens)==1)return true;
            var same=Sql.count(c,"""
                select count(*) from ao_usage_event where tenant=? and operation_id=? and event_id=? and kind=?
                and input_tokens is not distinct from ?::bigint and output_tokens is not distinct from ?::bigint
                """,tenant,operation,event,kind.name(),inputTokens,outputTokens);
            if(same!=1)throw new IllegalStateException("evento de uso divergente");
            return false;
        });
    }
    /**
     * Grava o uso devolvido pelo Claude na operação em andamento do objetivo. O identificador vem da
     * operação, então repetir não soma. Devolve falso se não houver exatamente uma operação iniciada.
     */
    public boolean recordClaude(String tenant,String goal,String usage){
        var operations=Sql.tx(ds,c->Sql.query(c,"""
            select a.operation_id from ao_admission a join ao_grant g on g.tenant=a.tenant and g.grant_id=a.grant_id
            where a.tenant=? and a.goal_id=? and g.tool='claude.ask' and a.state='STARTED'
            """,r->r.getObject(1,UUID.class),tenant,goal));
        if(operations.size()!=1)return false;
        var operation=operations.getFirst();
        var event=UUID.nameUUIDFromBytes(("claude:"+operation).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return record(tenant,operation,event,Kind.CALL,token(usage,"input_tokens"),token(usage,"output_tokens"));
    }
    public record OperationCalls(UUID operationId,Calls calls){}
    public List<OperationCalls> goalCalls(String tenant,String goal){
        var operations=Sql.tx(ds,c->Sql.query(c,"""
            select distinct e.operation_id from ao_usage_event e join ao_admission a using(tenant,operation_id)
            where e.tenant=? and a.goal_id=? order by 1
            """,r->r.getObject(1,UUID.class),tenant,goal));
        return operations.stream().map(o->new OperationCalls(o,calls(tenant,o))).toList();
    }
    public Calls calls(String tenant,UUID operation){
        return Sql.tx(ds,c->Sql.one(c,"""
            select count(*),case when count(*)=count(input_tokens) then sum(input_tokens) end,
                   case when count(*)=count(output_tokens) then sum(output_tokens) end
            from ao_usage_event where tenant=? and operation_id=?
            """,r->new Calls(r.getLong(1),number(r.getBigDecimal(2)),number(r.getBigDecimal(3))),tenant,operation));
    }
    private static Long number(java.math.BigDecimal value){return value==null?null:value.longValueExact();}

    /** AO-21: consumo observado de uma ferramenta. Resultado desconhecido não vira custo zero. */
    public br.com.vinicius.orchestrator.domain.EconomicRouter.History history(String tenant,String tool){
        return Sql.tx(ds,c->Sql.one(c,"""
            select count(*) filter(where a.state='COMPLETED'),count(a.observed_units) filter(where a.state<>'CANCELLED'),
                   count(*) filter(where a.state='UNKNOWN'),coalesce(sum(a.observed_units),0)
            from ao_admission a join ao_grant g on g.tenant=a.tenant and g.grant_id=a.grant_id
            where a.tenant=? and g.tool=?
            """,r->new br.com.vinicius.orchestrator.domain.EconomicRouter.History(r.getLong(1),r.getLong(2),r.getLong(3),r.getLong(4)),tenant,tool));
    }
    private static Long add(Long total,Long value){
        if(total==null||value==null)return null;
        return Math.addExact(total,value);
    }
    private static Long token(String usage,String key){
        if(usage==null)return null;
        try{
            var n=JSON.readTree(usage).path(key);
            if(n.isIntegralNumber()&&n.canConvertToLong()&&n.asLong()>=0)return n.asLong();
        }catch(tools.jackson.core.JacksonException ignored){
            // Dados históricos inválidos não significam consumo zero.
        }
        return null;
    }
}
