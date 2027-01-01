package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public final class Migration {
    private Migration(){}
    static String sha256(byte[] bytes) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static byte[] resource(String name) {
        try(var in=Migration.class.getResourceAsStream("/db/"+name)){
            if(in==null)throw new IllegalStateException("migration ausente");
            return in.readAllBytes();
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
    }
    /** Execução explícita; migrations append-only, verificar checksums anteriores antes de avançar. */
    public static void apply(DataSource ds) {
        var migrations=List.of(resource("V1__durable_goal.sql"),resource("V2__fixture_admission.sql"),resource("V3__admission_reconciliation.sql"),
            resource("V4__report.sql"),resource("V5__github_pr.sql"),resource("V6__claude.sql"),
            resource("V7__plan_history.sql"),resource("V8__usage_event.sql"),
            resource("V9__analysis_experience.sql"),resource("V10__tool_catalog.sql"));
        Sql.tx(ds,c->{
            try(var st=c.createStatement()){
                st.setQueryTimeout(30);
                st.execute("select pg_advisory_xact_lock(2026121101)");
                st.execute("create table if not exists ao_schema_version(version integer primary key, digest char(64) not null)");
            }
            var versions=Sql.query(c,"select version,digest from ao_schema_version order by version",r->r.getInt(1)+":"+r.getString(2));
            if(versions.size()>migrations.size())throw new IllegalStateException("migration futura");
            for(int i=0;i<migrations.size();i++){
                byte[] bytes=migrations.get(i); int version=i+1; String hash=sha256(bytes);
                if(i<versions.size()){
                    if(!versions.get(i).equals(version+":"+hash))throw new IllegalStateException("migration incompatível");
                    continue;
                }
                for(var s:new String(bytes,StandardCharsets.UTF_8).split(";")){
                    if(!s.isBlank())try(var st=c.createStatement()){st.setQueryTimeout(30);st.execute(s);}
                }
                Sql.exec(c,"insert into ao_schema_version values(?,?)",version,hash);
            }
            return null;
        });
    }
}
