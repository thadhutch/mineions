package world.mineions;

public class FarmGrowthCheck {
    public static void main(String[] args){
        var start=new FarmGrowth(3,5);
        assert start.addWheat(7,1)&&!start.addWheat(8,64);
        assert start.addCane(11,1)&&!start.addCane(12,64);
        assert !start.breed(6,0,24,64)&&start.breed(5,0,0,2);
        assert !start.breed(5,2,0,64);
        var mid=new FarmGrowth(4,6);
        assert mid.addWheat(8,5)&&!mid.addWheat(8,4)&&!mid.addWheat(16,64);
        assert mid.addCane(12,3)&&!mid.addCane(12,2)&&!mid.addCane(24,64);
        assert !mid.breed(6,0,15,64)&&!mid.breed(6,0,16,4);
        assert mid.breed(6,0,16,5)&&!mid.breed(9,2,16,5);
        var full=new FarmGrowth(16,24);
        assert full.addWheat(31,5)&&!full.addWheat(32,64);
        assert full.addCane(47,3)&&!full.addCane(48,64);
        assert !full.breed(10,0,23,64)&&full.breed(15,0,24,5)&&!full.breed(16,0,32,64);
        assert new FarmGrowth(0,24).wheatTarget()==8&&new FarmGrowth(16,0).caneTarget()==12;
        System.out.println("Farm growth thresholds and reserves passed");
    }
}
