package world.mineions;

/** Default mining preparation. Explicit plans and safety actions run separately. */
final class Expedition {
    enum Stage { TOOLS, FOOD, LIGHT, SCOUT }
    static Stage stage(boolean tools,boolean food,int lights){
        if(!tools)return Stage.TOOLS;
        if(!food)return Stage.FOOD;
        return lights<IronSurvey.ENTRY_LIGHTS?Stage.LIGHT:Stage.SCOUT;
    }
    // Willow leads the hunt, Alder leads the cave search. A supplied
    // worker can catch up to a partner who is still gathering provisions.
    static boolean follows(boolean willow,Stage self,Stage peer,double distanceSquared){
        if(distanceSquared>64*64)return false;
        if(self==Stage.TOOLS || peer==Stage.TOOLS)
            return self==Stage.TOOLS && (peer!=Stage.TOOLS || willow) && distanceSquared>12*12;
        if(self!=peer)return self.ordinal()>peer.ordinal() && distanceSquared>4;
        if(self==Stage.FOOD)return !willow && distanceSquared>64;
        return self==Stage.SCOUT && willow && distanceSquared>25;
    }
}
