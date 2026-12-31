package br.com.vinicius.orchestrator.domain;

import br.com.vinicius.orchestrator.domain.EconomicRouter.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static br.com.vinicius.orchestrator.domain.EconomicRouter.History.NONE;
import static org.junit.jupiter.api.Assertions.*;

class EconomicRouterTest {
    private static Candidate candidate(String id,Tier tier,long worst,History history){
        return new Candidate(id,tier,"t",2,true,worst,history);
    }
    private static Task task(long units,Set<String> failed,boolean premium){
        return new Task(1,Set.of("t"),units,failed,2,premium);
    }
    private static final List<Candidate> LADDER=List.of(candidate("remote",Tier.REMOTE,5,NONE),
        candidate("script",Tier.DETERMINISTIC,1,NONE),candidate("premium",Tier.PREMIUM,9,NONE));

    @Test void cheapestTierWinsAndPremiumIsNotDefault(){
        var decision=EconomicRouter.route(task(100,Set.of(),false),LADDER);
        assertEquals(Optional.of("script"),decision.chosen());
        assertEquals(Rejection.PREMIUM_NOT_ALLOWED,decision.rejected().get("premium"));
    }
    @Test void escalatesOnceAfterFailureAndThenStops(){
        assertEquals(Optional.of("remote"),EconomicRouter.route(task(100,Set.of("script"),true),LADDER).chosen());
        assertEquals(Optional.empty(),EconomicRouter.route(task(100,Set.of("script","remote"),true),LADDER).chosen());
    }
    @Test void nothingDeniedIsEverChosen(){
        var candidates=List.of(new Candidate("no-grant",Tier.DETERMINISTIC,"other",9,true,0,NONE),
            new Candidate("down",Tier.DETERMINISTIC,"t",9,false,0,NONE),
            new Candidate("weak",Tier.DETERMINISTIC,"t",0,true,0,NONE),
            candidate("costly",Tier.LOCAL,11,NONE));
        var decision=EconomicRouter.route(task(10,Set.of(),true),candidates);
        assertEquals(Optional.empty(),decision.chosen());
        assertEquals(Map.of("no-grant",Rejection.TOOL_NOT_GRANTED,"down",Rejection.UNAVAILABLE,
            "weak",Rejection.QUALITY,"costly",Rejection.BUDGET),decision.rejected());
    }
    @Test void costPerSuccessDecidesWithinATier(){
        var candidates=List.of(candidate("a",Tier.REMOTE,10,new History(1,4,0,12)),
            candidate("b",Tier.REMOTE,10,new History(4,4,0,12)));
        assertEquals(Optional.of("b"),EconomicRouter.route(task(100,Set.of(),false),candidates).chosen());
    }
    @Test void missingUsageIsNeverTreatedAsCheap(){
        var candidates=List.of(candidate("unmeasured",Tier.REMOTE,10,new History(5,4,1,0)),
            candidate("measured",Tier.REMOTE,10,new History(2,2,0,8)));
        assertEquals(Optional.of("measured"),EconomicRouter.route(task(100,Set.of(),false),candidates).chosen());
    }
    @Test void orderOfCandidatesDoesNotChangeTheDecision(){
        var reversed=new ArrayList<>(LADDER);Collections.reverse(reversed);
        assertEquals(EconomicRouter.route(task(100,Set.of(),false),LADDER),
            EconomicRouter.route(task(100,Set.of(),false),reversed));
    }
    @Test void rejectsInvalidInput(){
        assertThrows(IllegalArgumentException.class,()->new History(2,1,0,0));
        assertThrows(IllegalArgumentException.class,
            ()->EconomicRouter.route(task(1,Set.of(),false),List.of(LADDER.getFirst(),LADDER.getFirst())));
    }
}
