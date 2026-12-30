package br.com.vinicius.orchestrator.domain;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.time.Instant;
import tools.jackson.databind.ObjectMapper;
import static br.com.vinicius.orchestrator.domain.Contracts.*;
import static br.com.vinicius.orchestrator.domain.TaskLifecycle.*;
import static org.junit.jupiter.api.Assertions.*;

class TaskLifecycleTest {
    @Test void onlyPendingTasksAcceptAChangedPrerequisite() {
        for(var state:TaskState.values()){
            assertThrows(IllegalStateException.class,()->next(state,Event.REPLAN,Proof.NONE));
            if(state==TaskState.PLANNED||state==TaskState.READY)
                assertEquals(TaskState.PLANNED,next(state,Event.REPLAN,Proof.PLAN_REVISION));
            else assertThrows(IllegalStateException.class,()->next(state,Event.REPLAN,Proof.PLAN_REVISION));
        }
    }
    @Test void taskRequiresProofAtEveryBoundary() {
        var s=next(TaskState.PLANNED,Event.DEPENDENCIES_SATISFIED,Proof.DEPENDENCIES);
        assertThrows(IllegalStateException.class,()->next(s,Event.CLAIM,Proof.LEASE));
        assertThrows(IllegalStateException.class,()->next(s,Event.ADMIT,Proof.NONE));
        var admitted=next(s,Event.ADMIT,Proof.ADMISSION);
        var running=next(admitted,Event.CLAIM,Proof.LEASE);
        var verifying=next(running,Event.RESULT,Proof.RESULT_REFERENCE);
        assertThrows(IllegalStateException.class,()->next(verifying,Event.QUALIFY,Proof.NONE));
        var qualified=next(verifying,Event.QUALIFY,Proof.QUALIFIED_EVIDENCE);
        assertEquals(TaskState.COMPLETED,next(qualified,Event.INTEGRATED,Proof.SETTLEMENT));
        assertThrows(IllegalStateException.class,()->next(TaskState.COMPLETED,Event.REQUEST_CANCEL,Proof.NONE));
    }
    @Test void ambiguityNeverBecomesRetryWithoutProof() {
        var s=next(TaskState.RUNNING,Event.UNCERTAIN,Proof.NONE);
        assertThrows(IllegalStateException.class,()->next(s,Event.RECONCILED_ABSENT,Proof.NONE));
        assertEquals(TaskState.READY,next(s,Event.RECONCILED_ABSENT,Proof.ABSENCE));
        var c=next(TaskState.RUNNING,Event.REQUEST_CANCEL,Proof.NONE);
        assertThrows(IllegalStateException.class,()->next(c,Event.CONFIRM_CANCEL,Proof.NONE));
        assertEquals(TaskState.CANCELLED,next(c,Event.CONFIRM_CANCEL,Proof.SETTLEMENT));
    }
    @Test void allVersionedRecordsRoundTrip() throws Exception {
        var mapper=new ObjectMapper();
        var src=new Source("example/service","a".repeat(40));
        var t=new Task(1,"t",src,"resource",Set.of(),5,2);
        for(var v:List.of(t,new Plan(1,"g",1,List.of(t)),
            new Attempt(1,UUID.randomUUID(),"g","t","worker",1,0,AttemptState.RUNNING,Instant.EPOCH),
            new Evidence(1,UUID.randomUUID(),"t",src,"b".repeat(64),"verifier",false),
            new JournalEvent(1,UUID.randomUUID(),"g",1,GoalState.PLANNED,GoalState.ACTIVE,Instant.EPOCH))) {
            var json=mapper.writeValueAsString(v);
            assertEquals(v,mapper.readValue(json,v.getClass()));
            assertThrows(Exception.class,()->mapper.readValue(json.replace("\"schemaVersion\":1","\"schemaVersion\":99"),v.getClass()));
        }
    }
}
