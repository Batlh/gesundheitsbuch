import io.github.batlh.gesundheitsbuch.Core;
import java.time.*;
public class CoreTest{
 static int n=0;static void check(boolean b){if(!b)throw new AssertionError("case "+n);n++;}
 public static void main(String[] args){
  var o=new Core.Occurrence("test",LocalDate.of(2027,3,28),LocalTime.of(2,30),ZoneId.of("Europe/Berlin"));
  check(o.scheduled().equals(Instant.parse("2027-03-28T01:30:00Z")));
  var f=new Core.Occurrence("test",LocalDate.of(2027,10,31),LocalTime.of(2,30),ZoneId.of("Europe/Berlin"));
  check(f.scheduled().equals(Instant.parse("2027-10-31T00:30:00Z")));
  check(!o.id().equals(f.id()));
  check(!o.id().equals(new Core.Occurrence("test",o.date(),o.time(),ZoneId.of("UTC")).id()));
  Instant t=Instant.parse("2027-03-28T07:15:00Z");var e=Core.next(o,null,Core.Status.UNSURE,t,false);
  check(e.status()==Core.Status.UNSURE&&e.supersedes()==null);
  check(Core.next(o,e,Core.Status.UNSURE,t.plusSeconds(5),false)==e);
  try{Core.next(o,e,Core.Status.TAKEN,t,false);throw new AssertionError();}catch(IllegalStateException expected){n++;}
  var e2=Core.next(o,e,Core.Status.TAKEN,t.plusSeconds(6),true);
  check(!e2.id().equals(e.id())&&e2.supersedes().equals(e.id()));
  check(Core.next(o,e2,Core.Status.TAKEN,t.plusSeconds(7),false)==e2);
  try{Core.next(f,e2,Core.Status.TAKEN,t,true);throw new AssertionError();}catch(IllegalArgumentException expected){n++;}
  check(Core.positive("5,5").toPlainString().equals("5.5"));
  for(String s:new String[]{"0","-1","NaN","1E999999","0.000000001"}){try{Core.positive(s);if(s.equals("1E999999"))continue;throw new AssertionError(s);}catch(IllegalArgumentException expected){n++;}}
  check(Core.validUnit("glucose","mg/dL")&&Core.validUnit("glucose","mmol/L")&&!Core.validUnit("glucose","mmHg"));
  check(Core.validUnit("blood_pressure","mmHg")&&!Core.validUnit("pulse","%"));
  System.out.println("Core assertions passed: "+n);
 }
}
