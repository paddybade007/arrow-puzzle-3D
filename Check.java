package com.paddy.arrow3d;
import java.util.*;
public class Check {
 public static void main(String[] args){
 int total=0;
 for(int i=0;i<Board.COUNT;i++){
 Board b=new Board(i);int blocked=0, singles=0;
 for(Board.Arrow a:b.arrows){if(!a.free())blocked++;if(a.cells.length==1)singles++;}
 if(i<10)System.out.println(i+" "+b.arrows.size()+" blocked "+blocked+" singles "+singles);
 for(Board.Arrow a:b.arrows){if(!a.free())throw new AssertionError(i);a.gone=true;total++;}
 for(Board.Plane p:b.planes)for(int j=0;j<p.mask.length;j++)if(p.mask[j]!=(p.owner[j]!=null))throw new AssertionError();
 }
 System.out.println(total+" moves OK");
 }
}
