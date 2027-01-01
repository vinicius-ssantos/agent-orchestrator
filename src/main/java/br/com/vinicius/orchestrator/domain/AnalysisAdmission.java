package br.com.vinicius.orchestrator.domain;

import java.time.Instant;
import java.util.*;

/**
 * AO-29: porta de entrada de investigações somente leitura vindas do KE. Barra recursão, repetição,
 * profundidade, prazo e orçamento. Não executa análise. A memória de repetição vale por processo.
 */
public final class AnalysisAdmission {
    public static final int MAX_DEPTH=2;
    private static final int MAX_REMEMBERED=10_000;
    public enum Refusal { RECURSION, DEPTH, DUPLICATE, EXPIRED, BUDGET, WRITE, CAPACITY }
    /** chain lista quem já participou, do primeiro ao último chamador. */
    public record Request(UUID requestId,List<String> chain,Contracts.Source source,Set<Contracts.Capability> capabilities,
                          Instant deadline,long units){
        public Request{
            Objects.requireNonNull(requestId);Objects.requireNonNull(source);Objects.requireNonNull(deadline);
            chain=List.copyOf(chain);capabilities=Set.copyOf(capabilities);chain.forEach(Contracts::id);
        }
    }
    private final Set<UUID> seen=new HashSet<>();
    public synchronized Optional<Refusal> admit(Request r,Instant now,long remainingUnits){
        if(!r.capabilities().equals(Set.of(Contracts.Capability.READ)))return Optional.of(Refusal.WRITE);
        if(r.chain().contains("ao"))return Optional.of(Refusal.RECURSION);
        if(r.chain().size()>MAX_DEPTH)return Optional.of(Refusal.DEPTH);
        if(!now.isBefore(r.deadline()))return Optional.of(Refusal.EXPIRED);
        if(r.units()<1||r.units()>remainingUnits)return Optional.of(Refusal.BUDGET);
        if(seen.contains(r.requestId()))return Optional.of(Refusal.DUPLICATE);
        if(seen.size()>=MAX_REMEMBERED)return Optional.of(Refusal.CAPACITY);
        seen.add(r.requestId());
        return Optional.empty();
    }
}
