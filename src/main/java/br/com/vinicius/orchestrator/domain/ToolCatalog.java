package br.com.vinicius.orchestrator.domain;

import java.util.*;

/** AO-31: ferramentas admitidas por nome e versão exata, revalidadas a cada chamada. Não concede grant. */
public final class ToolCatalog {
    public enum Refusal { UNKNOWN, CHANGED, REVOKED }
    private final Map<String,String> admitted=new HashMap<>();
    private final Set<String> revoked=new HashSet<>();

    public synchronized void admit(String name,String schemaDigest){
        Contracts.id(name);
        if(!schemaDigest.matches("[0-9a-f]{64}")||revoked.contains(name)||admitted.putIfAbsent(name,schemaDigest)!=null)
            throw new IllegalArgumentException("admissão inválida");
    }
    /** Definitivo: uma ferramenta revogada não volta pelo mesmo nome. */
    public synchronized void revoke(String name){revoked.add(Contracts.id(name));}
    public synchronized Optional<Refusal> check(String name,String offeredDigest){
        if(revoked.contains(name))return Optional.of(Refusal.REVOKED);
        var digest=admitted.get(name);
        if(digest==null)return Optional.of(Refusal.UNKNOWN);
        return digest.equals(offeredDigest)?Optional.empty():Optional.of(Refusal.CHANGED);
    }
}
