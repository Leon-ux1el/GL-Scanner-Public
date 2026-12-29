package com.gl.scanner;
import java.util.*;import org.junit.Test;import static org.junit.Assert.*;
public class CtcBeamTest {
 @Test public void alternateAlignmentsCanRecoverACharacterMissedByGreedy(){List<String> a=Arrays.asList("","а");float[][] p={{.6f,.4f},{.6f,.4f}};assertEquals("",CtcDecoder.decode(p,a).value);assertEquals("а",CtcDecoder.beam(p,a).value);}
 @Test public void blankAndRepeatedLettersRemainCorrect(){List<String> a=Arrays.asList("","а","б");assertEquals("",CtcDecoder.beam(new float[][]{{.99f,.005f,.005f},{.99f,.005f,.005f}},a).value);assertEquals("аа",CtcDecoder.beam(new float[][]{{0,1,0},{1,0,0},{0,1,0}},a).value);}
}
