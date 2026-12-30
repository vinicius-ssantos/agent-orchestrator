package br.com.vinicius.orchestrator;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.postgresql.ds.PGSimpleDataSource;

/** Uma fonte por suíte, limitada ao PostgreSQL local descartável. */
public final class PostgresFixture {
    private PostgresFixture() {}

    public static PGSimpleDataSource direct() {
        String url=System.getenv("AO_TEST_DSN");
        if(url==null || !url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/ao_m1_fixture"))
            throw new IllegalStateException("apenas fixture descartável");
        var source=new PGSimpleDataSource();
        source.setURL(url);
        source.setUser(System.getenv("AO_TEST_USER"));
        source.setPassword(System.getenv("AO_TEST_PASSWORD"));
        source.setConnectTimeout(5);
        source.setSocketTimeout(20);
        return source;
    }

    public static HikariDataSource open() {
        var config=new HikariConfig();
        config.setDataSource(direct());
        config.setMaximumPoolSize(8);
        config.setMinimumIdle(1);
        config.setConnectionTimeout(5000);
        return new HikariDataSource(config);
    }
}
