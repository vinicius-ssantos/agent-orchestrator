package br.com.vinicius.orchestrator.domain;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static br.com.vinicius.orchestrator.domain.Contracts.*;
import static org.junit.jupiter.api.Assertions.*;
class DagTest {
    static final Source SOURCE=new Source("example/service","a".repeat(40));
    static final Goal G=new Goal(1,"goal",null,"objetivo",List.of(SOURCE),Set.of(Capability.READ),List.of("fixture"),"policy","budget",Instant.parse("2027-01-01T00:00:00Z"));
    static Task t(String id,String... deps){return new Task(1,id,SOURCE,id,Set.of(deps),1,2);}
    @Test void orderAndCriticalPath(){
        var a=Dag.validate(G,new Plan(1,"goal",1,List.of(t("d","b","c"),t("c","a"),t("a"),t("b","a"))));
        assertEquals(List.of("a","b","c","d"),a.order());
        assertEquals(3,a.criticalPathTasks());
        assertEquals(a,Dag.validate(G,new Plan(1,"goal",1,List.of(t("b","a"),t("d","c","b"),t("a"),t("c","a")))));
    }
    @Test void rejectsCycleMissingScopeAndGoal(){
        assertThrows(IllegalArgumentException.class,()->Dag.validate(G,new Plan(1,"goal",1,List.of(t("a","b"),t("b","a")))));
        assertThrows(IllegalArgumentException.class,()->Dag.validate(G,new Plan(1,"goal",1,List.of(t("a","missing")))));
        assertThrows(IllegalArgumentException.class,()->Dag.validate(G,new Plan(1,"different",1,List.of(t("a")))));
        var other=new Task(1,"x",new Source("other/service","b".repeat(40)),"r",Set.of(),1,1);
        assertThrows(IllegalArgumentException.class,()->Dag.validate(G,new Plan(1,"goal",1,List.of(other))));
    }
}
