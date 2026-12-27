package world.mineions;
public class ChatPolicyCheck {
    public static void main(String[] args){
        var policy=new ChatPolicy();
        assert policy.report(100,false);
        assert !policy.report(300099,false);
        assert !policy.report(300100,true);
        assert policy.report(300100,false);
        assert ChatPolicy.parse("we should ask Alder to mine")==null;
        assert ChatPolicy.parse("Hey, @Willow, please tend the farm!").action().equals("farm");
        assert ChatPolicy.parse("Alder: gather timber").action().equals("woodlot");
        assert ChatPolicy.parse("Willow, remember the village is east").action().equals("remember");
        assert ChatPolicy.parse("Willow, what are you doing?").action().equals("status");
        assert ChatPolicy.parse("Alder, don't stop").action().equals("ask");
        assert ChatPolicy.parse("Alder, follow me after dinner").action().equals("ask");
        System.out.println("Chat routing and shared report cooldown passed");
    }
}
