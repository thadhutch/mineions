package world.mineions;
public class OreProgressCheck {
    public static void main(String[] args){
        var p=new OreProgress();
        assert !p.stalled("coal",0,100);
        assert !p.stalled("coal",0,147);
        assert p.stalled("coal",0,148);
        assert !p.stalled("iron",0,148);
        assert !p.stalled("iron",1,196);
        assert !p.stalled("iron",0,243);
        assert p.stalled("iron",1,244);
        p.reset();
        assert !p.stalled("iron",1,245);
        assert !p.stalled("iron",1,0);
        System.out.println("Ore progress and reset checks passed");
    }
}
