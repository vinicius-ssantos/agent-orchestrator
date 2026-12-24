package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.util.*;
import static br.com.vinicius.orchestrator.persistence.Sql.*;

/** Pedido imutável de PR e a URL obtida. */
public final class JdbcPrStore {
    public record Pr(String body,String url){}
    private final DataSource ds;
    public JdbcPrStore(DataSource ds){this.ds=Objects.requireNonNull(ds);}
    public void save(String tenant,String goal,String body){
        tx(ds,c->{
            exec(c,"insert into ao_pr(tenant,goal_id,body) values(?,?,?) on conflict do nothing",tenant,goal,body);
            if(!one(c,"select body from ao_pr where tenant=? and goal_id=?",r->r.getString(1),tenant,goal).equals(body))
                throw new IllegalStateException("pedido diferente para o mesmo objetivo");
            return null;
        });
    }
    public void url(String tenant,String goal,String url){
        tx(ds,c->{exec(c,"update ao_pr set url=? where tenant=? and goal_id=?",url,tenant,goal);return null;});
    }
    public Optional<Pr> find(String tenant,String goal){
        return tx(ds,c->query(c,"select body,url from ao_pr where tenant=? and goal_id=?",r->new Pr(r.getString(1),r.getString(2)),tenant,goal).stream().findFirst());
    }
}
