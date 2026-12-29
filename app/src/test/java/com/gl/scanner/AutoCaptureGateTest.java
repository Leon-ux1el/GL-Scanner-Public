package com.gl.scanner;
import org.junit.Test;import static org.junit.Assert.*;

public class AutoCaptureGateTest {
 private final boolean[] done=new boolean[4];
 private final float[] dots={.5f,.5f,.8f,.2f,.8f,.8f,.2f,.8f};
 @Test public void progressFollowsActualHoldAndTriggersOnlyOnce(){
  AutoCaptureGate g=new AutoCaptureGate();assertEquals(-1,g.update(dots,done,0));assertEquals(0,g.activeTarget(0));
  assertEquals(-1,g.update(dots,done,300));assertEquals(-1,g.update(dots,done,600));assertEquals(.5f,g.progress(600),.001f);
  assertEquals(-1,g.update(dots,done,900));assertEquals(0,g.update(dots,done,1200));assertEquals(-1,g.activeTarget(1200));
  assertEquals(-1,g.update(dots,done,1300));assertEquals(0,g.progress(1300),0);
 }
 @Test public void movementRestartsProgress(){
  AutoCaptureGate g=new AutoCaptureGate();g.update(dots,done,0);g.update(dots,done,300);g.update(dots,done,600);
  float[] moved=dots.clone();moved[0]=.56f;assertEquals(-1,g.update(moved,done,700));assertEquals(0,g.progress(700),0);
 }
 @Test public void losingTrackingClearsTheRing(){
  AutoCaptureGate g=new AutoCaptureGate();g.update(dots,done,0);g.update(dots,done,300);g.update(null,done,400);assertEquals(-1,g.activeTarget(400));assertEquals(0,g.progress(400),0);
 }
 @Test public void staleTrackingCannotFillOrCarryTimeIntoNextObservation(){
  AutoCaptureGate g=new AutoCaptureGate();g.update(dots,done,0);g.update(dots,done,300);assertEquals(-1,g.activeTarget(1101));assertEquals(0,g.progress(1101),0);
  assertEquals(-1,g.update(dots,done,2000));assertEquals(0,g.progress(2000),0);
 }
 @Test public void changingTargetAndCompletedPointsResetHold(){
  AutoCaptureGate g=new AutoCaptureGate();g.update(dots,done,0);g.update(dots,done,300);
  float[] changed={.8f,.2f,.5f,.5f,.8f,.8f,.2f,.8f};g.update(changed,done,400);assertEquals(1,g.activeTarget(400));assertEquals(0,g.progress(400),0);
  done[1]=true;g.update(changed,done,500);assertEquals(-1,g.activeTarget(500));
 }
}
