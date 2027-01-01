package br.com.vinicius.orchestrator.domain;

import java.util.*;

/**
 * AO-30: experiência candidata de uma tarefa, feita de referências verificáveis. Não guarda texto livre
 * nem raciocínio privado. A promoção é do KE; o AO só propõe e invalida.
 */
public record Experience(String taskId,Contracts.Source source,List<String> artifactDigests,List<String> testRefs,State state){
    public enum State { CANDIDATE, INVALIDATED }
    public Experience{
        Contracts.id(taskId);Objects.requireNonNull(source);Objects.requireNonNull(state);
        artifactDigests=List.copyOf(artifactDigests);testRefs=List.copyOf(testRefs);
        if(artifactDigests.isEmpty()||testRefs.isEmpty()||artifactDigests.size()>64||testRefs.size()>64
                ||artifactDigests.stream().anyMatch(d->!d.matches("[0-9a-f]{64}")))
            throw new IllegalArgumentException("experiência sem evidência");
        testRefs.forEach(Contracts::id);
    }
    /** Fonte mudou ou acesso revogado: não volta a valer. */
    public Experience revalidate(String currentSha,boolean accessRevoked){
        boolean stale=accessRevoked||!source.commitSha().equals(currentSha);
        return stale?new Experience(taskId,source,artifactDigests,testRefs,State.INVALIDATED):this;
    }
}
