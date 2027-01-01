package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.Contracts.Source;
import br.com.vinicius.orchestrator.domain.Experience;
import java.util.*;
import javax.sql.DataSource;

/** AO-29 e AO-30: pedidos de análise já vistos e experiências candidatas. */
public final class JdbcKnowledgeStore {
    private final DataSource ds;
    public JdbcKnowledgeStore(DataSource ds){this.ds=Objects.requireNonNull(ds);}

    /** Falso quando o pedido já foi visto, mesmo depois de reiniciar ou em outra réplica. */
    public boolean remember(String tenant,UUID request,Source source,long units){
        return Sql.tx(ds,c->Sql.exec(c,"insert into ao_analysis_request(tenant,request_id,repository,commit_sha,units) values(?,?,?,?,?) on conflict do nothing",
            tenant,request,source.repository(),source.commitSha(),units)==1);
    }
    /** Uma experiência por tarefa concluída com evidência. Repetir não duplica nem revalida. */
    public List<Experience> propose(String tenant,String goal){
        return Sql.tx(ds,c->{
            Sql.exec(c,"""
                insert into ao_experience(tenant,goal_id,task_id,repository,commit_sha,digest,verifier)
                select e.tenant,e.goal_id,e.task_id,t.repository,t.commit_sha,e.digest,e.verifier
                from ao_evidence e join ao_task t using(tenant,goal_id,task_id)
                join ao_goal g on g.tenant=e.tenant and g.goal_id=e.goal_id
                where e.tenant=? and e.goal_id=? and g.state='COMPLETED' on conflict do nothing
                """,tenant,goal);
            return Sql.query(c,"select task_id,repository,commit_sha,digest,verifier,invalidated from ao_experience where tenant=? and goal_id=? order by task_id",
                r->new Experience(r.getString(1),new Source(r.getString(2),r.getString(3)),List.of(r.getString(4)),List.of(r.getString(5)),
                    r.getBoolean(6)?Experience.State.INVALIDATED:Experience.State.CANDIDATE),tenant,goal);
        });
    }
    /** Fonte que mudou de SHA ou teve o acesso revogado. Não há caminho de volta. */
    public int invalidate(String tenant,String repository,String currentSha,boolean accessRevoked){
        return Sql.tx(ds,c->Sql.exec(c,"update ao_experience set invalidated=true where tenant=? and repository=? and not invalidated and (?::boolean or commit_sha<>?)",
            tenant,repository,accessRevoked,currentSha));
    }
}
