package world.mineions;

public class RationsCheck {
    public static void main(String[] args){
        var healthy=new Rations(16,20);
        assert healthy.meal()==-1;
        healthy.add(1,2,1);
        assert healthy.needsCooking();
        healthy.add(2,8,1);
        assert !healthy.needsCooking();
        healthy.add(3,4,1);
        healthy.add(4,5,1);
        assert healthy.meal()==3;
        var hurt=new Rations(16,10);
        hurt.add(0,6,1);
        hurt.add(1,8,1);
        assert hurt.meal()==1 && !hurt.needsCooking();
        var full=new Rations(20,10);
        full.add(0,5,2);
        assert full.meal()==-1 && !full.needsCooking();
        var healing=new Rations(19,16);
        healing.add(0,8,1);
        assert healing.meal()==-1;
        var hungry=new Rations(10,20);
        hungry.add(0,2,1);
        hungry.add(1,4,1);
        assert hungry.meal()==1;
        System.out.println("Rations checks passed");
    }
}
