package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.GoalState;
import br.com.vinicius.orchestrator.persistence.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import br.com.vinicius.orchestrator.PostgresFixture;
import com.zaxxer.hikari.HikariDataSource;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class ClaudeServiceTest {
    private static final String OK="{\"type\":\"start\"}\n{\"type\":\"text\",\"text\":\"re\"}\n{\"type\":\"result\",\"text\":\"resposta\",\"session_id\":\"s-1\",\"usage\":{\"input_tokens\":7}}\n";
    private static HikariDataSource ds;
    @AfterAll static void closeFixture(){ if(ds!=null) ds.close(); }
    private final List<String> asked=new ArrayList<>();
    private volatile String reply;
    private volatile int ready=200;
    private HttpServer server;
    private Wave wave;
    private JdbcGoalStore goals;

    @BeforeAll static void database(){
        ds=PostgresFixture.open();
        Migration.apply(ds);
    }
    @BeforeEach void init() throws Exception {
        wave=new Wave(ds);goals=new JdbcGoalStore(ds);
        for(var g:goals.openGoals(Wave.TENANT))if(goals.status(Wave.TENANT,g).state()!=GoalState.CANCELLING)wave.cancel(g);
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/ready",x->{x.sendResponseHeaders(ready,-1);x.close();});
        server.createContext("/run",x->{
            asked.add(new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            var bytes=reply.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200,bytes.length);
            try(var o=x.getResponseBody()){o.write(bytes);}
        });
        server.start();
        reply=OK;
    }
    @AfterEach void stop(){server.stop(0);}
    private static String credential(){
        var b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
    private static String name(String p){return p+"-"+UUID.randomUUID();}
    private Loop worker(String credential){
        return Loop.forClaude(ds,"claude-worker",credential,Duration.ZERO,new ClaudeClient("http://127.0.0.1:"+server.getAddress().getPort()));
    }
    private void drive(String goal,Loop worker){
        var coordinator=new Loop(ds,"coordinator",null,Duration.ZERO);
        for(int i=0;i<10&&goals.status(Wave.TENANT,goal).state()!=GoalState.COMPLETED;i++){coordinator.once();worker.once();}
    }
    @SuppressWarnings("unchecked")
    private Map<String,Object> claude(String goal){return (Map<String,Object>)wave.export(goal).get("claude");}

    @Test void storesTheAnswerAndResumesTheSession(){
        String budget=name("b"),first=name("g"),second=name("g"),cred=credential();
        wave.delegateClaude(budget,3,Duration.ofHours(1),cred);
        wave.ask(first,budget,Duration.ofMinutes(5),"pergunta um","");
        drive(first,worker(cred));
        assertEquals(GoalState.COMPLETED,goals.status(Wave.TENANT,first).state());
        assertEquals("resposta",claude(first).get("answer"));
        var snapshot=(UsageLedger.Snapshot)wave.export(first).get("ledger");
        assertEquals(1,snapshot.spentUnits());
        assertEquals(7L,snapshot.subscriptionInputTokens());
        assertNull(snapshot.subscriptionOutputTokens());
        assertEquals(UsageLedger.Channel.SUBSCRIPTION,snapshot.attempts().getFirst().channel());
        assertEquals(snapshot,new UsageLedger(ds).read(Wave.TENANT,first));
        var calls=new UsageLedger(ds).goalCalls(Wave.TENANT,first);
        assertEquals(1,calls.size());
        assertEquals(new UsageLedger.Calls(1,7L,null),calls.getFirst().calls());
        wave.ask(second,budget,Duration.ofMinutes(5),"pergunta dois",first);
        drive(second,worker(cred));
        assertFalse(asked.get(0).contains("session_id"));
        assertTrue(asked.get(1).contains("\"session_id\":\"s-1\""));
        assertEquals(new JdbcAdmissionStore.Budget(3,0,2),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
    }
    @Test void exhaustedQuotaClaimsNothingAndAFailureIsNotRepeated() throws Exception {
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegateClaude(budget,3,Duration.ofHours(1),cred);
        wave.ask(goal,budget,Duration.ofMinutes(5),"pergunta","");
        ready=503;
        drive(goal,worker(cred));
        assertTrue(asked.isEmpty());
        assertEquals(0,goals.tasks(Wave.TENANT,goal).getFirst().attempts());
        ready=200;reply="{\"type\":\"error\",\"kind\":\"limit\"}\n";
        drive(goal,worker(cred));
        assertEquals(1,asked.size());
        assertEquals("limit",claude(goal).get("outcome"));
        var retained=new UsageLedger(ds).read(Wave.TENANT,goal);
        assertEquals(1,retained.reservedUnits());
        assertNull(retained.attempts().getFirst().observedUnits());
        assertNull(retained.subscriptionInputTokens());
        // Vencido o lease, a tentativa única vira falha, sem repetir, e a fila anda.
        try(var c=ds.getConnection();var st=c.prepareStatement("update ao_attempt set lease_until=clock_timestamp()-interval '1 second' where goal_id=?")){
            st.setString(1,goal);assertEquals(1,st.executeUpdate());
        }
        var coordinator=new Loop(ds,"coordinator",null,Duration.ZERO);
        coordinator.once();coordinator.once();
        assertEquals(GoalState.FAILED,goals.status(Wave.TENANT,goal).state());
        assertEquals(1,asked.size());
        String next=name("g");reply=OK;
        wave.ask(next,budget,Duration.ofMinutes(5),"outra","");
        drive(next,worker(cred));
        assertEquals(GoalState.COMPLETED,goals.status(Wave.TENANT,next).state());
    }
    @Test void refusesSecretsForeignGrantAndRemoteRunner(){
        String budget=name("b"),goal=name("g"),fixture=credential();
        wave.delegate(name("b"),3,Duration.ofHours(1),fixture);
        assertThrows(IllegalArgumentException.class,()->wave.ask(name("g"),budget,Duration.ofMinutes(5),"use sk-ant-oat01-"+"a".repeat(30),""));
        wave.delegateClaude(budget,3,Duration.ofHours(1),credential());
        wave.ask(goal,budget,Duration.ofMinutes(5),"pergunta","");
        drive(goal,worker(fixture));
        assertTrue(asked.isEmpty());
        assertThrows(IllegalArgumentException.class,()->new ClaudeClient("http://exemplo.com"));
    }

    @Test void resumeRequiresTheOriginalGrantEvenWithinTheSameBudget(){
        String budget=name("b"),first=name("g"),second=name("g"),original=credential(),other=credential();
        wave.delegateClaude(budget,3,Duration.ofHours(1),original);
        wave.delegateClaude(budget,3,Duration.ofHours(1),other);
        wave.ask(first,budget,Duration.ofMinutes(5),"pergunta um","");
        drive(first,worker(original));
        wave.ask(second,budget,Duration.ofMinutes(5),"pergunta dois",first);
        drive(second,worker(other));
        assertEquals(1,asked.size());
        assertEquals(0,goals.tasks(Wave.TENANT,second).getFirst().attempts());
        drive(second,worker(original));
        assertEquals(2,asked.size());
        assertTrue(asked.getLast().contains("s-1"));
    }

    @Test void foreignOrMissingSessionDoesNotStartANewConversation(){
        String budget=name("b"),foreign=name("b"),first=name("g"),a=credential(),b=credential();
        wave.delegateClaude(budget,3,Duration.ofHours(1),a);
        wave.delegateClaude(foreign,3,Duration.ofHours(1),b);
        wave.ask(first,budget,Duration.ofMinutes(5),"pergunta um","");
        drive(first,worker(a));
        for(var previous:List.of(first,name("missing"))){
            var goal=name("g");
            wave.ask(goal,foreign,Duration.ofMinutes(5),"pergunta dois",previous);
            drive(goal,worker(b));
            assertEquals(1,asked.size());
            assertEquals(0,goals.tasks(Wave.TENANT,goal).getFirst().attempts());
        }
        assertEquals(new JdbcAdmissionStore.Budget(3,0,0),new JdbcAdmissionStore(ds).budget(Wave.TENANT,foreign));
    }
}
