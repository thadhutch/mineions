package world.mineions;

/** Compare food by hunger restored, independent of inventory slot and stack type. */
final class Rations {
    private int ready, slot=-1, best;
    private final int deficit;
    private final boolean hurt;

    Rations(int hunger,double health){
        deficit=20-hunger;
        hurt=health<14;
    }
    void add(int index,int nutrition,int count){
        if(nutrition<=0 || count<=0)return;
        ready+=nutrition*count;
        // When injured, favor a full meal. Otherwise minimize waste, or take
        // the most filling item available if none covers the deficit.
        if(slot<0 || (hurt || best<deficit ? nutrition>best : nutrition>=deficit && nutrition<best)){
            slot=index;best=nutrition;
        }
    }
    int meal(){
        return deficit>=3 || hurt && deficit>0 ? slot : -1;
    }
    // Two bread-equivalent portions. A smaller snack still counts as food
    // when there is no raw meat on hand to cook.
    boolean needsCooking(){return ready<10;}
}
