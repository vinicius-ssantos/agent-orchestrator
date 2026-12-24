package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.util.*;
import static br.com.vinicius.orchestrator.persistence.Sql.*;

/** Texto imutável do relatório de um objetivo; é a própria entrada selada pela tarefa. */
public final class JdbcReportStore {
    private final DataSource ds;
    public JdbcReportStore(DataSource ds){this.ds=Objects.requireNonNull(ds);}
    /** Idempotente para o mesmo texto; recusa trocar o conteúdo de um objetivo. */
    public void save(String tenant,String goal,String body){
        tx(ds,c->{
            exec(c,"insert into ao_report(tenant,goal_id,body) values(?,?,?) on conflict do nothing",tenant,goal,body);
            if(!one(c,"select body from ao_report where tenant=? and goal_id=?",r->r.getString(1),tenant,goal).equals(body))
                throw new IllegalStateException("relatorio diferente para o mesmo objetivo");
            return null;
        });
    }
    public Optional<String> find(String tenant,String goal){
        return tx(ds,c->query(c,"select body from ao_report where tenant=? and goal_id=?",r->r.getString(1),tenant,goal).stream().findFirst());
    }
}
