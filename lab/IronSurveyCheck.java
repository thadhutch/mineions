package world.mineions;

public final class IronSurveyCheck {
    public static void main(String[] args){
        assert IronSurvey.needsFuel(2,0,0);
        assert !IronSurvey.needsFuel(4,0,0);
        assert !IronSurvey.needsFuel(2,0,1);
        assert !IronSurvey.needsFuel(2,1,0);
        assert IronSurvey.supplied(true,true,2,6,4);
        assert !IronSurvey.supplied(true,false,2,6,4);
        assert !IronSurvey.supplied(true,true,1,6,4);
        assert !IronSurvey.supplied(true,true,2,5,4);
        assert !IronSurvey.supplied(true,true,2,6,3);
        assert IronSurvey.supplied(false,true,1,6,1);
        assert !IronSurvey.supplied(false,true,1,6,0);
        assert !IronSurvey.allowedDig("dig_staircase","down",1);
        assert IronSurvey.allowedDig("dig_staircase","up",8);
        assert IronSurvey.allowedDig("dig_tunnel","",3);
        assert !IronSurvey.allowedDig("dig_tunnel","",4);
        var branch=new IronSurvey();
        var a=new IronSurvey.Point(0,42,0);
        var b=new IronSurvey.Point(8,42,0);
        var c=new IronSurvey.Point(16,42,0);
        assert !branch.unproductive(a) && !branch.unproductive(a);
        assert !branch.unproductive(b);
        branch.foundIron();
        assert !branch.unproductive(c);
        assert !branch.unproductive(new IronSurvey.Point(16,20,0));
        assert !branch.unproductive(a) && !branch.unproductive(b);
        assert branch.unproductive(c) && branch.dry(0,42,0) && branch.dry(16,42,0);
        assert !branch.dry(16,20,0);
        assert IronSurvey.potential(-1,16,12,3,1)<0;
        assert IronSurvey.potential(160,1,2,1,20)>IronSurvey.potential(160,16,12,0,5);
        assert IronSurvey.potential(160,8,8,0,6)>IronSurvey.potential(160,1,1,0,14);
        var survey=new IronSurvey();
        assert !survey.dry(12,55,-4);
        survey.record(0,55,-4);
        assert survey.dry(12,55,-4);
        assert survey.dry(0,47,-4);
        assert !survey.dry(0,46,-4) : "deeper shaft remains available";
        assert !survey.dry(13,55,-4);
        assert !survey.dry(10,55,6);
        var snapshot=survey.recent();
        for(int i=1;i<=8;i++)survey.record(i*20,55,0);
        assert snapshot.size()==1 && survey.recent().size()==8;
        assert !survey.dry(0,55,-4);
        assert IronSurvey.score(16,10,20,2,0)<0 : "narrow tunnel";
        assert IronSurvey.score(16,10,20,3,12)<0 : "daylit slope";
        assert IronSurvey.score(16,10,3,3,0)<0 : "already here";
        assert IronSurvey.score(16,10,20,3,0)>IronSurvey.score(70,10,20,3,0);
        assert IronSurvey.score(16,10,20,4,0)>IronSurvey.score(16,10,20,3,0);
        assert IronSurvey.score(16,10,20,3,0)>IronSurvey.score(16,1,20,3,0);
        System.out.println("Dry branch retention and cave selection passed");
    }
}
