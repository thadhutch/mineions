package world.mineions;

/** Movement and waste rock should not conceal a resource step that yields nothing. */
final class OreProgress {
    private String resource;
    private int baseline,best;
    void reset(){resource=null;}
    boolean stalled(String goal,int held,int cuts){
        if(!goal.equals(resource) || held>best || cuts<baseline){
            resource=goal;best=held;baseline=cuts;
        }
        return cuts-baseline>=48;
    }
}
