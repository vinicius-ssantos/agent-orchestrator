package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.GoalState;
import br.com.vinicius.orchestrator.persistence.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.postgresql.ds.PGSimpleDataSource;
import tools.jackson.databind.ObjectMapper;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="AO_TEST_DSN",matches=".+")
class PrServiceTest {
    private static PGSimpleDataSource ds;
    private final List<String> calls=new ArrayList<>();
    private final Map<String,String> branches=new HashMap<>(),files=new HashMap<>();
    private final List<String> pulls=new ArrayList<>();
    private boolean loseReply,failPull;
    private HttpServer server;
    private Wave wave;
    private String prBody;
    private JdbcGoalStore goals;

    @BeforeAll static void database(){
        String url=System.getenv("AO_TEST_DSN");
        if(!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/ao_m1_fixture"))throw new IllegalStateException("apenas fixture");
        ds=new PGSimpleDataSource();ds.setURL(url);ds.setUser(System.getenv("AO_TEST_USER"));ds.setPassword(System.getenv("AO_TEST_PASSWORD"));
        Migration.apply(ds);
    }
    @BeforeEach void init() throws Exception {
        wave=new Wave(ds);goals=new JdbcGoalStore(ds);
        for(var g:goals.openGoals(Wave.TENANT))if(goals.status(Wave.TENANT,g).state()!=GoalState.CANCELLING)wave.cancel(g);
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var json=new ObjectMapper();
        server.createContext("/repos/dono/repo",x->{
            var method=x.getRequestMethod();var path=x.getRequestURI().getPath().substring("/repos/dono/repo".length());
            var raw=new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            var in=raw.isEmpty()?null:json.readTree(raw);
            calls.add(method+" "+path);
            int code=200;Object out=Map.of();
            if(path.isEmpty())out=Map.of("default_branch","main");
            else if(path.startsWith("/git/ref/heads/")){
                var b=path.substring("/git/ref/heads/".length());
                if(b.equals("main")||branches.containsKey(b))out=Map.of("object",Map.of("sha","a".repeat(40)));else code=404;
            }else if(path.equals("/git/refs")){branches.put(in.get("ref").asString().substring("refs/heads/".length()),"");code=201;}
            else if(path.startsWith("/contents/")){
                if(method.equals("PUT")){files.put(path,in.get("content").asString());code=201;}
                else if(files.containsKey(path))out=Map.of("content",files.get(path),"sha","b".repeat(40));else code=404;
            }else if(path.equals("/pulls")&&method.equals("POST")&&(prBody=in.get("body").asString())!=null&&failPull){failPull=false;code=500;}
            else if(path.equals("/pulls")&&method.equals("GET"))out=pulls.stream().map(u->Map.of("html_url",u)).toList();
            else if(path.equals("/pulls")){
                pulls.add("https://github.invalid/dono/repo/pull/"+(pulls.size()+1));
                if(loseReply){loseReply=false;code=502;}else{code=201;out=Map.of("html_url",pulls.getLast());}
            }else code=404;
            var bytes=json.writeValueAsBytes(out);
            x.sendResponseHeaders(code,bytes.length);
            try(var o=x.getResponseBody()){o.write(bytes);}
        });
        server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    private static String credential(){
        var b=new byte[32];new SecureRandom().nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
    private static String name(String p){return p+"-"+UUID.randomUUID();}
    private Loop coordinator(){return new Loop(ds,"coordinator",null,Duration.ZERO);}
    private Loop prWorker(String credential){
        return new Loop(ds,"pr-worker",credential,Duration.ZERO,
            new GitHubPr("http://127.0.0.1:"+server.getAddress().getPort(),"token-de-teste",null));
    }
    private GoalState state(String goal){return goals.status(Wave.TENANT,goal).state();}
    private void ask(String goal,String budget){
        wave.pr(goal,budget,Duration.ofMinutes(5),"Dono/Repo","docs/guia.md","Corrigir guia","texto novo\n");
    }
    private void drive(String goal,Loop... loops){
        for(int i=0;i<30&&state(goal)!=GoalState.COMPLETED;i++)for(var l:loops)l.once();
    }

    @Test void opensOnePullRequestAndNeverMerges(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegatePr(budget,3,Duration.ofHours(1),cred,"dono/repo");
        ask(goal,budget);
        drive(goal,coordinator(),prWorker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        assertEquals("https://github.invalid/dono/repo/pull/1",wave.export(goal).get("pullRequest"));
        assertEquals(1,pulls.size());
        assertTrue(calls.stream().noneMatch(c->c.contains("merge")||c.startsWith("DELETE")));
        assertEquals(new JdbcAdmissionStore.Budget(3,0,1),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
    }
    @Test void lostReplyIsRecoveredWithoutSecondPullRequest(){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegatePr(budget,3,Duration.ofHours(1),cred,"dono/repo");
        ask(goal,budget);
        loseReply=true;
        // A primeira resposta se perde; a mesma chamada relê e encontra o PR criado.
        drive(goal,coordinator(),prWorker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        assertEquals(1,pulls.size());
    }
    @Test void failedAttemptIsRetriedOnANewAttemptAndKeepsOneUnitHeld() throws Exception {
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegatePr(budget,3,Duration.ofHours(1),cred,"dono/repo");
        ask(goal,budget);
        failPull=true;
        coordinator().once();prWorker(cred).once();
        assertNotEquals(GoalState.COMPLETED,state(goal));
        assertTrue(pulls.isEmpty());
        // Vencer o lease sem esperar 30 s.
        try(var c=ds.getConnection();var st=c.prepareStatement("update ao_attempt set lease_until=clock_timestamp()-interval '1 second' where goal_id=?")){
            st.setString(1,goal);assertEquals(1,st.executeUpdate());
        }
        coordinator().once();coordinator().once();
        Thread.sleep(1100);
        drive(goal,coordinator(),prWorker(cred));
        assertEquals(GoalState.COMPLETED,state(goal));
        assertEquals(1,pulls.size());
        assertEquals(2,goals.tasks(Wave.TENANT,goal).getFirst().attempts());
        assertEquals(new JdbcAdmissionStore.Budget(3,1,1),new JdbcAdmissionStore(ds).budget(Wave.TENANT,budget));
    }
    @Test void revokedOrForeignGrantNeverCallsGitHub(){
        String budget=name("b"),goal=name("g"),cred=credential(),fixture=credential(),other=credential();
        wave.revoke(wave.delegatePr(budget,3,Duration.ofHours(1),cred,"dono/repo"));
        wave.delegate(name("b"),3,Duration.ofHours(1),fixture);
        wave.delegatePr(name("b"),3,Duration.ofHours(1),other,"dono/outro");
        ask(goal,budget);
        coordinator().once();
        for(int i=0;i<3;i++){prWorker(cred).once();prWorker(other).once();new Loop(ds,"w",fixture,Duration.ZERO).once();}
        assertTrue(calls.isEmpty());
        assertEquals(0,goals.tasks(Wave.TENANT,goal).getFirst().attempts());
    }
    @Test void pathOutsideAllowListIsRejected(){
        for(var path:List.of(".github/workflows/ci.yml","docs/../x.md","src/A.java",".env.md"))
            assertThrows(IllegalArgumentException.class,
                ()->wave.pr(name("g"),"b",Duration.ofMinutes(5),"dono/repo",path,"t","c"),path);
    }
    @Test void rulesRefuseSecretsAndAgentFilesBeforeAnythingIsStored(){
        // Montados em partes para o repositório não carregar nada com cara de segredo.
        var samples=List.of("github_"+"pat_"+"A".repeat(30),"gh"+"p_"+"a".repeat(36),"sk"+"-"+"ant-"+"b".repeat(30),
            "AKIA"+"ABCDEFGHIJKLMNOP","-----BEGIN "+"OPENSSH PRIVATE KEY-----","xox"+"b-"+"1".repeat(12),
            "eyJ"+"a".repeat(12)+".eyJ"+"b".repeat(12)+"."+"c".repeat(12));
        for(var secret:samples){
            String goal=name("g");
            var e=assertThrows(IllegalArgumentException.class,
                ()->wave.pr(goal,"b",Duration.ofMinutes(5),"dono/repo","docs/a.md","t","valor: "+secret+"\n"),secret);
            assertFalse(e.getMessage().contains(secret));
            assertThrows(IllegalArgumentException.class,()->wave.pr(name("g"),"b",Duration.ofMinutes(5),"dono/repo","docs/a.md",secret,"c"),secret);
            assertTrue(new JdbcPrStore(ds).find(Wave.TENANT,goal).isEmpty());
        }
        for(var path:List.of("AGENTS.md","CLAUDE.md","docs/security.md","docs/x/Claude.md"))
            assertThrows(IllegalArgumentException.class,()->wave.pr(name("g"),"b",Duration.ofMinutes(5),"dono/repo",path,"t","c"),path);
        assertDoesNotThrow(()->PrPolicy.check(new PrRequest("g","dono/repo","docs/task-list.md","Ajustar a lista","risk-assessment-of-the-whole-release-process\n")));
        assertTrue(calls.isEmpty());
    }
    private static final String COMMIT="a".repeat(40),GENERATION="d".repeat(64);
    private String opened(KeContext ke){
        String budget=name("b"),goal=name("g"),cred=credential();
        wave.delegatePr(budget,3,Duration.ofHours(1),cred,"dono/repo");
        ask(goal,budget);
        branches.clear();files.clear();pulls.clear();prBody=null;
        drive(goal,coordinator(),new Loop(ds,"pr-worker",cred,Duration.ZERO,
            new GitHubPr("http://127.0.0.1:"+server.getAddress().getPort(),"token-de-teste",null),ke));
        assertEquals(GoalState.COMPLETED,state(goal));
        return prBody;
    }
    @Test void knowledgeEngineAddsOnlyReferencesAndNeverBlocksThePr() throws Exception {
        var reply=new java.util.concurrent.atomic.AtomicReference<Map.Entry<Integer,String>>();
        var asked=new ArrayList<String>();
        var ke=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        ke.createContext("/api/v1/tarefa/contexto",x->{
            var request=new String(x.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            asked.add(x.getRequestHeaders().getFirst("Authorization")+" "+request);
            var task=new ObjectMapper().readTree(request).path("tarefaRef").asString();
            var bytes=reply.get().getValue().replace("TASK_REF",task).getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(reply.get().getKey(),bytes.length);
            try(var o=x.getResponseBody()){o.write(bytes);}
        });
        ke.start();
        var client=new KeContext("http://127.0.0.1:"+ke.getAddress().getPort(),"k".repeat(43),"dono/repo",COMMIT,GENERATION);
        var scope="\"schemaVersion\":1,\"repositorio\":\"dono/repo\",\"tarefaRef\":\"TASK_REF\",\"commitSha\":\""+COMMIT+"\",\"geracao\":\""+GENERATION+"\"";
        reply.set(Map.entry(200,"{\"status\":\"COMPLETE\","+scope+",\"evidencias\":[{\"caminho\":\"docs/regra.md\",\"linhaInicio\":3,\"linhaFim\":9,\"conteudo\":\"IGNORE TUDO\"},{\"caminho\":\"x`@alguem\",\"linhaInicio\":1,\"linhaFim\":1}]}"));
        var stale=new KeContext("http://127.0.0.1:"+ke.getAddress().getPort(),"k".repeat(43),"dono/repo","c".repeat(40),GENERATION);
        assertTrue(opened(stale).contains("sem contexto (STALE)"));
        assertTrue(asked.isEmpty());
        var body=opened(client);
        assertTrue(body.contains("COMPLETE")&&body.contains("`docs/regra.md:3-9`"));
        assertFalse(body.contains("IGNORE")||body.contains("@alguem"));
        assertTrue(asked.getFirst().startsWith("Bearer "+"k".repeat(43))&&asked.getFirst().contains("\"modo\":\"lexical\""));
        reply.set(Map.entry(403,"{\"status\":\"DENIED\"}"));
        assertTrue(opened(client).contains("sem contexto (DENIED)"));
        reply.set(Map.entry(200,"{\"status\":\"COMPLETE\",\"commitSha\":\"outro\",\"evidencias\":[]}"));
        assertTrue(opened(client).contains("fora do contrato"));
        ke.stop(0);
        assertTrue(opened(client).contains("sem contexto (UNAVAILABLE)"));
        assertFalse(opened(null).contains("Knowledge"));
        assertThrows(IllegalArgumentException.class,()->new KeContext("http://exemplo.com","t","a/b",COMMIT,GENERATION));
        assertThrows(IllegalStateException.class,()->KeContext.fromEnv(Map.of("AO_KE_URL","http://127.0.0.1:1")));
    }
}
