package br.com.vinicius.orchestrator.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import static br.com.vinicius.orchestrator.domain.Contracts.*;
import static br.com.vinicius.orchestrator.domain.GoalLifecycle.*;
import static org.junit.jupiter.api.Assertions.*;

class ContractTest {
    static final Instant NOW=Instant.parse("2027-01-01T00:00:00Z");
    static final Source SOURCE=new Source("example/service","a".repeat(40));
    static Goal goal(int schema) {
        return new Goal(schema,"g1",null,"Corrigir bug",List.of(SOURCE),Set.of(Capability.READ),List.of("teste"),"p1","b1",NOW);
    }
    @Test void roundTripVersionedGoal() throws Exception {
        ObjectMapper mapper=new ObjectMapper();
        var json=mapper.writeValueAsString(goal(1));
        assertEquals(goal(1),mapper.readValue(json,Goal.class));
        assertThrows(Exception.class,()->mapper.readValue(json.replace("\"schemaVersion\":1","\"schemaVersion\":2"),Goal.class));
    }
    @Test void strictDomainInputs() {
        assertThrows(IllegalArgumentException.class,()->goal(2));
        assertThrows(IllegalArgumentException.class,()->new Source("../bad","a".repeat(40)));
        assertThrows(IllegalArgumentException.class,()->new Source("example/service","main"));
        assertThrows(IllegalArgumentException.class,()->new Task(1,"t",SOURCE,"r",Set.of("t"),0,1));
        assertThrows(IllegalArgumentException.class,()->new Evidence(1,UUID.randomUUID(),"t",SOURCE,"x","v",true));
    }
    @Test void pauseResumeCancelAndReplay() {
        var a=new Aggregate("g1");
        var c=new Command(UUID.randomUUID(),0,Action.ACTIVATE);
        assertEquals(a.apply(c,Verification.NONE,NOW),a.apply(c,Verification.NONE,NOW.plusSeconds(1)));
        assertEquals(1,a.journal().size());
        assertThrows(IllegalStateException.class,()->a.apply(new Command(c.eventId(),1,Action.PAUSE),Verification.NONE,NOW));
        a.apply(new Command(UUID.randomUUID(),1,Action.PAUSE),Verification.NONE,NOW);
        a.apply(new Command(UUID.randomUUID(),2,Action.RESUME),Verification.NONE,NOW);
        a.apply(new Command(UUID.randomUUID(),3,Action.REQUEST_CANCEL),Verification.NONE,NOW);
        assertThrows(IllegalStateException.class,()->a.apply(new Command(UUID.randomUUID(),4,Action.CONFIRM_CANCEL),Verification.NONE,NOW));
        a.apply(new Command(UUID.randomUUID(),4,Action.CONFIRM_CANCEL),Verification.NO_ACTIVE_ATTEMPTS,NOW);
        assertEquals(GoalState.CANCELLED,a.snapshot().state());
        assertThrows(IllegalStateException.class,()->a.apply(new Command(UUID.randomUUID(),5,Action.RESUME),Verification.NONE,NOW));
    }
    @Test void completionRequiresTrustedVerificationAndCas() {
        var a=new Aggregate("g1");
        a.apply(new Command(UUID.randomUUID(),0,Action.ACTIVATE),Verification.NONE,NOW);
        assertThrows(IllegalStateException.class,()->a.apply(new Command(UUID.randomUUID(),0,Action.PAUSE),Verification.NONE,NOW));
        assertThrows(IllegalStateException.class,()->a.apply(new Command(UUID.randomUUID(),1,Action.COMPLETE),Verification.NONE,NOW));
        a.apply(new Command(UUID.randomUUID(),1,Action.COMPLETE),Verification.ALL_TASKS_QUALIFIED,NOW);
        assertEquals(GoalState.COMPLETED,a.snapshot().state());
    }
    @Test void contractsAreDefensivelyCopied() {
        var tasks=new ArrayList<>(List.of(new Task(1,"t",SOURCE,"r",Set.of(),1,1)));
        var p=new Plan(1,"g1",1,tasks);
        tasks.clear();
        assertEquals(1,p.tasks().size());
        assertThrows(UnsupportedOperationException.class,()->p.tasks().clear());
    }
}
