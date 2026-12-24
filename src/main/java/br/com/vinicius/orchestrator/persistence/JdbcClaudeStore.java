package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.util.*;
import static br.com.vinicius.orchestrator.persistence.Sql.*;

/** Pergunta imutável ao executor Claude e o que ele devolveu. */
public final class JdbcClaudeStore {
    public record Run(String body,String sessionId,String answer,String outcome,String usage){}
    private final DataSource ds;
    public JdbcClaudeStore(DataSource ds){this.ds=Objects.requireNonNull(ds);}
    public void save(String tenant,String goal,String body){
        tx(ds,c->{
            exec(c,"insert into ao_claude(tenant,goal_id,body) values(?,?,?) on conflict do nothing",tenant,goal,body);
            if(!one(c,"select body from ao_claude where tenant=? and goal_id=?",r->r.getString(1),tenant,goal).equals(body))
                throw new IllegalStateException("pergunta diferente para o mesmo objetivo");
            return null;
        });
    }
    public void finish(String tenant,String goal,String sessionId,String answer,String outcome,String usage){
        tx(ds,c->{exec(c,"update ao_claude set session_id=?,answer=?,outcome=?,usage=? where tenant=? and goal_id=?",sessionId,answer,outcome,usage,tenant,goal);return null;});
    }
    public Optional<Run> find(String tenant,String goal){
        return tx(ds,c->query(c,"select body,session_id,answer,outcome,usage from ao_claude where tenant=? and goal_id=?",
            r->new Run(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)),tenant,goal).stream().findFirst());
    }
}
