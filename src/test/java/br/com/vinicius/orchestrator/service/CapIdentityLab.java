package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.PostgresFixture;
import br.com.vinicius.orchestrator.domain.Contracts;
import br.com.vinicius.orchestrator.domain.Contracts.*;
import br.com.vinicius.orchestrator.domain.ExecutionContracts.*;
import br.com.vinicius.orchestrator.persistence.*;
import java.net.URI;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Contra o broker sintético do CAP. Fica fora do `mvn test` pelo nome; só
 * scripts/cap_identity_lab.py o executa, uma vez por fase do laboratório.
 */
class CapIdentityLab {
    private static final byte[] INPUT="cap-lab".getBytes();
    private final Path files=Path.of(System.getenv("AO_CAP_CLIENT"));
    private final String phase=System.getenv("AO_CAP_PHASE");

    private static String digest(){
        try{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(INPUT));}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private CapIdentity.Settings settings(String subject,String certificate,String key,String task){
        return new CapIdentity.Settings(URI.create("https://broker:8080"),files.resolve("ca.crt"),
            files.resolve(certificate+".crt"),files.resolve(certificate+".tls-key"),files.resolve(key+".pem"),
            "cap-lab-enrollment",subject,"cap-lab-broker",task);
    }
    private CapIdentity.Settings enrolled(){return settings("agent-a","agent-a","agent-a","task-verify");}

    @Test void phase() throws Exception{
        try(var ds=PostgresFixture.open()){
            Migration.apply(ds);
            if(phase.equals("enrolled")){
                run(ds,new CapIdentity(enrolled()),true);
                run(ds,new CapIdentity(settings("rogue","rogue","rogue","task-verify")),false);
                run(ds,new CapIdentity(settings("agent-a","agent-b","agent-a","task-verify")),false);
                run(ds,new CapIdentity(settings("agent-a","agent-a","rogue","task-verify")),false);
                run(ds,new CapIdentity(settings("agent-a","agent-a","agent-a","task-verify-expired")),false);
                run(ds,new CapIdentity(enrolled(),Clock.offset(Clock.systemUTC(),Duration.ofMinutes(-5))),false);
                // Tarefa que não lista identity.verify não comprova identidade.
                run(ds,new CapIdentity(settings("agent-a","agent-a","agent-a","task-read")),false);
                // Identidade válida, mas não é o principal do grant.
                run(ds,new CapIdentity(settings("agent-b","agent-b","agent-b","task-verify-beta")),false);
                refusedWith("HTTP 4",settings("rogue","rogue","rogue","task-verify"));
                assertEquals("agent-b",new CapIdentity(settings("agent-b","agent-b","agent-b","task-verify-beta")).verify());
            }else{
                // disabled ou unavailable
                run(ds,new CapIdentity(enrolled()),false);
                refusedWith(phase.equals("disabled")?"HTTP 4":"indisponível",enrolled());
            }
        }
    }

    /** O log precisa distinguir recusa do CAP de falta de resposta. */
    private static void refusedWith(String reason,CapIdentity.Settings settings){
        var error=assertThrows(IllegalStateException.class,()->new CapIdentity(settings).verify());
        assertTrue(error.getMessage().contains(reason),error.getMessage());
    }
    /** Grant do principal agent-a; confere no banco que a recusa não reserva nem despacha. */
    private void run(javax.sql.DataSource ds,CapIdentity identity,boolean admitted){
        String tenant="t-"+UUID.randomUUID(),budget="b-"+UUID.randomUUID(),id="g";
        var source=new Source("owner/repo","a".repeat(40));
        var goals=new JdbcGoalStore(ds);var lab=new JdbcAdmissionStore(ds);
        lab.createBudget(tenant,budget,1);
        var goal=new Goal(1,id,null,"fixture",List.of(source),Set.of(Contracts.Capability.READ),List.of("digest"),
            "policy",budget,Instant.now().plusSeconds(180));
        goals.submitAdmissionFixture(tenant,goal,new Plan(1,id,1,List.of(new Task(1,"task",source,"r",Set.of(),1,1))),
            Map.of("task",digest()));
        goals.activate(tenant,id,0);goals.admitFixture(tenant,id,"task",goals.tasks(tenant,id).getFirst().version());
        var l=goals.claimFixture(tenant,id,"worker",Duration.ofSeconds(60)).orElseThrow();
        byte[] token=new byte[32];new SecureRandom().nextBytes(token);
        String credential=Base64.getUrlEncoder().withoutPadding().encodeToString(token);
        lab.provisionGrant(new JdbcAdmissionStore.Grant(tenant,UUID.randomUUID(),"agent-a",source,"r","policy",budget,
            Instant.now().plusSeconds(120)),credential);
        var capability=br.com.vinicius.orchestrator.domain.ExecutionContracts.Capability.FIXTURE_HASH;
        var request=new Request(1,UUID.randomUUID(),id,"task",l.attemptId(),l.worker(),l.fence(),l.version(),source,"r",
            capability,capability.tool(),l.expires().minusSeconds(2),1,1,4096,digest());
        var executor=new LocalHashExecutor(new JdbcAdmissionStore(ds,identity));
        if(admitted){
            executor.reserve(credential,request);
            assertEquals(Status.COMPLETED,executor.start(credential,request,INPUT).status());
            assertEquals(new JdbcAdmissionStore.Budget(1,0,1),lab.budget(tenant,budget));
        }else{
            assertThrows(JdbcAdmissionStore.Denied.class,()->executor.reserve(credential,request));
            assertEquals(new JdbcAdmissionStore.Budget(1,0,0),lab.budget(tenant,budget));
        }
    }
}
