package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

public final class Migration {
    private Migration(){}
    static String sha256(byte[] bytes) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    /** Execução explícita em banco AO; nunca executada automaticamente no startup. */
    public static void apply(DataSource ds) {
        final byte[] bytes;
        try(var in=Migration.class.getResourceAsStream("/db/V1__durable_goal.sql")){
            if(in==null)throw new IllegalStateException("migration ausente");bytes=in.readAllBytes();
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
        var hash=sha256(bytes);
        Sql.tx(ds,c->{
            try(var st=c.createStatement()){
                st.setQueryTimeout(30);
                st.execute("select pg_advisory_xact_lock(2026121101)");
                st.execute("create table if not exists ao_schema_version(version integer primary key, digest char(64) not null)");
            }
            var versions=Sql.query(c,"select version,digest from ao_schema_version order by version",r->r.getInt(1)+":"+r.getString(2));
            if(versions.equals(java.util.List.of("1:"+hash)))return null;
            if(!versions.isEmpty())throw new IllegalStateException("migration incompatível");
            for(var s:new String(bytes,StandardCharsets.UTF_8).split(";")){
                if(!s.isBlank())try(var st=c.createStatement()){st.setQueryTimeout(30);st.execute(s);}
            }
            Sql.exec(c,"insert into ao_schema_version values(1,?)",hash);
            return null;
        });
    }
}
