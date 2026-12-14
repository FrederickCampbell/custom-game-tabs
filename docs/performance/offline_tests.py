#!/usr/bin/env python3
"""Offline subset runner. Uses a tiny assertion/annotation shim, not actual JUnit or RuneLite.
Run: python docs/performance/offline_tests.py <source-root>
"""
import bench, pathlib as P, tempfile, subprocess as S, sys, re
EXTRA='ActivityLayoutSnapshot ActivityLayoutStore LayoutTransfer StickyGroups DockGeometry DrawerGeometry DrawerPlacement DrawerAnimation InputViewport ViewportPlacement PrecisionSlider SidebarDesign'.split()
TESTS='ActivityAppearancePresetContractTest ActivityLayoutSnapshotTest ConfigApiVisibilityTest DockGrowthTest DrawerAnimationContractTest DrawerGeometryTest DrawerPlacementTest FreeformPlacementContractTest InputViewportTest LayoutTest LiveResizeContractTest LoadingScreenPersistenceContractTest NativeTabControllerTest PerformanceCacheTest PluginHubComplianceTest StickyGroupsTest StickyMetricReflowTest TabHitRegionsTest ViewportPlacementTest LayoutTransferTest PrecisionSliderTest SidebarDesignTest'.split()
root=P.Path(sys.argv[1]).resolve()
with tempfile.TemporaryDirectory() as d:
    out=P.Path(d);classes=bench.compile_one(root,out,True);src=out/'src';pkg=src/bench.PKG
    def put(path,text):p=src/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text,encoding="utf-8")
    for name in EXTRA: (pkg/(name+'.java')).write_text((root/'src/main/java'/bench.PKG/(name+'.java')).read_text(encoding="utf-8"),encoding="utf-8")
    put('javax/inject/Inject.java','package javax.inject;public @interface Inject {}')
    put('javax/inject/Singleton.java','package javax.inject;public @interface Singleton {}')
    put('net/runelite/client/config/ConfigManager.java','package net.runelite.client.config;public class ConfigManager {public String getConfiguration(String g,String k){return null;}public void setConfiguration(String g,String k,Object v){}public void unsetConfiguration(String g,String k){}}')
    put('net/runelite/client/ui/FontManager.java','package net.runelite.client.ui;public class FontManager {public static java.awt.Font getRunescapeSmallFont(){return new java.awt.Font("Dialog",0,11);}public static java.awt.Font getRunescapeBoldFont(){return new java.awt.Font("Dialog",1,12);}}')
    put('org/junit/Test.java','package org.junit;public @interface Test {}')
    put('org/junit/Assert.java','''package org.junit; public class Assert {
    public static int count;
    private static void check(boolean v,String m){count++;if(!v)throw new AssertionError(m);}
    public static void assertTrue(boolean v){check(v,"expected true");}
    public static void assertTrue(String m,boolean v){check(v,m);}
    public static void assertFalse(boolean v){check(!v,"expected false");}
    public static void assertFalse(String m,boolean v){check(!v,m);}
    public static void assertEquals(Object a,Object b){check(java.util.Objects.equals(a,b),"expected "+a+" actual "+b);}
    public static void assertEquals(String m,Object a,Object b){check(java.util.Objects.equals(a,b),m);}
    public static void assertEquals(double a,double b,double delta){check(Math.abs(a-b)<=delta,"expected "+a+" actual "+b);}
    public static void assertNull(Object a){check(a==null,"expected null");}
    public static void assertNotNull(Object a){check(a!=null,"expected non-null");}
    public static void assertSame(Object a,Object b){check(a==b,"expected same");}
    public static void assertNotSame(Object a,Object b){check(a!=b,"expected different");}
    public static void fail(String m){check(false,m);}
    }''')
    calls=[]
    for name in TESTS:
        path=root/'src/test/java'/bench.PKG/(name+'.java')
        if not path.exists():continue
        text=path.read_text(encoding="utf-8");(pkg/path.name).write_text(text,encoding="utf-8")
        for m in re.findall(r'@Test\s+public\s+void\s+(\w+)\s*\(',text):calls.append(f'new {name}().{m}();System.out.println("PASS {name}.{m}");')
    put(bench.PKG+'/OfflineRunner.java','package com.freddy.customgametabs;public class OfflineRunner {public static void main(String[] args)throws Exception{'+''.join(calls)+f'System.out.println("METHODS={len(calls)} ASSERTIONS="+org.junit.Assert.count);}}}}')
    S.run(['javac','-encoding','UTF-8','--release','11','-d',str(classes),'-cp',str(classes)]+[str(p) for p in src.rglob('*.java')],check=True)
    S.run(['java','-Djava.awt.headless=true','-cp',str(classes),'com.freddy.customgametabs.OfflineRunner'],cwd=root,check=True)
