package world.mineions;

/** Harvest totals unlock capacity. Only surplus stock can fill the extra plots. */
record FarmGrowth(int wheatHarvests,int caneHarvests) {
    int wheatTarget(){return wheatHarvests>=16?32:wheatHarvests>=4?16:8;}
    int caneTarget(){return caneHarvests>=24?48:caneHarvests>=6?24:12;}
    int cattleTarget(int planted){
        return planted>=24 && wheatHarvests>=16?16:planted>=16 && wheatHarvests>=4?10:6;
    }
    boolean addWheat(int plots,int seeds){
        return plots<wheatTarget() && (plots<8 || seeds>4);
    }
    boolean addCane(int roots,int stock){
        return roots<caneTarget() && stock>(roots<12?0:2);
    }
    boolean breed(int herd,int pending,int planted,int wheat){
        int expected=herd+(pending+1)/2;
        return expected<cattleTarget(planted) && wheat>=(expected<6?2:5);
    }
}
