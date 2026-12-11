package br.com.vinicius.orchestrator.persistence;

import javax.sql.DataSource;
import java.sql.*;
import java.time.*;
import java.util.*;

final class Sql {
    private Sql() {}
    interface Tx<T> { T run(Connection c) throws SQLException; }
    interface Row<T> { T read(ResultSet r) throws SQLException; }
    static <T> T tx(DataSource ds,Tx<T> f) {
        try(var c=ds.getConnection()) {
            c.setAutoCommit(false);
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            try { var v=f.run(c); c.commit(); return v; }
            catch(SQLException|RuntimeException|Error ex) {
                try { c.rollback(); } catch(SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            }
        } catch(SQLException ex) { throw new IllegalStateException("falha JDBC ["+ex.getSQLState()+"]",ex); }
    }
    private static PreparedStatement ps(Connection c,String sql,Object... args) throws SQLException {
        var p=c.prepareStatement(sql);
        try {
            p.setQueryTimeout(15);
            for(int i=0;i<args.length;i++) p.setObject(i+1,args[i] instanceof Instant t ? t.atOffset(ZoneOffset.UTC) : args[i]);
            return p;
        } catch(SQLException|RuntimeException e){p.close();throw e;}
    }
    static int exec(Connection c,String sql,Object... args) throws SQLException {
        try(var p=ps(c,sql,args)){return p.executeUpdate();}
    }
    static <T> List<T> query(Connection c,String sql,Row<T> f,Object... args) throws SQLException {
        try(var p=ps(c,sql,args);var r=p.executeQuery()){
            var list=new ArrayList<T>();while(r.next())list.add(f.read(r));return list;
        }
    }
    static <T> T one(Connection c,String sql,Row<T> f,Object... args) throws SQLException {
        var l=query(c,sql,f,args);if(l.size()!=1)throw new IllegalStateException("registro ausente ou ambiguo");return l.getFirst();
    }
    static long count(Connection c,String sql,Object... args) throws SQLException {return one(c,sql,r->r.getLong(1),args);}
    static Instant instant(ResultSet r,int i) throws SQLException {return r.getObject(i,OffsetDateTime.class).toInstant();}
    static Instant now(Connection c) throws SQLException{return one(c,"select clock_timestamp()",r->instant(r,1));}
}
