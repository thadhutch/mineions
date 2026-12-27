package world.mineions;

public final class IronSurveyCheck {
    public static void main(String[] args){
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
