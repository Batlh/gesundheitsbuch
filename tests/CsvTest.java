package io.github.batlh.gesundheitsbuch;
public class CsvTest {
 static int n=0;
 static void expect(String a,String b){if(!a.equals(b))throw new AssertionError(a+" != "+b);n++;}
 public static void main(String[] args){
  expect(MainActivity.csv("plain"),"\"plain\"");
  expect(MainActivity.csv("a,b"),"\"a,b\"");
  expect(MainActivity.csv("a\"b"),"\"a\"\"b\"");
  expect(MainActivity.csv("a\r\nb"),"\"a\r\nb\"");
  expect(MainActivity.csv("=1+2"),"\"'=1+2\"");
  expect(MainActivity.csv("   @formula"),"\"'   @formula\"");
  expect(MainActivity.csv("\ttext"),"\"'\ttext\"");
  expect(MainActivity.csv(""),"\"\"");
  expect(MainActivity.csv("5.4"),"\"5.4\"");
  System.out.println("CSV assertions passed: "+n);
 }
}
