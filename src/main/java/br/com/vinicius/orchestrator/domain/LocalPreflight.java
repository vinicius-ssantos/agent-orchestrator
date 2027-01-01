package br.com.vinicius.orchestrator.domain;

import java.util.*;

/** AO-19: confere se um modelo local pode ser tentado. Não mede hardware nem executa inferência. */
public final class LocalPreflight {
    private LocalPreflight(){}
    public enum Refusal { MODEL_MISMATCH, UNQUALIFIED, RAM, VRAM }
    public record Model(String digest,long ramBytes,long vramBytes,int qualifiedLevel){}
    public record Host(String installedDigest,long freeRamBytes,long freeVramBytes){}
    public static Set<Refusal> check(Model model,Host host,int requiredLevel){
        var found=EnumSet.noneOf(Refusal.class);
        if(model.digest()==null||!model.digest().matches("[0-9a-f]{64}")||!model.digest().equals(host.installedDigest()))found.add(Refusal.MODEL_MISMATCH);
        if(model.qualifiedLevel()<requiredLevel)found.add(Refusal.UNQUALIFIED);
        if(host.freeRamBytes()<model.ramBytes())found.add(Refusal.RAM);
        if(host.freeVramBytes()<model.vramBytes())found.add(Refusal.VRAM);
        return Collections.unmodifiableSet(found);
    }
}
