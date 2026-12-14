#!/usr/bin/env python3
"""Offline benchmark of actual source classes, NOT the RuneLite client.
Usage: python bench.py <RC14 source directory> <RC15 source directory> [--jfr] [--forks N]
JDK 11+ HotSpot required. Outputs CSV to stdout, JFR files to cwd when requested.
"""
import pathlib as P, tempfile, subprocess as S, sys, re, csv, io, os
PKG='com/freddy/customgametabs'
CLASSES='TabLayout TabHitRegions LayoutSpec TabDefinition TabState CustomGameTabsConfig DockGrowth DockMetrics TabLayoutMode DrawerDirection SkinAppearance'.split()
JAVA=r'''
package com.freddy.customgametabs;
import java.awt.*;
import java.util.*;
import java.lang.management.ManagementFactory;
import com.sun.management.ThreadMXBean;
public class PerfHarness {
 static volatile Object sink;
 static volatile long checksum;
 static final Dimension VIEW = new Dimension(1200,800);
 static final class Settings implements CustomGameTabsConfig {
   String order= "combat, skills, quests, inventory, equipment, prayer, magic, friends chat, ignore, friends, logout, options, emotes, music";
   String drawer="friends chat, ignore, friends, options, emotes, music";
   boolean skills=true;
   public String tabOrder(){return order;} public String drawerTabs(){return drawer;} public boolean showSkills(){return skills;}
 }
 static Settings cfg=new Settings();
 static TabHitRegions[] last=new TabHitRegions[8];
 static TabHitRegions snapshot(TabHitRegions previous,int tab,int x,int y,int size,Dimension view){ return SNAPSHOT; }
 static void check(boolean condition){if(!condition) throw new AssertionError();}
 static long one(String mode,int index){
   long sum=0;
   if(mode.equals("freeform-membership")) {
      for(int j=0;j<8;j++) sum+=TabLayout.state(cfg,j==7?10:j).ordinal();
      java.util.List<Integer> d=TabLayout.drawerOrder(cfg); sum+=d.size(); sink=d;
   } else if(mode.equals("dock-order")) {
      java.util.List<Integer> m=TabLayout.mainOrder(cfg); sum+=m.size(); sink=m;
      for(int i=0;i<5;i++){java.util.List<Integer> d=TabLayout.drawerOrder(cfg);sum+=d.size();sink=d;}
   } else {
      for(int j=0;j<8;j++){
         int x=100+j*44+(mode.equals("moving-hit-regions")?index%2:0);
         last[j]=snapshot(last[j],j,x,200,42,VIEW);sum+=last[j].tabAt(x+1,201);
      }
      sink=last;
   }
   return sum;
 }
 static int correctness(){
   Random r=new Random(139487); int checks=0;
   String[] tokens={"music","bag","magic","Spell-book","friends chat"," exit ","settings","0","13","bad","", "skills","InVentory", "ignored"};
   for(int k=0;k<2000;k++){
     StringBuilder a=new StringBuilder(),b=new StringBuilder();
     for(int j=0;j<r.nextInt(20);j++) a.append(tokens[r.nextInt(tokens.length)]).append(j%2==0?",":";\n");
     for(int j=0;j<r.nextInt(20);j++) b.append(tokens[r.nextInt(tokens.length)]).append(j%2==0?",":";\n");
     cfg.order=k%7==0?null:a.toString();cfg.drawer=k%9==0?null:b.toString();cfg.skills=r.nextBoolean();
     LinkedHashSet<Integer> order=TabLayout.parse(cfg.order), drawer=TabLayout.parse(cfg.drawer);
     for(int j=0;j<14;j++)order.add(j);
     java.util.List<Integer> m=new ArrayList<>(),d=new ArrayList<>(),both=new ArrayList<>();
     for(int tab:order){ boolean shown=tab!=1||cfg.skills; TabState expected=!shown?TabState.HIDDEN:drawer.contains(tab)?TabState.DRAWER:TabState.MAIN;
       check(TabLayout.state(cfg,tab)==expected);checks++;
       if(shown){both.add(tab);if(drawer.contains(tab))d.add(tab);else m.add(tab);}
     }
     check(TabLayout.fullOrder(cfg).equals(new ArrayList<>(order))); checks++;
     check(TabLayout.mainOrder(cfg).equals(m));checks++;
     check(TabLayout.drawerOrder(cfg).equals(d));checks++;
     check(TabLayout.includedOrder(cfg).equals(both));checks++;
     TabLayout.fullOrder(cfg).clear();check(TabLayout.fullOrder(cfg).size()==14);checks++;
   }
   TabHitRegions current=TabHitRegions.EMPTY;Dimension dim=new Dimension(600,600);
   for(int k=0;k<2000;k++){
      int x=r.nextInt(800)-100,y=r.nextInt(800)-100,cell=1+r.nextInt(84),tab=r.nextInt(14);
      dim.setSize(r.nextInt(800),r.nextInt(800));
      TabHitRegions old=current; current=snapshot(old,tab,x,y,cell,dim);
      TabHitRegions reference=new TabHitRegions(null,null,Collections.singletonMap(tab,new Rectangle(x,y,cell,cell)),dim);
      for(int i=0;i<8;i++){int xx=x+r.nextInt(100)-10,yy=y+r.nextInt(100)-10;check(current.tabAt(xx,yy)==reference.tabAt(xx,yy));checks++;}
      check(current.locations().equals(reference.locations()));checks++;
      current.locations().get(tab).translate(500,500);check(current.locations().equals(reference.locations()));checks++;
   }
   cfg=new Settings(); return checks;
 }
 public static void main(String[] args){
   System.err.println("correctness checks="+correctness());
   ThreadMXBean mx=(ThreadMXBean)ManagementFactory.getThreadMXBean();
   if(!mx.isThreadAllocatedMemorySupported()||!mx.isCurrentThreadCpuTimeSupported())throw new IllegalStateException("HotSpot allocation/CPU counters unavailable");
   mx.setThreadAllocatedMemoryEnabled(true);mx.setThreadCpuTimeEnabled(true);long tid=Thread.currentThread().getId();
   int N=3000;
   for(String mode:new String[]{"freeform-membership","dock-order","stationary-hit-regions","moving-hit-regions"}){
      Arrays.fill(last,TabHitRegions.EMPTY);
      for(int b=0;b<6;b++){long s=0;for(int i=0;i<N;i++)s+=one(mode,i);checksum=s;}
      for(int b=0;b<12;b++){
         long a0=mx.getThreadAllocatedBytes(tid),c0=mx.getCurrentThreadCpuTime(),t0=System.nanoTime(),s=0;
         for(int i=0;i<N;i++)s+=one(mode,i);
         long t1=System.nanoTime(),c1=mx.getCurrentThreadCpuTime(),a1=mx.getThreadAllocatedBytes(tid);checksum=s;
         System.out.printf(Locale.ROOT,"%s,%d,%.3f,%.3f,%.3f,%d%n",mode,b,(t1-t0)/(double)N,(c1-c0)/(double)N,(a1-a0)/(double)N,s);
      }
   }
 }
}
'''
# Tiny API signatures only; no game runtime or plugin integration is simulated.
def compile_one(root, out, candidate):
    src=out/'src'; pkg=src/PKG; pkg.mkdir(parents=True)
    for name in CLASSES: (pkg/(name+'.java')).write_text((root/'src/main/java'/PKG/(name+'.java')).read_text(encoding="utf-8"),encoding="utf-8")
    def put(path,text): p=src/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text,encoding="utf-8")
    def conf(name,body):put('net/runelite/client/config/'+name+'.java','package net.runelite.client.config; public '+body)
    conf('Config','interface Config {}');conf('Alpha','@interface Alpha {}');conf('ConfigGroup','@interface ConfigGroup {String value();}')
    conf('ConfigItem','@interface ConfigItem {String keyName();String name();String description();boolean hidden() default false;String section() default "";int position() default 0;}')
    conf('ConfigSection','@interface ConfigSection {String name();String description();int position();boolean closedByDefault() default false;}')
    conf('Range','@interface Range {int min();int max();}');conf('Units','@interface Units {String PERCENT="%";String value();}')
    text=(pkg/'LayoutSpec.java').read_text(encoding="utf-8");ids=sorted(set(re.findall(r'InterfaceID\.ToplevelPreEoc\.(\w+)',text)))
    put('net/runelite/api/gameval/InterfaceID.java','package net.runelite.api.gameval; public class InterfaceID {public static final int TOPLEVEL_PRE_EOC=1; public static class ToplevelPreEoc {'+''.join(f'public static final int {x}={i+2};' for i,x in enumerate(ids))+'}}')
    put('net/runelite/api/Client.java','package net.runelite.api; public interface Client {net.runelite.api.widgets.Widget getWidget(int id);}')
    put('net/runelite/api/widgets/Widget.java','package net.runelite.api.widgets; public interface Widget {boolean isHidden();int getWidth();int getHeight();java.awt.Rectangle getBounds();}')
    snapshot='TabHitRegions.singleTab(previous,tab,x,y,size,view)' if candidate and 'static TabHitRegions singleTab(' in (pkg/'TabHitRegions.java').read_text(encoding="utf-8") else 'new TabHitRegions(null,null,Collections.singletonMap(tab,new Rectangle(x,y,size,size)),view)'
    (pkg/'PerfHarness.java').write_text(JAVA.replace('SNAPSHOT',snapshot),encoding="utf-8")
    classes=out/'classes';classes.mkdir()
    S.run(['javac','-encoding','UTF-8','--release','11','-d',str(classes)]+[str(p) for p in src.rglob('*.java')],check=True)
    return classes

