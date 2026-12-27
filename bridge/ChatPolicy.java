package world.mineions;

import java.util.Locale;
import java.util.regex.Pattern;

final class ChatPolicy {
    static final long SOCIAL=600_000L;
    private long nextReport;
    boolean report(long now,boolean quiet){
        if(quiet||now<nextReport)return false;
        nextReport=now+300_000L;
        return true;
    }
    private static final Pattern ADDRESS=Pattern.compile("(?i)^(?:hey[, ]+)?@?(alder|willow)[,: ]+(.+)$");
    record Request(String name,String prompt,String action) {}
    static Request parse(String raw){
        var m=ADDRESS.matcher(raw.strip());
        if(!m.matches()||m.group(2).isBlank())return null;
        String name=m.group(1).equalsIgnoreCase("alder")?"Alder":"Willow";
        String text=m.group(2).strip();
        String key=text.toLowerCase(Locale.ROOT).replaceFirst("^please +","").replaceFirst("[.!?]+$","");
        String action=switch(key){
            case "status","what are you doing","how's it going" -> "status";
            case "farm","start farming","tend the farm","work on the farm" -> "farm";
            case "woodlot","gather timber","plant trees","replant trees" -> "woodlot";
            case "go home","return home","home" -> "home";
            case "store","store supplies","stock the pantry" -> "store";
            case "explore","scout nearby" -> "explore";
            case "follow me","follow" -> "follow";
            case "stop","stay","stay here" -> "stay";
            case "mine","get gear","gear up" -> "mine";
            case "guard","stand guard" -> "guard";
            default -> text.regionMatches(true,0,"remember ",0,9)&&text.length()>9?"remember":"ask";
        };
        return new Request(name,text,action);
    }
}
