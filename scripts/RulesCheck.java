import campus.Rules;
public class RulesCheck {
    public static void main(String[] args) {
        assert Rules.tags(" 志愿，讲座、志愿 ").equals("志愿,讲座");
        assert Rules.matches("志愿,讲座","志愿,讲座,讲座")==2;
        assert Rules.matches("","讲座")==0;
        assert Rules.meters(30,114,30,114)==0;
        double d=Rules.meters(0,0,0,1);
        assert d>111190 && d<111200;
        assert Rules.within(100,100);
        assert !Rules.within(100.00001,100);
        System.out.println("7 rule assertions passed");
    }
}
