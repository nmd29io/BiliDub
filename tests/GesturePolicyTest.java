package io.nmd29.wvttsbridge.player_ui;
final class GesturePolicyTest {
    public static void main(String[] args){
        check(FloatingMiniPolicy.hide(-40,100,300)&&FloatingMiniPolicy.hide(240,100,300)&&!FloatingMiniPolicy.hide(-20,100,300));
        check(FloatingMiniPolicy.right(200,100,300)&&!FloatingMiniPolicy.right(10,100,300)&&FloatingMiniPolicy.fraction(400,200)==1);
        check(GesturePolicy.doubleTapSeconds(30,360)==-10);
        check(GesturePolicy.doubleTapSeconds(180,360)==0);
        check(GesturePolicy.doubleTapSeconds(330,360)==10);
        check(GesturePolicy.seekTarget(3,-10,100)==0);
        check(GesturePolicy.seekTarget(95,10,100)==100);
        check(GesturePolicy.seekTarget(23,10,100)==33);
        check(GesturePolicy.HOLD_SPEED==2);
        check(GesturePolicy.playerSwipe(0,60,8,false)==6);
        check(GesturePolicy.playerSwipe(0,-60,8,false)==8);
        check(GesturePolicy.playerSwipe(0,60,8,true)==9);
        check(GesturePolicy.playerSwipe(0,-60,8,true)==0);
        check(GesturePolicy.playerSwipe(60,10,8,true)==0);
        check(GesturePolicy.playerSwipe(60,10,8,false)==0);
        check(GesturePolicy.playerSwipe(0,-60,8,true,true)==9);
        check(GesturePolicy.playerSwipe(0,60,8,true,true)==9);
        check(GesturePolicy.playerSwipe(0,-60,8,true,false)==0);
        check(GesturePolicy.playerSwipe(60,-10,8,true,true)==0);
        for(float dy:new float[]{-80f,80f}){
            float sign=GesturePolicy.portraitVideoDragSign(true,dy);
            int dragged=GesturePolicy.draggedHeight(900,dy*sign,200,900);
            check(dragged==820);
            check(!GesturePolicy.portraitFullscreenCommit(true,900,dragged,dy*sign*5f,55));
            // Reverse toward the starting position before release: remain fullscreen.
            check(GesturePolicy.portraitFullscreenCommit(true,900,900,-dy*sign*5f,55));
        }
        check(GesturePolicy.portraitVideoDragSign(false,-80f)==-1f);
        check(GesturePolicy.draggedHeight(480,-80*GesturePolicy.portraitVideoDragSign(false,-80),200,900)==560);
        check(!GesturePolicy.portraitFullscreenCommit(true,900,800,0,55));
        check(GesturePolicy.portraitFullscreenCommit(true,900,875,0,55));
        check(GesturePolicy.portraitFullscreenCommit(false,480,510,400,55));
        check(!GesturePolicy.portraitFullscreenCommit(false,480,510,-400,55));
        check(GesturePolicy.portraitFullscreenCommit(false,480,580,0,55));
        check(!GesturePolicy.portraitFullscreenCommit(false,480,400,0,55));
        check(GesturePolicy.portraitContentResize(0,-40,36,true)==1);
        check(GesturePolicy.portraitContentResize(0,40,36,true)==-1);
        check(GesturePolicy.portraitContentResize(0,40,36,false)==0);
        check(GesturePolicy.portraitContentResize(90,-40,36,true)==0);
        check(GesturePolicy.portraitHeight(360,800,140,160,true)==202);
        check(GesturePolicy.portraitHeight(360,800,140,160,false)==640);
        check(GesturePolicy.seekSensitivity(100,30)==.10f);
        check(GesturePolicy.seekSensitivity(40,30)==.25f);
        check(GesturePolicy.seekSensitivity(0,30)==1f);
        check(GesturePolicy.fullscreenProgress(8,-50,100)==.5f);
        check(GesturePolicy.fullscreenProgress(9,-60,100)==0);
        check(GesturePolicy.fullscreenProgress(9,200,100)==1);
        check(GesturePolicy.commitFullscreen(8,-56,55)&&!GesturePolicy.commitFullscreen(8,-54,55));
        check(GesturePolicy.commitFullscreen(9,56,55)&&!GesturePolicy.commitFullscreen(9,-56,55));
        check(GesturePolicy.miniDismissAxis(-20,5,8)==1);
        check(GesturePolicy.miniDismissAxis(5,20,8)==2);
        check(GesturePolicy.miniDismissAxis(5,-20,8)==0);
        check(GesturePolicy.dismissMini(0,60,45));
        check(!GesturePolicy.dismissMini(0,-60,45));
        check(!GesturePolicy.dismissMini(5,8,45));
        check(GesturePolicy.dismissMini(-60,0,45));
        SeekDrag drag=new SeekDrag();
        check(drag.begin(60,100,5000,100,10000,8)==5000);
        check(drag.move(90,100,30)==8000);
        check(drag.finish(110,100,30)==10000);
        check(drag.finish(20,100,30)==null);
        check(drag.begin(35,100,7000,100,10000,8)==7000); // touch anywhere, retain playhead
        check(drag.finish(35,100,30)==null); // no seek for a tap
        check(drag.begin(10,100,7000,100,10000,8)==7000);
        check(drag.move(14,100,30)==7000);check(drag.finish(14,100,30)==null);
        check(drag.begin(90,100,2000,100,10000,8)==2000);
        check(drag.move(60,100,30)==0);check(drag.finish(60,100,30)==0);
        check(drag.begin(60,100,5000,100,10000,8)==5000);
        drag.move(90,100,30);drag.cancel();check(drag.finish(90,100,30)==null);
        check(drag.begin(60,100,5000,100,10000,8)==5000);
        check(drag.move(100,50,30)==6000);check(drag.finish(100,50,30)==6000);
        check(drag.begin(60,100,5000,100,10000,8)==5000);
        drag.move(80,100,30);check(drag.finish(60,100,30)==null); // returned to start
        check(GesturePolicy.tabOffset(0,200,200)==0);
        check(GesturePolicy.tabOffset(300,120,200)==220);
        check(GesturePolicy.tabOffset(600,64,200)==464);
        check(FloatingMiniPolicy.scaledWidth(180,1,360,680,false)==180);
        check(FloatingMiniPolicy.scaledWidth(180,.1f,360,680,false)==135);
        check(FloatingMiniPolicy.scaledWidth(180,3,320,680,false)==320);
        check(FloatingMiniPolicy.scaledWidth(180,2,320,270,true)==270);
        check(FloatingMiniPolicy.flingRight(20,120,400,1350));
        check(!FloatingMiniPolicy.flingRight(250,120,400,-1400));
        // Vertical inertia continues within the dock, independent of x snapping.
        check(FloatingMiniPolicy.flingFraction(120,600,0)==.2f);
        check(FloatingMiniPolicy.flingFraction(120,600,1000)==.5f);
        check(FloatingMiniPolicy.flingFraction(300,600,-1000)==.2f);
        check(FloatingMiniPolicy.flingFraction(100,600,-6000)==0);
        check(FloatingMiniPolicy.flingFraction(500,600,6000)==1);
        check(FloatingMiniPolicy.flingFraction(120,0,6000)==0);
        check(FloatingMiniPolicy.flingFraction(120,600,Float.NaN)==.2f);
        // Any downward travel/speed within the screen must move the mini, not close it.
        check(!FloatingMiniPolicy.dismissDown(4,40,340,120,800,6));
        check(!FloatingMiniPolicy.dismissDown(2,500,600,120,800,6)); // normal bottom dock
        check(!FloatingMiniPolicy.dismissDown(2,579,679,120,800,6)); // 1px before edge
        check(FloatingMiniPolicy.dismissDown(2,580,680,120,800,6)); // exact bottom edge
        check(FloatingMiniPolicy.dismissDown(2,110,710,120,800,6)); // past edge from dock
        check(!FloatingMiniPolicy.dismissDown(90,45,700,120,800,6)); // horizontal swipe
        check(!FloatingMiniPolicy.dismissDown(2,-10,710,120,800,6)); // upward
        check(!FloatingMiniPolicy.dismissDown(2,4,710,120,800,6)); // tap/slop
        check(!FloatingMiniPolicy.dismissDown(0,300,600,180,800,6)); // portrait video
        check(FloatingMiniPolicy.dismissDown(0,320,620,180,800,6));
        check(!FloatingMiniPolicy.dismissDown(0,20,20,0,800,6)); // not laid out
        check(GesturePolicy.draggedHeight(600,-175,220,600)==425);
        check(GesturePolicy.draggedHeight(600,-700,220,600)==220);
        check(GesturePolicy.draggedHeight(220,800,220,600)==600);
        check(GesturePolicy.portraitViewportHeight(360,800,140,160,240,false,false)==640);
        check(GesturePolicy.portraitViewportHeight(360,800,140,160,240,true,false)==202);
        check(GesturePolicy.portraitViewportHeight(360,800,140,160,240,false,true)==400);
        check(GesturePolicy.portraitViewportHeight(360,800,140,160,240,true,true)==202);
        check(GesturePolicy.settleCompact(false,600,520,32));
        check(!GesturePolicy.settleCompact(true,220,340,32));
        check(GesturePolicy.settleCompact(true,220,238,32));
        check(GesturePolicy.sidePaneAxis(30,3,8,true)==1);
        check(GesturePolicy.sidePaneAxis(-30,3,8,false)==1);
        check(GesturePolicy.sidePaneAxis(4,30,8,true)==-1);
        check(GesturePolicy.sidePaneAxis(-30,3,8,true)==-1);
        check(GesturePolicy.sidePaneOffset(true,100,300)==100);
        check(GesturePolicy.sidePaneOffset(false,-100,300)==200);
        check(GesturePolicy.sidePaneCommit(true,89,300));
        check(!GesturePolicy.sidePaneCommit(true,90,300));
        check(!GesturePolicy.sidePaneCommit(false,211,300));
        check(GesturePolicy.sidePaneCommit(false,210,300));
        // Rubber band: no change inside legal range, continuous at both edges,
        // decreasing movement beyond the edge, no unbounded geometry.
        check(GesturePolicy.elastic(40,0,100,36)==40);
        check(GesturePolicy.elastic(0,0,100,36)==0);
        check(GesturePolicy.elastic(100,0,100,36)==100);
        float low=GesturePolicy.elastic(-20,0,100,36);
        check(low<0&&low>-20&&GesturePolicy.elastic(-100,0,100,36)<low);
        check(GesturePolicy.elastic(-Float.MAX_VALUE,0,100,36)>=-36);
        float high=GesturePolicy.elastic(120,0,100,36);
        check(high>100&&high<120&&GesturePolicy.elastic(200,0,100,36)>high);
        check(GesturePolicy.elastic(Float.MAX_VALUE,0,100,36)<=136);
        check(GesturePolicy.elastic(200,0,100,0)==100);
        // Velocity projection retains direction, ignores perpendicular motion,
        // and is capped when almost at the destination.
        check(GesturePolicy.springVelocity(300,0,100,0)==3);
        check(GesturePolicy.springVelocity(-300,0,100,0)==-3);
        check(GesturePolicy.springVelocity(0,300,100,0)==0);
        check(GesturePolicy.springVelocity(300,400,300,400)==1);
        check(GesturePolicy.springVelocity(10000,0,1,0)==8);
        check(GesturePolicy.springVelocity(-10000,0,1,0)==-8);
        check(GesturePolicy.springVelocity(300,400,0,0)==0);
        check(GesturePolicy.unit(-.1f)==0&&GesturePolicy.unit(1.1f)==1);
        check(GesturePolicy.lerp(100,200,.5f)==150);
        System.out.println("PASS gesture zones, seek bounds, hold speed, elastic drag and release velocity");
    }
    private static void check(boolean pass){if(!pass)throw new AssertionError();}
}


