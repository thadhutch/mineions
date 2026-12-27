package world.mineions;

import com.google.gson.*;
import java.util.*;
import java.util.function.LongSupplier;

/** One companion's observations. A remembered site is a lead, never permission to walk or dig. */
final class SpatialMemory {
    record Site(String id,String world,int x,int y,int z,String kind,String evidence,long seen,double confidence) {}
    private record Key(String world,int x,int y,int z,String kind) {}
    private static final Gson JSON=new Gson();
    private static final int CAPACITY=160, PER_KIND=32;
    private static final long MINUTE=60_000L, HOUR=60*MINUTE;
    private final Map<Key,Site> sites=new LinkedHashMap<>();
    private final LongSupplier clock;
    private boolean dirty;

    SpatialMemory(){this(null);}
    SpatialMemory(String saved){this(saved,System::currentTimeMillis);}
    SpatialMemory(String saved,LongSupplier clock){
        this.clock=clock;
        if(saved==null || saved.isBlank())return;
        if(saved.length()>512_000){dirty=true;return;}
        long now=clock.getAsLong();
        Set<String> ids=new HashSet<>();
        try{
            for(JsonElement row:JsonParser.parseString(saved).getAsJsonArray()){
                try{
                    JsonObject obj=row.getAsJsonObject();
                    if(!obj.has("x") || !obj.has("y") || !obj.has("z") || !obj.has("seen")){
                        dirty=true;continue;
                    }
                    Site s=JSON.fromJson(row,Site.class);
                    if(s==null || !valid(s) || s.seen()>now || expired(s,now) || !ids.add(s.id())){
                        dirty=true;continue;
                    }
                    insert(s);
                }catch(RuntimeException invalidRow){dirty=true;}
            }
        }catch(RuntimeException invalidSave){dirty=true;}
    }
    private static boolean valid(Site s){
        return s.id()!=null && s.id().matches("[a-z0-9_-]{1,32}")
            && s.world()!=null && !s.world().isBlank() && s.world().length()<=128
            && s.kind()!=null && s.kind().matches("[a-z0-9_-]{1,32}")
            && s.evidence()!=null && s.evidence().length()<=96
            && Math.abs((long)s.x())<=30_000_000 && Math.abs((long)s.z())<=30_000_000
            && s.y()>=-2048 && s.y()<=2047 && s.seen()>=0 && s.confidence()>0 && s.confidence()<=1;
    }
    private static long lifetime(String kind){
        return switch(kind){
            case "danger" -> MINUTE;
            case "blocked" -> 3*MINUTE;
            case "death" -> 10*MINUTE;
            case "food" -> 5*MINUTE;
            case "surface","waypoint","bench","furnace","home" -> 7*24*HOUR;
            case "lava","water" -> 24*HOUR;
            default -> 4*HOUR;
        };
    }
    private static boolean expired(Site s,long now){return now-s.seen()>=lifetime(s.kind());}
    private void prune(long now){if(sites.values().removeIf(s->expired(s,now)))dirty=true;}
    boolean dirty(){return dirty;}
    String save(){
        prune(clock.getAsLong());
        String saved=JSON.toJson(sites.values());
        dirty=false;
        return saved;
    }
    private void insert(Site s){
        Key key=new Key(s.world(),s.x(),s.y(),s.z(),s.kind());
        if(sites.put(key,s)!=null)return;
        // A stone seam should never crowd out all the landmarks.
        var same=sites.values().stream().filter(other->other.kind().equals(s.kind())).toList();
        if(same.size()>PER_KIND || sites.size()>CAPACITY){
            Collection<Site> candidates=same.size()>PER_KIND?same:sites.values();
            Site oldest=Collections.min(candidates,Comparator
                .comparing((Site site)->lifetime(site.kind())>24*HOUR)
                .thenComparingLong(Site::seen));
            sites.values().remove(oldest);
            dirty=true;
        }
    }
    void remember(String world,int x,int y,int z,String kind,String evidence){
        if(evidence==null || kind==null)return;
        evidence=evidence.substring(0,Math.min(96,evidence.length()));
        long now=clock.getAsLong();
        Key key=new Key(world,x,y,z,kind);
        Site previous=sites.get(key);
        boolean known=previous!=null && !expired(previous,now) && previous.evidence().equals(evidence);
        // Repeated ticks in view are one sighting, not independent confirmations.
        if(known && now-previous.seen()<Math.min(MINUTE,lifetime(kind)/5))return;
        String id=known?previous.id():UUID.randomUUID().toString().replace("-","").substring(0,16);
        Site s=new Site(id,world,x,y,z,kind,evidence,now,known?Math.min(1,previous.confidence()+.1):.85);
        if(!valid(s))return;
        prune(now);
        insert(s);
        dirty=true;
    }
    // Several viewing stances may point to the same harvested block.
    void forgetEvidence(String world,String kind,String evidence){
        if(sites.values().removeIf(s->s.world().equals(world) && s.kind().equals(kind)
                && s.evidence().equals(evidence)))dirty=true;
    }
    void forget(String world,int x,int y,int z,String kind){
        if(sites.remove(new Key(world,x,y,z,kind))!=null)dirty=true;
    }
    // Apply decay on read only. Reloading a save must not compound the decay.
    private static Site aged(Site s,long now){
        double trust=s.confidence()*(1-.8*Math.max(0,now-s.seen())/lifetime(s.kind()));
        return new Site(s.id(),s.world(),s.x(),s.y(),s.z(),s.kind(),s.evidence(),s.seen(),trust);
    }
    Site find(String world,String id){
        long now=clock.getAsLong();
        prune(now);
        for(Site s:sites.values())if(s.world().equals(world) && s.id().equals(id))return aged(s,now);
        return null;
    }
    private static double distance(Site s,int x,int y,int z){
        double dx=s.x()-(double)x,dy=2*(s.y()-(double)y),dz=s.z()-(double)z;
        return Math.sqrt(dx*dx+dy*dy+dz*dz);
    }
    List<Site> nearby(String world,int x,int y,int z,String kind,int limit){
        long now=clock.getAsLong();
        prune(now);
        return sites.values().stream().filter(s->s.world().equals(world) && s.kind().equals(kind))
            .sorted(Comparator.comparingDouble(s->distance(s,x,y,z))).limit(Math.max(0,limit))
            .map(s->aged(s,now)).toList();
    }
    private static double score(Site s,int x,int y,int z,Set<String> words){
        double d=distance(s,x,y,z);
        boolean match=words.contains(s.kind()) || switch(s.kind()){
            case "wood" -> words.contains("logs") || words.contains("trees") || words.contains("planks");
            case "food" -> words.contains("hunt") || words.contains("eat");
            case "surface" -> words.contains("wood") || words.contains("exit");
            case "bench" -> words.contains("craft");
            case "furnace" -> words.contains("smelt") || words.contains("cook");
            default -> false;
        };
        boolean risk=switch(s.kind()){case "lava","danger","blocked" -> true;default -> false;};
        return s.confidence()*((match?3:1)/(1+d/48)+(risk?3/(1+d/6):0));
    }
    List<Site> recall(String world,int x,int y,int z,String goal,int limit){
        long now=clock.getAsLong();
        prune(now);
        Set<String> words=new HashSet<>(Arrays.asList(Objects.toString(goal,"").toLowerCase(Locale.ROOT).split("[^a-z0-9]+")));
        List<Site> ranked=sites.values().stream().filter(s->s.world().equals(world)).map(s->aged(s,now))
            .sorted(Comparator.comparingDouble((Site s)->score(s,x,y,z,words)).reversed()).toList();
        List<Site> result=new ArrayList<>();
        for(Site s:ranked){
            if(result.size()>=limit)break;
            // One observation per local cluster, even when every block in a vein was seen.
            if(result.stream().noneMatch(r->r.kind().equals(s.kind()) && distance(r,s.x(),s.y(),s.z())<6))result.add(s);
        }
        return result;
    }
    JsonArray observation(String world,int x,int y,int z,String goal,int limit){
        JsonArray out=new JsonArray();
        // A line of nearby waypoints should not hide the only distant exit or station.
        List<Site> candidates=recall(world,x,y,z,goal,CAPACITY);
        var selected=new LinkedHashSet<Site>();
        var kinds=new HashSet<String>();
        for(Site s:candidates)if(kinds.add(s.kind()))selected.add(s);
        selected.addAll(candidates);
        for(Site s:selected){
            if(out.size()>=limit)break;
            JsonObject row=new JsonObject();
            row.addProperty("id",s.id());row.addProperty("kind",s.kind());row.addProperty("evidence",s.evidence());
            row.addProperty("x",s.x());row.addProperty("y",s.y());row.addProperty("z",s.z());
            row.addProperty("ageSeconds",Math.max(0,clock.getAsLong()-s.seen())/1000);
            row.addProperty("confidence",Math.round(100*s.confidence())/100.0);
            out.add(row);
        }
        return out;
    }
}
