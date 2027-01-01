package br.com.vinicius.orchestrator.domain;

import java.util.Optional;

/** AO-31: ferramentas admitidas por nome e versão exata, revalidadas a cada chamada. Não concede grant. */
public final class ToolCatalog {
    private ToolCatalog(){}
    public enum Refusal { UNKNOWN, CHANGED, REVOKED }
    public static String name(String name){return Contracts.id(name);}
    /** admitted é nulo quando o nome nunca foi admitido. Revogação vale mesmo assim. */
    public static Optional<Refusal> decide(String admitted,boolean revoked,String offered){
        if(revoked)return Optional.of(Refusal.REVOKED);
        if(admitted==null)return Optional.of(Refusal.UNKNOWN);
        return admitted.equals(offered)?Optional.empty():Optional.of(Refusal.CHANGED);
    }
}
