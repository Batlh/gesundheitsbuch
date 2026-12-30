package io.github.batlh.gesundheitsbuch;
import java.time.*;
import java.util.*;
import java.math.BigDecimal;

public final class Core {
 public enum Status { TAKEN, NOT_TAKEN, UNSURE }
 public record Occurrence(String planId, LocalDate date, LocalTime time, ZoneId zone) {
  public String id(){return planId+"@"+date+"T"+time+"["+zone+"]";}
  // Fixed plan zone; gap advances by gap, overlap uses earlier offset.
  public Instant scheduled(){return ZonedDateTime.of(date,time,zone).toInstant();}
 }
 public record Event(String id,String occurrence,Status status,Instant recorded,String supersedes){}
 public static Event next(Occurrence occurrence,Event prior,Status status,Instant now,boolean correction) {
  if(prior!=null) {
   if(!prior.occurrence().equals(occurrence.id())) throw new IllegalArgumentException("Occurrence mismatch");
   if(prior.status()==status) return prior;
   if(!correction) throw new IllegalStateException("Explicit correction required");
  }
  return new Event(UUID.randomUUID().toString(),occurrence.id(),status,now,prior==null?null:prior.id());
 }
 public static BigDecimal positive(String raw){
  if(raw==null||raw.length()>24||!raw.matches("[0-9]+([.,][0-9]+)?"))throw new IllegalArgumentException("Invalid decimal");
  BigDecimal n=new BigDecimal(raw.replace(',','.'));
  if(n.signum()<=0||n.scale()>8||n.precision()>16)throw new IllegalArgumentException("Invalid decimal");
  return n;
 }
 public static boolean validUnit(String type,String unit) {
  return switch(type){case "glucose"->(unit.equals("mg/dL")||unit.equals("mmol/L"));case "blood_pressure"->unit.equals("mmHg");case "pulse"->unit.equals("bpm");case "spo2"->unit.equals("%");case "temperature"->unit.equals("°C");case "weight"->unit.equals("kg");default->false;};
 }
 private Core(){}
}
