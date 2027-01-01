package br.com.vinicius.orchestrator.domain;

import java.util.*;

/** AO-27: decide o próximo passo de uma revisão. Opinião de modelo nunca aprova sozinha. */
public final class ReviewPolicy {
    private ReviewPolicy(){}
    public static final int MAX_CORRECTIONS=2;
    public enum Risk { LOW, HIGH }
    public enum Next { ACCEPT, CORRECT, BLOCK }
    public enum Reason { CLEAN, TESTS_MISSING, FINDINGS, SAME_AUTHOR, CORRECTIONS_EXHAUSTED }
    public record Verdict(Next next,Reason reason){}
    /** verifiedFindings conta só achados com evidência reproduzível. */
    public static Verdict decide(Risk risk,String author,String reviewer,boolean testsPassed,int verifiedFindings,int corrections){
        Objects.requireNonNull(risk);Contracts.id(author);
        if(verifiedFindings<0||corrections<0)throw new IllegalArgumentException("contagem inválida");
        if(risk==Risk.HIGH&&(reviewer==null||author.equals(reviewer)))return new Verdict(Next.BLOCK,Reason.SAME_AUTHOR);
        if(testsPassed&&verifiedFindings==0)return new Verdict(Next.ACCEPT,Reason.CLEAN);
        if(corrections>=MAX_CORRECTIONS)return new Verdict(Next.BLOCK,Reason.CORRECTIONS_EXHAUSTED);
        return new Verdict(Next.CORRECT,testsPassed?Reason.FINDINGS:Reason.TESTS_MISSING);
    }
}
