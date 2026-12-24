package br.com.vinicius.orchestrator.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

/** Relatório determinístico de validades. Entrada: "nome;AAAA-MM-DD", sem segredos. */
final class ExpiryReport {
    private ExpiryReport(){}
    static final int WARN_DAYS=14;
    private static final Pattern LINE=Pattern.compile("([A-Za-z0-9][A-Za-z0-9 ._-]{0,59});(\\d{4}-\\d{2}-\\d{2})");
    private record Item(String name,LocalDate expires){}

    static String render(LocalDate today,List<String> lines){
        var items=new ArrayList<Item>();
        for(var raw:lines){
            var line=raw.strip();
            if(line.isEmpty()||line.startsWith("#"))continue;
            var m=LINE.matcher(line);
            // Não repetir a linha na mensagem: pode ser um segredo colado por engano.
            if(!m.matches())throw new IllegalArgumentException("linha invalida; use nome;AAAA-MM-DD");
            items.add(new Item(m.group(1),LocalDate.parse(m.group(2))));
        }
        if(items.isEmpty()||items.size()>50)throw new IllegalArgumentException("de 1 a 50 itens");
        items.sort(Comparator.comparing(Item::expires).thenComparing(Item::name));
        var out=new StringBuilder("validades em "+today+"\n");
        for(var i:items){
            long days=ChronoUnit.DAYS.between(today,i.expires());
            var state=days<0?"VENCIDO":days<WARN_DAYS?"ALERTA":"OK";
            out.append(state).append(' ').append(i.expires()).append(' ').append(days).append("d ").append(i.name()).append('\n');
        }
        return out.toString();
    }
}