def main():
    roots=[P.Path(x).resolve() for x in sys.argv[1:3]]
    with tempfile.TemporaryDirectory() as d:
        paths=[compile_one(root,P.Path(d)/str(i),i==1) for i,root in enumerate(roots)]
        print('version,fork,scenario,batch,wall_ns_per_op,cpu_ns_per_op,allocated_bytes_per_op,checksum',flush=True)
        for fork in range(int(sys.argv[sys.argv.index("--forks")+1]) if "--forks" in sys.argv else 3):
            for i in ([0,1] if fork%2==0 else [1,0]):
                flags=['-Xms128m','-Xmx128m','-Djava.awt.headless=true']
                if '--jfr' in sys.argv and fork==0: flags+=['-XX:StartFlightRecording=filename='+str(P.Path.cwd()/('rc14.jfr' if i==0 else 'rc15.jfr'))+',settings=profile,dumponexit=true']
                proc=S.run(['java']+flags+['-cp',str(paths[i]),'com.freddy.customgametabs.PerfHarness'],capture_output=True,text=True,check=True)
                print(proc.stderr,file=sys.stderr,end='')
                for row in proc.stdout.splitlines():
                    if re.match(r'^(freeform-membership|dock-order|stationary-hit-regions|moving-hit-regions),',row):print(f'{"RC14" if i==0 else "RC15"},{fork},{row}',flush=True)
if __name__=='__main__':main()
