package br.com.vinicius.orchestrator.persistence;

import br.com.vinicius.orchestrator.domain.ToolCatalog;
import java.util.*;
import javax.sql.DataSource;

/** AO-31: catálogo persistido, igual em todas as réplicas. A revogação não tem caminho de volta. */
public final class JdbcToolStore {
    private final DataSource ds;
    public JdbcToolStore(DataSource ds){this.ds=Objects.requireNonNull(ds);}

    /** Falso quando o nome já existe, admitido ou revogado: a versão admitida não é trocada. */
    public boolean admit(String tenant,String name,String schemaDigest){
        ToolCatalog.name(name);
        if(schemaDigest==null||!schemaDigest.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("digest inválido");
        return Sql.tx(ds,c->Sql.exec(c,"insert into ao_tool(tenant,name,schema_digest) values(?,?,?) on conflict do nothing",
            tenant,name,schemaDigest)==1);
    }
    /** Vale também para nome nunca admitido, que então não pode mais ser admitido. */
    public void revoke(String tenant,String name){
        ToolCatalog.name(name);
        Sql.tx(ds,c->Sql.exec(c,"insert into ao_tool(tenant,name,revoked) values(?,?,true) on conflict(tenant,name) do update set revoked=true",
            tenant,name));
    }
    public Optional<ToolCatalog.Refusal> check(String tenant,String name,String offeredDigest){
        var found=Sql.tx(ds,c->Sql.query(c,"select schema_digest,revoked from ao_tool where tenant=? and name=?",
            r->new Object[]{r.getString(1),r.getBoolean(2)},tenant,name));
        return found.isEmpty()?ToolCatalog.decide(null,false,offeredDigest)
            :ToolCatalog.decide((String)found.get(0)[0],(Boolean)found.get(0)[1],offeredDigest);
    }
}
