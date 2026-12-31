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
