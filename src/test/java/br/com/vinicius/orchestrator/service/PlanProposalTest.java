package br.com.vinicius.orchestrator.service;

import br.com.vinicius.orchestrator.domain.Contracts.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlanProposalTest {
    private final Goal goal=new Goal(1,"g",null,"fixture",List.of(new Source("fixture/repo","a".repeat(40))),
        Set.of(Capability.READ),List.of("digest"),"policy","budget",Instant.now().plusSeconds(60));
    private static final String OK="{\"tasks\":[{\"id\":\"a\",\"dependencies\":[]},{\"id\":\"b\",\"dependencies\":[\"a\"]}]}";

    @Test void validProposalTakesAuthorityFieldsFromTheCaller(){
        var plan=PlanProposal.parse(OK,goal,"r",2);
        assertEquals(2,plan.tasks().size());
        assertTrue(plan.tasks().stream().allMatch(t->t.resourceId().equals("r")&&t.maxAttempts()==1));
    }
    @Test void invalidTruncatedWidenedOrUnaffordableProposalsAreRefused(){
        for(var bad:List.of("",OK.substring(0,30),OK+"{}","{\"tasks\":[]}",
                "{\"tasks\":[{\"id\":\"a\",\"dependencies\":[],\"resource\":\"other\"}]}",
                "{\"tasks\":[{\"id\":\"a\",\"id\":\"b\",\"dependencies\":[]}]}",
                "{\"tasks\":[{\"id\":\"a\",\"dependencies\":[\"a\"]}]}",
                "{\"tasks\":[{\"id\":\"a\",\"dependencies\":[\"missing\"]}]}"))
            assertThrows(IllegalArgumentException.class,()->PlanProposal.parse(bad,goal,"r",2),bad);
        assertThrows(IllegalArgumentException.class,()->PlanProposal.parse(OK,goal,"r",1));
    }
}
