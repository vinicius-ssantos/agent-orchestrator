package br.com.vinicius.orchestrator.domain;

import br.com.vinicius.orchestrator.domain.Contracts.Capability;
import br.com.vinicius.orchestrator.domain.Contracts.Source;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GovernanceRulesTest {
    private static final String SHA="a".repeat(40);
    private static final Source SOURCE=new Source("fixture/repo",SHA);

    @Test void reviewNeedsEvidenceAndSegregationAndStopsCorrecting(){
        var r=ReviewPolicy.Risk.HIGH;
        assertEquals(ReviewPolicy.Reason.SAME_AUTHOR,ReviewPolicy.decide(r,"a","a",true,0,0).reason());
        assertEquals(ReviewPolicy.Next.ACCEPT,ReviewPolicy.decide(r,"a","b",true,0,0).next());
        assertEquals(ReviewPolicy.Reason.TESTS_MISSING,ReviewPolicy.decide(r,"a","b",false,0,0).reason());
        assertEquals(ReviewPolicy.Next.CORRECT,ReviewPolicy.decide(r,"a","b",true,1,1).next());
        assertEquals(ReviewPolicy.Next.BLOCK,ReviewPolicy.decide(r,"a","b",true,1,ReviewPolicy.MAX_CORRECTIONS).next());
    }
    @Test void localModelNeedsExactDigestQualificationAndMemory(){
        var model=new LocalPreflight.Model("b".repeat(64),100,50,2);
        assertTrue(LocalPreflight.check(model,new LocalPreflight.Host("b".repeat(64),100,50),2).isEmpty());
        assertEquals(EnumSet.allOf(LocalPreflight.Refusal.class),
            LocalPreflight.check(model,new LocalPreflight.Host("c".repeat(64),99,49),3));
    }
    @Test void toolsAreRevalidatedAndRevocationIsFinal(){
        var catalog=new ToolCatalog();catalog.admit("git.read","b".repeat(64));
        assertTrue(catalog.check("git.read","b".repeat(64)).isEmpty());
        assertEquals(ToolCatalog.Refusal.CHANGED,catalog.check("git.read","c".repeat(64)).orElseThrow());
        assertEquals(ToolCatalog.Refusal.UNKNOWN,catalog.check("git.write","b".repeat(64)).orElseThrow());
        catalog.revoke("git.read");
        assertEquals(ToolCatalog.Refusal.REVOKED,catalog.check("git.read","b".repeat(64)).orElseThrow());
        assertThrows(IllegalArgumentException.class,()->catalog.admit("git.read","b".repeat(64)));
    }
    @Test void analysisRefusesRecursionReplayAndWrites(){
        var door=new AnalysisAdmission();var now=Instant.now();var id=UUID.randomUUID();
        var ok=new AnalysisAdmission.Request(id,List.of("ke"),SOURCE,Set.of(Capability.READ),now.plusSeconds(60),1);
        assertEquals(Optional.empty(),door.admit(ok,now,1));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.DUPLICATE),door.admit(ok,now,1));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.RECURSION),door.admit(request(List.of("ke","ao","ke"),now,Capability.READ),now,1));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.DEPTH),door.admit(request(List.of("x","y","ke"),now,Capability.READ),now,1));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.WRITE),door.admit(request(List.of("ke"),now,Capability.EDIT_WORKSPACE),now,1));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.BUDGET),door.admit(request(List.of("ke"),now,Capability.READ),now,0));
        assertEquals(Optional.of(AnalysisAdmission.Refusal.EXPIRED),door.admit(request(List.of("ke"),now,Capability.READ),now.plusSeconds(61),1));
    }
    private static AnalysisAdmission.Request request(List<String> chain,Instant now,Capability capability){
        return new AnalysisAdmission.Request(UUID.randomUUID(),chain,SOURCE,Set.of(capability),now.plusSeconds(60),1);
    }
    @Test void experienceIsInvalidatedByDriftOrRevocationAndStaysSo(){
        var e=new Experience("t",SOURCE,List.of("b".repeat(64)),List.of("suite"),Experience.State.CANDIDATE);
        assertSame(e,e.revalidate(SHA,false));
        assertEquals(Experience.State.INVALIDATED,e.revalidate("c".repeat(40),false).state());
        assertEquals(Experience.State.INVALIDATED,e.revalidate(SHA,true).revalidate(SHA,false).state());
        assertThrows(IllegalArgumentException.class,()->new Experience("t",SOURCE,List.of(),List.of("suite"),Experience.State.CANDIDATE));
    }
    @Test void integrationBlocksDriftStaleChecksAndMissingAuthority(){
        var green=new Integration.Check("java",SHA,true);
        assertTrue(Integration.blockers(new Integration.Request(SHA,SHA,true,Set.of("java"),List.of(green),true,true)).isEmpty());
        var old=new Integration.Check("java","d".repeat(40),true);
        assertEquals(Set.of(Integration.Blocker.HEAD_DRIFT,Integration.Blocker.CHECKS_MISSING,Integration.Blocker.AUTHORITY_DENIED),
            Integration.blockers(new Integration.Request(SHA,"e".repeat(40),true,Set.of("java"),List.of(old),true,false)));
        assertEquals(Set.of(Integration.Blocker.CHECKS_FAILED),Integration.blockers(new Integration.Request(SHA,SHA,true,Set.of("java"),
            List.of(green,new Integration.Check("java",SHA,false)),true,true)));
    }
}
