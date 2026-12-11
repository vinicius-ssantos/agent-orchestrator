package br.com.vinicius.orchestrator.persistence;

import org.postgresql.ds.PGSimpleDataSource;
import java.time.Instant;
import java.util.UUID;

/** Processo de teste: escreve recibo em transação independente e termina antes de settlement. */
public final class FixtureCrashWorker {
    private FixtureCrashWorker(){}
    public static void main(String[] args){
        var url=System.getenv("AO_TEST_DSN");
        if(url==null||!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/ao_m1_fixture")||args.length!=8)
            throw new IllegalStateException("somente fixture");
        var ds=new PGSimpleDataSource();ds.setURL(url);ds.setUser(System.getenv("AO_TEST_USER"));ds.setPassword(System.getenv("AO_TEST_PASSWORD"));ds.setConnectTimeout(5);ds.setSocketTimeout(15);
        var l=new JdbcGoalStore.Lease(args[0],args[1],args[2],UUID.fromString(args[3]),args[4],Long.parseLong(args[5]),Long.parseLong(args[6]),Instant.parse(args[7]));
        new JdbcGoalStore(ds).recordFixtureReceipt(l);
        Runtime.getRuntime().halt(72);
    }
}
